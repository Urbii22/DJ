#include <jni.h>

#include <oboe/Oboe.h>

#include <media/NdkMediaCodec.h>
#include <media/NdkMediaExtractor.h>
#include <media/NdkMediaFormat.h>

#include <algorithm>
#include <array>
#include <atomic>
#include <cmath>
#include <condition_variable>
#include <chrono>
#include <cstdint>
#include <cstring>
#include <fcntl.h>
#include <memory>
#include <mutex>
#include <string>
#include <thread>
#include <unistd.h>

namespace {

constexpr uint32_t kAbiVersion = 1;
constexpr uint32_t kWaveformLevels = 1024;
constexpr uint32_t kRingFrames = 32768;
constexpr uint32_t kSourceQueueFrames = 8192;
constexpr uint32_t kMaxChannels = 2;
constexpr uint32_t kCommandCapacity = 64;
constexpr uint32_t kStateEmpty = 0;
constexpr uint32_t kStateLoading = 1;
constexpr uint32_t kStateReady = 2;
constexpr uint32_t kStateError = 3;
constexpr double kQ32 = 4294967296.0;

enum Status : jint {
    kOk = 0,
    kInvalidHandle = 1,
    kInvalidArgument = 2,
    kDecoderFailure = 3,
    kQueueFull = 4,
    kUnsupportedFormat = 5,
    kNonSeekableSource = 6,
    kEngineUnavailable = 7,
};

enum CommandType : uint32_t {
    kPlay = 1,
    kPause = 2,
    kSeek = 3,
    kCue = 4,
    kPreset = 5,
};

struct CommandWire {
    uint32_t abiVersion;
    uint32_t structSize;
    uint32_t type;
    uint32_t deck;
    int64_t commandId;
    int64_t sourceFrame;
    int32_t preset;
    int32_t reserved;
};

struct SourceWire {
    uint32_t abiVersion;
    uint32_t structSize;
    int64_t trackId;
    int32_t sampleRateHint;
    int32_t reserved;
};

struct SnapshotHeaderWire {
    uint32_t abiVersion;
    uint32_t structSize;
    int32_t outputSampleRate;
    float crossfader;
};

struct DeckSnapshotWire {
    int64_t trackId;
    int64_t sourceFrame;
    int64_t sourceFrameCount;
    int32_t sourceSampleRate;
    uint32_t state;
    uint32_t isPlaying;
    uint32_t reserved;
};

struct WaveformHeaderWire {
    uint32_t abiVersion;
    uint32_t structSize;
    int32_t sampleRate;
    int32_t levelCount;
    int64_t frameCount;
};

static_assert(sizeof(CommandWire) == 40, "CommandWire ABI changed");
static_assert(sizeof(SourceWire) == 24, "SourceWire ABI changed");
static_assert(sizeof(SnapshotHeaderWire) == 16, "SnapshotHeaderWire ABI changed");
static_assert(sizeof(DeckSnapshotWire) == 40, "DeckSnapshotWire ABI changed");
static_assert(sizeof(WaveformHeaderWire) == 24, "WaveformHeaderWire ABI changed");

class UniqueFd final {
public:
    UniqueFd() noexcept = default;
    explicit UniqueFd(int fd) noexcept : fd_(fd) {}
    ~UniqueFd() { reset(); }
    UniqueFd(const UniqueFd&) = delete;
    UniqueFd& operator=(const UniqueFd&) = delete;
    UniqueFd(UniqueFd&& other) noexcept : fd_(other.release()) {}
    UniqueFd& operator=(UniqueFd&& other) noexcept {
        if (this != &other) reset(other.release());
        return *this;
    }

    int get() const noexcept { return fd_; }
    int release() noexcept {
        const int result = fd_;
        fd_ = -1;
        return result;
    }
    void reset(int fd = -1) noexcept {
        if (fd_ >= 0) ::close(fd_);
        fd_ = fd;
    }

private:
    int fd_ = -1;
};

class SpscFloatRing final {
public:
    SpscFloatRing() noexcept = default;

    bool write(float left, float right) noexcept {
        const uint32_t write = writeIndex_.load(std::memory_order_relaxed);
        const uint32_t read = readIndex_.load(std::memory_order_acquire);
        if (write - read >= kRingFrames) return false;
        const uint32_t slot = write % kRingFrames;
        data_[slot * kMaxChannels] = left;
        data_[(slot * kMaxChannels) + 1U] = right;
        writeIndex_.store(write + 1U, std::memory_order_release);
        return true;
    }

    bool read(float& left, float& right) noexcept {
        const uint32_t read = readIndex_.load(std::memory_order_relaxed);
        const uint32_t write = writeIndex_.load(std::memory_order_acquire);
        if (read == write) return false;
        const uint32_t slot = read % kRingFrames;
        left = data_[slot * kMaxChannels];
        right = data_[(slot * kMaxChannels) + 1U];
        readIndex_.store(read + 1U, std::memory_order_release);
        return true;
    }

    uint32_t availableToWrite() const noexcept {
        const uint32_t write = writeIndex_.load(std::memory_order_relaxed);
        const uint32_t read = readIndex_.load(std::memory_order_acquire);
        return kRingFrames - std::min(kRingFrames, write - read);
    }

    uint32_t availableToRead() const noexcept {
        const uint32_t write = writeIndex_.load(std::memory_order_acquire);
        const uint32_t read = readIndex_.load(std::memory_order_relaxed);
        return std::min(kRingFrames, write - read);
    }

    void clear() noexcept {
        const uint32_t write = writeIndex_.load(std::memory_order_acquire);
        readIndex_.store(write, std::memory_order_release);
    }

private:
    std::array<float, kRingFrames * kMaxChannels> data_{};
    alignas(64) std::atomic<uint32_t> readIndex_{0};
    alignas(64) std::atomic<uint32_t> writeIndex_{0};
};

struct StereoFrame final {
    float left = 0.0f;
    float right = 0.0f;
};

class SourceFrameQueue final {
public:
    bool push(StereoFrame frame) noexcept {
        if (size_ >= kSourceQueueFrames) return false;
        frames_[(read_ + size_) % kSourceQueueFrames] = frame;
        ++size_;
        return true;
    }

    StereoFrame peek(uint32_t offset) const noexcept {
        return frames_[(read_ + offset) % kSourceQueueFrames];
    }

    void pop() noexcept {
        if (size_ == 0U) return;
        read_ = (read_ + 1U) % kSourceQueueFrames;
        --size_;
    }

    uint32_t size() const noexcept { return size_; }
    uint32_t capacity() const noexcept { return kSourceQueueFrames - size_; }
    void clear() noexcept {
        read_ = 0;
        size_ = 0;
    }

private:
    std::array<StereoFrame, kSourceQueueFrames> frames_{};
    uint32_t read_ = 0;
    uint32_t size_ = 0;
};

struct SourceInfo final {
    std::string mime;
    int32_t sampleRate = 0;
    int32_t channels = 0;
    int64_t frameCount = 0;
};

bool isAudioMime(const char* mime) noexcept {
    return mime != nullptr && std::strncmp(mime, "audio/", 6) == 0;
}

bool inspectSource(int fd, int64_t offset, int64_t length, SourceInfo& result) noexcept {
    UniqueFd inspectFd(::dup(fd));
    if (inspectFd.get() < 0) return false;

    AMediaExtractor* extractor = AMediaExtractor_new();
    if (extractor == nullptr) return false;
    const media_status_t setStatus = AMediaExtractor_setDataSourceFd(
            extractor, inspectFd.get(), static_cast<off64_t>(offset), static_cast<off64_t>(length));
    if (setStatus != AMEDIA_OK) {
        AMediaExtractor_delete(extractor);
        return false;
    }

    bool found = false;
    const size_t trackCount = AMediaExtractor_getTrackCount(extractor);
    for (size_t index = 0; index < trackCount; ++index) {
        AMediaFormat* format = AMediaExtractor_getTrackFormat(extractor, index);
        if (format == nullptr) continue;
        const char* mime = nullptr;
        int32_t sampleRate = 0;
        int32_t channels = 0;
        int64_t durationUs = 0;
        const bool hasMime = AMediaFormat_getString(format, "mime", &mime);
        const bool hasRate = AMediaFormat_getInt32(format, "sample-rate", &sampleRate);
        const bool hasChannels = AMediaFormat_getInt32(format, "channel-count", &channels);
        const bool hasDuration = AMediaFormat_getInt64(format, "durationUs", &durationUs);
        if (hasMime && isAudioMime(mime) && hasRate && hasChannels && channels > 0 && channels <= 8) {
            result.mime = mime;
            result.sampleRate = sampleRate;
            result.channels = channels;
            result.frameCount = hasDuration && durationUs > 0
                    ? static_cast<int64_t>((durationUs * sampleRate) / 1000000LL)
                    : 0;
            found = true;
            AMediaFormat_delete(format);
            break;
        }
        AMediaFormat_delete(format);
    }
    AMediaExtractor_delete(extractor);
    return found;
}

class DeckDecoder final {
public:
    explicit DeckDecoder(int32_t outputSampleRate) noexcept : outputSampleRate_(outputSampleRate) {
        for (float& level : waveform_) level = 0.0f;
    }

    ~DeckDecoder() { stop(); }

    DeckDecoder(const DeckDecoder&) = delete;
    DeckDecoder& operator=(const DeckDecoder&) = delete;

    bool prepare(
            int fd,
            int64_t offset,
            int64_t length,
            int64_t trackId,
            const SourceInfo& sourceInfo) noexcept {
        stop();
        if (fd < 0 || offset < 0 || length <= 0 || sourceInfo.sampleRate <= 0) return false;
        UniqueFd duplicated(::dup(fd));
        if (duplicated.get() < 0) return false;
        const off64_t original = ::lseek64(duplicated.get(), 0, SEEK_CUR);
        if (original < 0) return false;
        if (::lseek64(duplicated.get(), original, SEEK_SET) < 0) return false;

        fd_ = std::move(duplicated);
        offset_ = offset;
        length_ = length;
        trackId_.store(trackId, std::memory_order_release);
        sourceRate_.store(sourceInfo.sampleRate, std::memory_order_release);
        sourceFrameCount_.store(sourceInfo.frameCount, std::memory_order_release);
        sourceChannels_ = std::min(sourceInfo.channels, static_cast<int32_t>(kMaxChannels));
        mime_ = sourceInfo.mime;
        positionQ32_.store(0, std::memory_order_release);
        state_.store(kStateLoading, std::memory_order_release);
        error_.store(kOk, std::memory_order_release);
        ring_.clear();
        waveformPublishCounter_ = 0;
        waveformWorking_.fill(0.0f);
        {
            std::lock_guard<std::mutex> lock(waveformMutex_);
            waveform_.fill(0.0f);
        }
        return true;
    }

    bool commit() noexcept {
        std::lock_guard<std::mutex> lock(workerMutex_);
        if (fd_.get() < 0 || worker_.joinable()) return false;
        stopRequested_.store(false, std::memory_order_release);
        worker_ = std::thread(&DeckDecoder::run, this);
        return true;
    }

    void stop() noexcept {
        stopRequested_.store(true, std::memory_order_release);
        wake_.notify_all();
        std::lock_guard<std::mutex> lock(workerMutex_);
        if (worker_.joinable()) worker_.join();
        playing_.store(false, std::memory_order_release);
        flushing_.store(false, std::memory_order_release);
    }

    bool enqueue(const CommandWire& command) noexcept {
        std::lock_guard<std::mutex> lock(commandMutex_);
        if (commandCount_ >= kCommandCapacity) return false;
        commands_[(commandRead_ + commandCount_) % kCommandCapacity] = command;
        ++commandCount_;
        wake_.notify_one();
        return true;
    }

    bool read(float& left, float& right) noexcept {
        if (!playing_.load(std::memory_order_acquire) || flushing_.load(std::memory_order_acquire)) {
            return false;
        }
        if (!ring_.read(left, right)) return false;
        const uint64_t step = sourceStepQ32_.load(std::memory_order_relaxed);
        positionQ32_.fetch_add(static_cast<int64_t>(step), std::memory_order_relaxed);
        return true;
    }

    void setPlaying(bool playing) noexcept { playing_.store(playing, std::memory_order_release); }
    void setOutputSampleRate(int32_t outputSampleRate) noexcept { outputSampleRate_ = outputSampleRate; }
    void setSourceStep(uint64_t stepQ32) noexcept { sourceStepQ32_.store(stepQ32, std::memory_order_release); }
    bool isPlaying() const noexcept { return playing_.load(std::memory_order_acquire); }
    int64_t sourceFrame() const noexcept {
        return positionQ32_.load(std::memory_order_acquire) >> 32;
    }
    int64_t sourceFrameCount() const noexcept { return sourceFrameCount_.load(std::memory_order_acquire); }
    int32_t sourceSampleRate() const noexcept { return sourceRate_.load(std::memory_order_acquire); }
    int64_t trackId() const noexcept { return trackId_.load(std::memory_order_acquire); }
    uint32_t state() const noexcept { return state_.load(std::memory_order_acquire); }
    jint error() const noexcept { return error_.load(std::memory_order_acquire); }

    uint32_t copyWaveform(float* destination, uint32_t capacity) const noexcept {
        if (destination == nullptr || capacity == 0U) return 0U;
        std::lock_guard<std::mutex> lock(waveformMutex_);
        const uint32_t count = std::min(capacity, kWaveformLevels);
        std::copy_n(waveform_.begin(), count, destination);
        return count;
    }

    const SpscFloatRing& ring() const noexcept { return ring_; }

private:
    bool dequeue(CommandWire& command) noexcept {
        std::lock_guard<std::mutex> lock(commandMutex_);
        if (commandCount_ == 0U) return false;
        command = commands_[commandRead_];
        commandRead_ = (commandRead_ + 1U) % kCommandCapacity;
        --commandCount_;
        return true;
    }

    void handleCommand(const CommandWire& command, AMediaExtractor* extractor, AMediaCodec* codec) noexcept {
        if (command.type == kPlay) {
            if (outputEos_) {
                resetPlayback(extractor, codec, sourceFrame() >= sourceFrameCount() ? 0 : sourceFrame());
            }
            playing_.store(true, std::memory_order_release);
            return;
        }
        if (command.type == kPause) {
            playing_.store(false, std::memory_order_release);
            return;
        }
        if (command.type != kSeek && command.type != kCue) return;

        const int64_t boundedFrame = std::max<int64_t>(
                0, std::min(command.sourceFrame, sourceFrameCount()));
        resetPlayback(extractor, codec, boundedFrame);
    }

    void resetPlayback(AMediaExtractor* extractor, AMediaCodec* codec, int64_t requestedFrame) noexcept {
        const int64_t boundedFrame = std::max<int64_t>(
                0, std::min(requestedFrame, sourceFrameCount()));
        flushing_.store(true, std::memory_order_release);
        ring_.clear();
        sourceQueue_.clear();
        resamplePhase_ = 0.0;
        decodedSourceFrame_ = boundedFrame;
        positionQ32_.store(boundedFrame << 32, std::memory_order_release);
        if (codec != nullptr) AMediaCodec_flush(codec);
        if (extractor != nullptr && sourceSampleRate() > 0) {
            const int64_t seekUs = (boundedFrame * 1000000LL) / sourceSampleRate();
            AMediaExtractor_seekTo(extractor, seekUs, AMEDIAEXTRACTOR_SEEK_CLOSEST_SYNC);
        }
        inputEos_ = false;
        outputEos_ = false;
        flushing_.store(false, std::memory_order_release);
    }

    void publishWaveform() noexcept {
        std::lock_guard<std::mutex> lock(waveformMutex_);
        std::copy(waveformWorking_.begin(), waveformWorking_.end(), waveform_.begin());
    }

    void updateWaveform(StereoFrame frame) noexcept {
        const int64_t total = sourceFrameCount();
        if (total <= 0) return;
        const uint64_t boundedFrame = static_cast<uint64_t>(std::min<int64_t>(decodedSourceFrame_, total - 1));
        const uint32_t bucket = static_cast<uint32_t>(
                std::min<uint64_t>(kWaveformLevels - 1U, (boundedFrame * kWaveformLevels) / total));
        const float peak = std::max(std::abs(frame.left), std::abs(frame.right));
        waveformWorking_[bucket] = std::max(waveformWorking_[bucket], std::min(1.0f, peak));
        ++waveformPublishCounter_;
        if (waveformPublishCounter_ >= 4096U) {
            waveformPublishCounter_ = 0;
            publishWaveform();
        }
    }

    bool feedInput(AMediaExtractor* extractor, AMediaCodec* codec) noexcept {
        if (inputEos_) return false;
        const ssize_t inputIndex = AMediaCodec_dequeueInputBuffer(codec, 0);
        if (inputIndex < 0) return false;
        size_t inputCapacity = 0;
        uint8_t* input = AMediaCodec_getInputBuffer(codec, static_cast<size_t>(inputIndex), &inputCapacity);
        if (input == nullptr || inputCapacity == 0U) return false;
        const ssize_t sampleSize = AMediaExtractor_readSampleData(extractor, input, inputCapacity);
        if (sampleSize < 0) {
            AMediaCodec_queueInputBuffer(
                    codec, static_cast<size_t>(inputIndex), 0, 0, 0, AMEDIACODEC_BUFFER_FLAG_END_OF_STREAM);
            inputEos_ = true;
            return true;
        }
        const int64_t sampleTime = AMediaExtractor_getSampleTime(extractor);
        const media_status_t queueStatus = AMediaCodec_queueInputBuffer(
                codec,
                static_cast<size_t>(inputIndex),
                0,
                static_cast<size_t>(sampleSize),
                static_cast<uint64_t>(std::max<int64_t>(0, sampleTime)),
                0);
        if (queueStatus != AMEDIA_OK) return false;
        AMediaExtractor_advance(extractor);
        return true;
    }

    void emitResampled() noexcept {
        const int32_t rate = sourceSampleRate();
        if (rate <= 0 || outputSampleRate_ <= 0) return;
        const double ratio = static_cast<double>(rate) / static_cast<double>(outputSampleRate_);
        while (sourceQueue_.size() >= 2U && ring_.availableToWrite() > 0U) {
            const StereoFrame first = sourceQueue_.peek(0U);
            const StereoFrame second = sourceQueue_.peek(1U);
            const float fraction = static_cast<float>(resamplePhase_);
            const float left = first.left + ((second.left - first.left) * fraction);
            const float right = first.right + ((second.right - first.right) * fraction);
            if (!ring_.write(left, right)) break;
            resamplePhase_ += ratio;
            while (resamplePhase_ >= 1.0 && sourceQueue_.size() > 1U) {
                resamplePhase_ -= 1.0;
                sourceQueue_.pop();
            }
        }
    }

    void processOutput(
            AMediaCodec* codec,
            const AMediaCodecBufferInfo& info,
            int32_t pcmChannels,
            int32_t bytesPerSample,
            bool queueAudio) noexcept {
        size_t outputCapacity = 0;
        uint8_t* output = AMediaCodec_getOutputBuffer(codec, static_cast<size_t>(outputIndex_), &outputCapacity);
        if (output == nullptr || info.size <= 0 || bytesPerSample <= 0 || pcmChannels <= 0) return;
        const size_t start = static_cast<size_t>(std::max(0, info.offset));
        const size_t end = std::min(outputCapacity, start + static_cast<size_t>(info.size));
        const size_t bytesPerFrame = static_cast<size_t>(bytesPerSample * pcmChannels);
        if (end <= start || bytesPerFrame == 0U) return;
        for (size_t cursor = start; cursor + bytesPerFrame <= end; cursor += bytesPerFrame) {
            StereoFrame frame{};
            if (bytesPerSample == 4) {
                const auto* samples = reinterpret_cast<const float*>(output + cursor);
                frame.left = samples[0];
                frame.right = pcmChannels > 1 ? samples[1] : samples[0];
            } else {
                const auto* samples = reinterpret_cast<const int16_t*>(output + cursor);
                frame.left = static_cast<float>(samples[0]) / 32768.0f;
                frame.right = pcmChannels > 1 ? static_cast<float>(samples[1]) / 32768.0f : frame.left;
            }
            updateWaveform(frame);
            ++decodedSourceFrame_;
            if (!queueAudio) continue;
            bool queued = sourceQueue_.push(frame);
            if (!queued) {
                emitResampled();
                queued = sourceQueue_.push(frame);
            }
            while (!queued && playing_.load(std::memory_order_acquire) &&
                    !stopRequested_.load(std::memory_order_acquire)) {
                emitResampled();
                queued = sourceQueue_.push(frame);
                if (!queued) std::this_thread::yield();
            }
            if (!queued) continue;
            emitResampled();
        }
    }

    bool analyzeWaveform(
            AMediaExtractor* extractor,
            AMediaCodec* codec,
            int32_t& pcmChannels,
            int32_t& pcmEncoding) noexcept {
        inputEos_ = false;
        outputEos_ = false;
        decodedSourceFrame_ = 0;
        waveformPublishCounter_ = 0;
        waveformWorking_.fill(0.0f);
        while (!stopRequested_.load(std::memory_order_acquire) && !outputEos_) {
            feedInput(extractor, codec);
            AMediaCodecBufferInfo info{};
            outputIndex_ = static_cast<int32_t>(AMediaCodec_dequeueOutputBuffer(codec, &info, 1000));
            if (outputIndex_ == AMEDIACODEC_INFO_OUTPUT_FORMAT_CHANGED) {
                AMediaFormat* outputFormat = AMediaCodec_getOutputFormat(codec);
                if (outputFormat != nullptr) {
                    AMediaFormat_getInt32(outputFormat, "channel-count", &pcmChannels);
                    AMediaFormat_getInt32(outputFormat, "pcm-encoding", &pcmEncoding);
                    AMediaFormat_delete(outputFormat);
                }
                continue;
            }
            if (outputIndex_ < 0) continue;
            const int32_t bytesPerSample = pcmEncoding == 4 ? 4 : 2;
            processOutput(codec, info, std::min(pcmChannels, static_cast<int32_t>(kMaxChannels)),
                    bytesPerSample, false);
            AMediaCodec_releaseOutputBuffer(codec, static_cast<size_t>(outputIndex_), false);
            if ((info.flags & AMEDIACODEC_BUFFER_FLAG_END_OF_STREAM) != 0U) {
                outputEos_ = true;
            }
        }
        if (stopRequested_.load(std::memory_order_acquire)) return false;
        publishWaveform();
        resetPlayback(extractor, codec, 0);
        return true;
    }

    void run() noexcept {
        AMediaExtractor* extractor = AMediaExtractor_new();
        AMediaCodec* codec = nullptr;
        if (extractor == nullptr || AMediaExtractor_setDataSourceFd(
                extractor, fd_.get(), static_cast<off64_t>(offset_), static_cast<off64_t>(length_)) != AMEDIA_OK) {
            if (extractor != nullptr) AMediaExtractor_delete(extractor);
            state_.store(kStateError, std::memory_order_release);
            error_.store(kDecoderFailure, std::memory_order_release);
            return;
        }

        bool selected = false;
        size_t selectedTrack = 0U;
        const size_t trackCount = AMediaExtractor_getTrackCount(extractor);
        for (size_t index = 0; index < trackCount; ++index) {
            AMediaFormat* format = AMediaExtractor_getTrackFormat(extractor, index);
            if (format == nullptr) continue;
            const char* mime = nullptr;
            const bool hasMime = AMediaFormat_getString(format, "mime", &mime);
            const bool matches = hasMime && mime_ == mime;
            if (!selected && matches && AMediaExtractor_selectTrack(extractor, index) == AMEDIA_OK) {
                selected = true;
                selectedTrack = index;
            }
            AMediaFormat_delete(format);
            if (selected) break;
        }
        if (!selected) {
            AMediaExtractor_delete(extractor);
            state_.store(kStateError, std::memory_order_release);
            error_.store(kUnsupportedFormat, std::memory_order_release);
            return;
        }

        codec = AMediaCodec_createDecoderByType(mime_.c_str());
        AMediaFormat* format = AMediaExtractor_getTrackFormat(extractor, selectedTrack);
        if (codec == nullptr || format == nullptr ||
                AMediaCodec_configure(codec, format, nullptr, nullptr, 0) != AMEDIA_OK ||
                AMediaCodec_start(codec) != AMEDIA_OK) {
            if (format != nullptr) AMediaFormat_delete(format);
            if (codec != nullptr) AMediaCodec_delete(codec);
            AMediaExtractor_delete(extractor);
            state_.store(kStateError, std::memory_order_release);
            error_.store(kDecoderFailure, std::memory_order_release);
            return;
        }
        AMediaFormat_delete(format);

        int32_t pcmChannels = sourceChannels_;
        int32_t pcmRate = sourceSampleRate();
        int32_t pcmEncoding = 2;
        if (!analyzeWaveform(extractor, codec, pcmChannels, pcmEncoding)) {
            if (codec != nullptr) {
                AMediaCodec_stop(codec);
                AMediaCodec_delete(codec);
            }
            AMediaExtractor_delete(extractor);
            if (!stopRequested_.load(std::memory_order_acquire)) {
                state_.store(kStateError, std::memory_order_release);
                error_.store(kDecoderFailure, std::memory_order_release);
            }
            return;
        }
        state_.store(kStateReady, std::memory_order_release);

        while (!stopRequested_.load(std::memory_order_acquire)) {
            CommandWire command{};
            while (dequeue(command)) handleCommand(command, extractor, codec);

            if (ring_.availableToRead() > 0U &&
                    ring_.availableToWrite() < 256U && sourceQueue_.size() < 2U) {
                std::unique_lock<std::mutex> lock(commandMutex_);
                wake_.wait_for(lock, std::chrono::milliseconds(2));
                continue;
            }

            if (!inputEos_) feedInput(extractor, codec);
            AMediaCodecBufferInfo info{};
            outputIndex_ = static_cast<int32_t>(AMediaCodec_dequeueOutputBuffer(codec, &info, 1000));
            if (outputIndex_ == AMEDIACODEC_INFO_OUTPUT_FORMAT_CHANGED) {
                AMediaFormat* outputFormat = AMediaCodec_getOutputFormat(codec);
                if (outputFormat != nullptr) {
                    AMediaFormat_getInt32(outputFormat, "sample-rate", &pcmRate);
                    AMediaFormat_getInt32(outputFormat, "channel-count", &pcmChannels);
                    AMediaFormat_getInt32(outputFormat, "pcm-encoding", &pcmEncoding);
                    AMediaFormat_delete(outputFormat);
                }
                continue;
            }
            if (outputIndex_ >= 0) {
                const int32_t bytesPerSample = pcmEncoding == 4 ? 4 : 2;
                processOutput(codec, info, std::min(pcmChannels, static_cast<int32_t>(kMaxChannels)),
                        bytesPerSample, true);
                AMediaCodec_releaseOutputBuffer(codec, static_cast<size_t>(outputIndex_), false);
                if ((info.flags & AMEDIACODEC_BUFFER_FLAG_END_OF_STREAM) != 0U) {
                    outputEos_ = true;
                }
            }
            if (outputEos_ && sourceQueue_.size() < 2U) {
                emitResampled();
                if (ring_.availableToRead() == 0U) {
                    playing_.store(false, std::memory_order_release);
                }
            }
            publishWaveform();
        }

        if (codec != nullptr) {
            AMediaCodec_stop(codec);
            AMediaCodec_delete(codec);
        }
        AMediaExtractor_delete(extractor);
    }

    UniqueFd fd_;
    int64_t offset_ = 0;
    int64_t length_ = 0;
    std::string mime_;
    int32_t outputSampleRate_ = 48000;
    int32_t sourceChannels_ = 2;

    std::atomic<int64_t> trackId_{0};
    std::atomic<int32_t> sourceRate_{0};
    std::atomic<int64_t> sourceFrameCount_{0};
    std::atomic<int64_t> positionQ32_{0};
    std::atomic<uint64_t> sourceStepQ32_{0};
    std::atomic<bool> playing_{false};
    std::atomic<bool> flushing_{false};
    std::atomic<bool> stopRequested_{false};
    std::atomic<uint32_t> state_{kStateEmpty};
    std::atomic<jint> error_{kOk};

    SpscFloatRing ring_;
    SourceFrameQueue sourceQueue_;
    double resamplePhase_ = 0.0;
    int64_t decodedSourceFrame_ = 0;
    uint32_t waveformPublishCounter_ = 0;
    std::array<float, kWaveformLevels> waveformWorking_{};
    mutable std::mutex waveformMutex_;
    std::array<float, kWaveformLevels> waveform_{};

    std::mutex commandMutex_;
    std::condition_variable wake_;
    std::array<CommandWire, kCommandCapacity> commands_{};
    uint32_t commandRead_ = 0;
    uint32_t commandCount_ = 0;
    std::mutex workerMutex_;
    std::thread worker_;

    bool inputEos_ = false;
    bool outputEos_ = false;
    int32_t outputIndex_ = -1;
};

class NativeAudioEngine final : public oboe::AudioStreamDataCallback {
public:
    NativeAudioEngine() noexcept
            : deckA_(48000), deckB_(48000) {
        std::shared_ptr<oboe::AudioStream> stream;
        oboe::AudioStreamBuilder builder;
        builder.setDirection(oboe::Direction::Output)
                ->setChannelCount(2)
                ->setFormat(oboe::AudioFormat::Float)
                ->setSharingMode(oboe::SharingMode::Shared)
                ->setPerformanceMode(oboe::PerformanceMode::LowLatency)
                ->setUsage(oboe::Usage::Media)
                ->setContentType(oboe::ContentType::Music)
                ->setDataCallback(this);
        const oboe::Result result = builder.openStream(stream);
        if (result != oboe::Result::OK || !stream) return;
        stream_ = std::move(stream);
        outputSampleRate_ = stream_->getSampleRate();
        if (outputSampleRate_ <= 0 || stream_->getChannelCount() <= 0) {
            stream_->close();
            stream_.reset();
            return;
        }
        deckA_.setOutputSampleRate(outputSampleRate_);
        deckB_.setOutputSampleRate(outputSampleRate_);
        crossfader_.store(0.5f, std::memory_order_release);
        crossfadeGainA_.store(0.70710677f, std::memory_order_release);
        crossfadeGainB_.store(0.70710677f, std::memory_order_release);
    }

    ~NativeAudioEngine() override {
        deckA_.stop();
        deckB_.stop();
        if (stream_) {
            stream_->requestStop();
            stream_->close();
            stream_.reset();
        }
        magic_.store(0, std::memory_order_release);
    }

    bool valid() const noexcept {
        return magic_.load(std::memory_order_acquire) == kMagic && static_cast<bool>(stream_);
    }

    jint prepare(
            uint32_t deck,
            int fd,
            int64_t offset,
            int64_t length,
            int64_t trackId) noexcept {
        if (!valid() || fd < 0 || length <= 0) return kInvalidArgument;
        SourceInfo info{};
        if (!inspectSource(fd, offset, length, info)) return kUnsupportedFormat;
        DeckDecoder& target = deck == 0U ? deckA_ : deckB_;
        target.setOutputSampleRate(outputSampleRate_);
        if (!target.prepare(fd, offset, length, trackId, info)) return kNonSeekableSource;
        const uint64_t step = static_cast<uint64_t>(
                std::max(1.0, (static_cast<double>(info.sampleRate) / outputSampleRate_) * kQ32));
        target.setSourceStep(step);
        return kOk;
    }

    jint commit(uint32_t deck) noexcept {
        if (!valid()) return kInvalidHandle;
        return (deck == 0U ? deckA_ : deckB_).commit() ? kOk : kDecoderFailure;
    }

    jint enqueue(const CommandWire& command) noexcept {
        if (!valid() || command.deck > 1U || command.sourceFrame < 0) return kInvalidArgument;
        DeckDecoder& deck = command.deck == 0U ? deckA_ : deckB_;
        if (!deck.enqueue(command)) return kQueueFull;
        if (command.type == kPlay) {
            deck.setPlaying(true);
            startOutput();
        } else if (command.type == kPause || command.type == kCue) {
            deck.setPlaying(false);
        }
        return kOk;
    }

    jint setParameter(jint parameterId, float value) noexcept {
        if (!valid() || parameterId != 1) return kInvalidArgument;
        const float bounded = std::max(0.0f, std::min(1.0f, value));
        const float angle = bounded * 1.57079632679f;
        crossfader_.store(bounded, std::memory_order_release);
        crossfadeGainA_.store(std::cos(angle), std::memory_order_release);
        crossfadeGainB_.store(std::sin(angle), std::memory_order_release);
        return kOk;
    }

    jint readSnapshot(void* destination, size_t capacity) const noexcept {
        if (!valid() || destination == nullptr || capacity < sizeof(SnapshotHeaderWire) + (2U * sizeof(DeckSnapshotWire))) {
            return kInvalidArgument;
        }
        auto* output = static_cast<uint8_t*>(destination);
        SnapshotHeaderWire header{
                kAbiVersion,
                static_cast<uint32_t>(sizeof(SnapshotHeaderWire) + (2U * sizeof(DeckSnapshotWire))),
                outputSampleRate_,
                crossfader_.load(std::memory_order_acquire),
        };
        std::memcpy(output, &header, sizeof(header));
        writeDeck(output + sizeof(header), deckA_);
        writeDeck(output + sizeof(header) + sizeof(DeckSnapshotWire), deckB_);
        return kOk;
    }

    jint readWaveform(uint32_t deckIndex, void* destination, size_t capacity) const noexcept {
        if (!valid() || destination == nullptr || capacity < sizeof(WaveformHeaderWire)) return kInvalidArgument;
        const DeckDecoder& deck = deckIndex == 0U ? deckA_ : deckB_;
        const size_t required = sizeof(WaveformHeaderWire) + (kWaveformLevels * sizeof(float));
        if (capacity < required) return kInvalidArgument;
        auto* output = static_cast<uint8_t*>(destination);
        const WaveformHeaderWire header{
                kAbiVersion,
                static_cast<uint32_t>(required),
                deck.sourceSampleRate(),
                static_cast<int32_t>(kWaveformLevels),
                deck.sourceFrameCount(),
        };
        std::memcpy(output, &header, sizeof(header));
        const uint32_t copied = deck.copyWaveform(
                reinterpret_cast<float*>(output + sizeof(header)), kWaveformLevels);
        if (copied < kWaveformLevels) return kDecoderFailure;
        return kOk;
    }

    oboe::DataCallbackResult onAudioReady(
            oboe::AudioStream* audioStream, void* audioData, int32_t numFrames) noexcept override {
        if (audioStream == nullptr || audioData == nullptr || numFrames <= 0) {
            return oboe::DataCallbackResult::Continue;
        }
        auto* output = static_cast<float*>(audioData);
        const int32_t channels = audioStream->getChannelCount();
        const float gainA = crossfadeGainA_.load(std::memory_order_relaxed);
        const float gainB = crossfadeGainB_.load(std::memory_order_relaxed);
        for (int32_t frame = 0; frame < numFrames; ++frame) {
            float leftA = 0.0f;
            float rightA = 0.0f;
            float leftB = 0.0f;
            float rightB = 0.0f;
            const bool hasA = deckA_.read(leftA, rightA);
            const bool hasB = deckB_.read(leftB, rightB);
            const float left = (hasA ? leftA * gainA : 0.0f) + (hasB ? leftB * gainB : 0.0f);
            const float right = (hasA ? rightA * gainA : 0.0f) + (hasB ? rightB * gainB : 0.0f);
            if (channels == 1) {
                output[frame] = (left + right) * 0.5f;
            } else {
                output[frame * channels] = left;
                output[(frame * channels) + 1] = right;
                for (int32_t channel = 2; channel < channels; ++channel) {
                    output[(frame * channels) + channel] = 0.0f;
                }
            }
        }
        return oboe::DataCallbackResult::Continue;
    }

private:
    static constexpr uint64_t kMagic = 0x444A415544494F31ULL;

    void startOutput() noexcept {
        if (!stream_ || outputStarted_.exchange(true, std::memory_order_acq_rel)) return;
        if (stream_->requestStart() != oboe::Result::OK) outputStarted_.store(false, std::memory_order_release);
    }

    static void writeDeck(uint8_t* destination, const DeckDecoder& deck) noexcept {
        const DeckSnapshotWire snapshot{
                deck.trackId(),
                deck.sourceFrame(),
                deck.sourceFrameCount(),
                deck.sourceSampleRate(),
                deck.state(),
                deck.isPlaying() ? 1U : 0U,
                0U,
        };
        std::memcpy(destination, &snapshot, sizeof(snapshot));
    }

    mutable std::atomic<uint64_t> magic_{kMagic};
    int32_t outputSampleRate_ = 48000;
    std::shared_ptr<oboe::AudioStream> stream_;
    std::atomic<bool> outputStarted_{false};
    std::atomic<float> crossfader_{0.5f};
    std::atomic<float> crossfadeGainA_{0.70710677f};
    std::atomic<float> crossfadeGainB_{0.70710677f};
    DeckDecoder deckA_;
    DeckDecoder deckB_;
};

std::mutex gHandleMutex;

NativeAudioEngine* fromHandle(jlong handle) noexcept {
    if (handle == 0) return nullptr;
    auto* engine = reinterpret_cast<NativeAudioEngine*>(static_cast<uintptr_t>(handle));
    return engine->valid() ? engine : nullptr;
}

bool readDirectBuffer(JNIEnv* env, jobject buffer, void*& address, jlong& capacity) noexcept {
    if (env == nullptr || buffer == nullptr) return false;
    address = env->GetDirectBufferAddress(buffer);
    capacity = env->GetDirectBufferCapacity(buffer);
    return address != nullptr && capacity > 0;
}

extern "C" JNIEXPORT jlong JNICALL
Java_com_diego_dj_audio_engine_NativeAudioBridge_nativeCreate(JNIEnv*, jclass) {
    auto engine = std::make_unique<NativeAudioEngine>();
    if (!engine->valid()) return 0;
    const jlong handle = static_cast<jlong>(reinterpret_cast<uintptr_t>(engine.get()));
    std::lock_guard<std::mutex> lock(gHandleMutex);
    engine.release();
    return handle;
}

extern "C" JNIEXPORT void JNICALL
Java_com_diego_dj_audio_engine_NativeAudioBridge_nativeDestroy(JNIEnv*, jclass, jlong handle) {
    std::lock_guard<std::mutex> lock(gHandleMutex);
    auto* engine = reinterpret_cast<NativeAudioEngine*>(static_cast<uintptr_t>(handle));
    if (engine != nullptr && engine->valid()) delete engine;
}

extern "C" JNIEXPORT jint JNICALL
Java_com_diego_dj_audio_engine_NativeAudioBridge_nativePrepareOriginal(
        JNIEnv* env,
        jclass,
        jlong handle,
        jint deck,
        jint fd,
        jlong offset,
        jlong length,
        jobject source) {
    void* sourceAddress = nullptr;
    jlong sourceCapacity = 0;
    if (!readDirectBuffer(env, source, sourceAddress, sourceCapacity) ||
            sourceCapacity < static_cast<jlong>(sizeof(SourceWire))) {
        return kInvalidArgument;
    }
    SourceWire wire{};
    std::memcpy(&wire, sourceAddress, sizeof(wire));
    if (wire.abiVersion != kAbiVersion || wire.structSize < sizeof(SourceWire)) return kInvalidArgument;
    NativeAudioEngine* engine = fromHandle(handle);
    if (engine == nullptr) return kInvalidHandle;
    return engine->prepare(static_cast<uint32_t>(deck), fd, offset, length, wire.trackId);
}

extern "C" JNIEXPORT jint JNICALL
Java_com_diego_dj_audio_engine_NativeAudioBridge_nativeCommitLoad(
        JNIEnv*, jclass, jlong handle, jint deck) {
    NativeAudioEngine* engine = fromHandle(handle);
    return engine == nullptr ? kInvalidHandle : engine->commit(static_cast<uint32_t>(deck));
}

extern "C" JNIEXPORT jint JNICALL
Java_com_diego_dj_audio_engine_NativeAudioBridge_nativeEnqueueCommand(
        JNIEnv* env, jclass, jlong handle, jobject command) {
    void* commandAddress = nullptr;
    jlong commandCapacity = 0;
    if (!readDirectBuffer(env, command, commandAddress, commandCapacity) ||
            commandCapacity < static_cast<jlong>(sizeof(CommandWire))) {
        return kInvalidArgument;
    }
    CommandWire wire{};
    std::memcpy(&wire, commandAddress, sizeof(wire));
    if (wire.abiVersion != kAbiVersion || wire.structSize < sizeof(CommandWire)) return kInvalidArgument;
    NativeAudioEngine* engine = fromHandle(handle);
    return engine == nullptr ? kInvalidHandle : engine->enqueue(wire);
}

extern "C" JNIEXPORT jint JNICALL
Java_com_diego_dj_audio_engine_NativeAudioBridge_nativeSetParameter(
        JNIEnv*, jclass, jlong handle, jint parameterId, jfloat value, jlong) {
    NativeAudioEngine* engine = fromHandle(handle);
    return engine == nullptr ? kInvalidHandle : engine->setParameter(parameterId, value);
}

extern "C" JNIEXPORT jint JNICALL
Java_com_diego_dj_audio_engine_NativeAudioBridge_nativeReadSnapshot(
        JNIEnv* env, jclass, jlong handle, jobject destination) {
    void* destinationAddress = nullptr;
    jlong capacity = 0;
    if (!readDirectBuffer(env, destination, destinationAddress, capacity)) return kInvalidArgument;
    NativeAudioEngine* engine = fromHandle(handle);
    return engine == nullptr ? kInvalidHandle : engine->readSnapshot(destinationAddress, static_cast<size_t>(capacity));
}

extern "C" JNIEXPORT jint JNICALL
Java_com_diego_dj_audio_engine_NativeAudioBridge_nativeReadWaveform(
        JNIEnv* env, jclass, jlong handle, jint deck, jobject destination) {
    void* destinationAddress = nullptr;
    jlong capacity = 0;
    if (!readDirectBuffer(env, destination, destinationAddress, capacity)) return kInvalidArgument;
    NativeAudioEngine* engine = fromHandle(handle);
    return engine == nullptr
            ? kInvalidHandle
            : engine->readWaveform(static_cast<uint32_t>(deck), destinationAddress, static_cast<size_t>(capacity));
}

}  // namespace
