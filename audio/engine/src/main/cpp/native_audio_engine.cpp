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

constexpr uint32_t kAbiVersion = 2;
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

// DJ EQ: cruce LOW/MID en 250 Hz y MID/HIGH en 2.5 kHz con splits complementarios de primer
// orden (low + mid + high == input exacto con ganancias unitarias). Ganancia 0 == kill real.
constexpr float kEqLowCrossoverHz = 250.0f;
constexpr float kEqHighCrossoverHz = 2500.0f;
constexpr float kMaxDeckGain = 4.0f;
constexpr float kGainSmoothingSeconds = 0.005f;
constexpr uint32_t kDeckGainSlots = 4;  // trim, low, mid, high
constexpr uint32_t kDeckGainCount = 2 * kDeckGainSlots;
constexpr uint32_t kMaxStems = 4;  // vocals, drums, bass, other (orden del enum Kotlin `Stem`)
constexpr uint32_t kStemGainCount = 2 * kMaxStems;
constexpr int32_t kStemPresetCount = 5;

// Ganancias por preset en orden VOCALS, DRUMS, BASS, OTHER; los ordinales replican el enum
// Kotlin `StemPreset` (ALL, INSTRUMENTAL, ACAPELLA, RHYTHM, DRUMS).
constexpr float kStemPresetGains[kStemPresetCount][kMaxStems] = {
        {1.0f, 1.0f, 1.0f, 1.0f},
        {0.0f, 1.0f, 1.0f, 1.0f},
        {1.0f, 0.0f, 0.0f, 0.0f},
        {0.0f, 1.0f, 1.0f, 0.0f},
        {0.0f, 1.0f, 0.0f, 0.0f},
};

enum ParameterId : jint {
    kParamCrossfader = 1,
    kParamDeckGainBase = 2,   // 2..9 = deck * 4 + {trim, low, mid, high}
    kParamStemGainBase = 10,  // 10..17 = deck * 4 + {vocals, drums, bass, other}
};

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
    uint32_t hasStems;
    int32_t presetOrdinal;
    float stemGains[kMaxStems];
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
static_assert(sizeof(DeckSnapshotWire) == 64, "DeckSnapshotWire ABI changed");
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

class OnePoleLowPass final {
public:
    void setCoefficient(float coefficient) noexcept { coefficient_ = coefficient; }
    float process(float sample) noexcept {
        state_ += coefficient_ * (sample - state_);
        return state_;
    }

private:
    float coefficient_ = 1.0f;
    float state_ = 0.0f;
};

float onePoleCoefficient(float cutoffHz, float sampleRate) noexcept {
    return 1.0f - std::exp(-6.28318530718f * cutoffHz / sampleRate);
}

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
    explicit DeckDecoder(int32_t outputSampleRate = 48000) noexcept : outputSampleRate_(outputSampleRate) {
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
        flushPending_.store(false, std::memory_order_release);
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

    bool hasCommandCapacity() noexcept {
        std::lock_guard<std::mutex> lock(commandMutex_);
        return commandCount_ < kCommandCapacity;
    }

    bool enqueue(const CommandWire& command) noexcept {
        std::lock_guard<std::mutex> lock(commandMutex_);
        if (commandCount_ >= kCommandCapacity) return false;
        commands_[(commandRead_ + commandCount_) % kCommandCapacity] = command;
        ++commandCount_;
        if (command.type == kSeek || command.type == kCue) {
            flushPending_.store(true, std::memory_order_release);
        }
        wake_.notify_one();
        return true;
    }

    // El gating de reproducción vive en el deck (unidad de 1 o 4 decoders): así los cuatro
    // stems consumen frame a frame en lockstep o no consume ninguno, y no pueden derivar.
    bool readable() const noexcept {
        return !flushing_.load(std::memory_order_acquire) && ring_.availableToRead() > 0U;
    }

    bool readFrame(float& left, float& right) noexcept {
        if (flushing_.load(std::memory_order_acquire)) return false;
        if (!ring_.read(left, right)) return false;
        const uint64_t step = sourceStepQ32_.load(std::memory_order_relaxed);
        positionQ32_.fetch_add(static_cast<int64_t>(step), std::memory_order_relaxed);
        return true;
    }

    /** Deja el slot vacío y sin worker; usado al cambiar de stems a original o al recargar. */
    void unload() noexcept {
        stop();
        ring_.clear();
        trackId_.store(0, std::memory_order_release);
        sourceFrameCount_.store(0, std::memory_order_release);
        sourceRate_.store(0, std::memory_order_release);
        positionQ32_.store(0, std::memory_order_release);
        state_.store(kStateEmpty, std::memory_order_release);
        error_.store(kOk, std::memory_order_release);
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

        flushPending_.store(false, std::memory_order_release);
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
            // Un seek/cue pendiente va a descartar todo lo encolado: salir de la espera de
            // hueco en el ring para atender el comando en cuanto antes.
            while (!queued && playing_.load(std::memory_order_acquire) &&
                    !stopRequested_.load(std::memory_order_acquire) &&
                    !flushPending_.load(std::memory_order_acquire)) {
                emitResampled();
                queued = sourceQueue_.push(frame);
                if (!queued) std::this_thread::yield();
            }
            if (flushPending_.load(std::memory_order_acquire)) return;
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
    std::atomic<bool> flushPending_{false};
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

/**
 * Un deck es una unidad de 1 decoder (original) o kMaxStems decoders sample-locked (stems).
 * El flag de reproducción vive aquí: el callback consume de todos los slots o de ninguno.
 */
struct DeckUnit final {
    std::array<DeckDecoder, kMaxStems> slots;
    std::atomic<uint32_t> stemCount{0};  // 0 = vacío, 1 = original, kMaxStems = stems
    std::atomic<bool> playing{false};
    std::atomic<int32_t> presetOrdinal{0};

    DeckDecoder& primary() noexcept { return slots[0]; }
    const DeckDecoder& primary() const noexcept { return slots[0]; }

    void stopAll() noexcept {
        playing.store(false, std::memory_order_release);
        for (auto& slot : slots) slot.stop();
    }

    void unloadAll() noexcept {
        playing.store(false, std::memory_order_release);
        stemCount.store(0, std::memory_order_release);
        for (auto& slot : slots) slot.unload();
    }
};

class NativeAudioEngine final : public oboe::AudioStreamDataCallback {
public:
    NativeAudioEngine() noexcept {
        configureDsp();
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
        for (auto& slot : deckA_.slots) slot.setOutputSampleRate(outputSampleRate_);
        for (auto& slot : deckB_.slots) slot.setOutputSampleRate(outputSampleRate_);
        configureDsp();
        crossfader_.store(0.5f, std::memory_order_release);
        crossfadeGainA_.store(0.70710677f, std::memory_order_release);
        crossfadeGainB_.store(0.70710677f, std::memory_order_release);
    }

    ~NativeAudioEngine() override {
        deckA_.stopAll();
        deckB_.stopAll();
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
        DeckUnit& unit = deck == 0U ? deckA_ : deckB_;
        // Detener consumo y limpiar slots de un set de stems anterior antes de tocar el slot 0.
        unit.playing.store(false, std::memory_order_release);
        unit.stemCount.store(0, std::memory_order_release);
        for (uint32_t slot = 1; slot < kMaxStems; ++slot) unit.slots[slot].unload();
        DeckDecoder& target = unit.primary();
        target.setOutputSampleRate(outputSampleRate_);
        if (!target.prepare(fd, offset, length, trackId, info)) return kNonSeekableSource;
        target.setSourceStep(sourceStepFor(info.sampleRate));
        unit.presetOrdinal.store(0, std::memory_order_release);
        unit.stemCount.store(1U, std::memory_order_release);
        return kOk;
    }

    jint prepareStems(
            uint32_t deck,
            const int32_t* fds,
            const int64_t* offsets,
            const int64_t* lengths,
            int64_t trackId) noexcept {
        if (!valid() || fds == nullptr || offsets == nullptr || lengths == nullptr) {
            return kInvalidArgument;
        }
        std::array<SourceInfo, kMaxStems> infos{};
        for (uint32_t stem = 0; stem < kMaxStems; ++stem) {
            if (fds[stem] < 0 || lengths[stem] <= 0) return kInvalidArgument;
            if (!inspectSource(fds[stem], offsets[stem], lengths[stem], infos[stem])) {
                return kUnsupportedFormat;
            }
        }
        const int32_t rate = infos[0].sampleRate;
        if (rate <= 0) return kUnsupportedFormat;
        int64_t minFrames = infos[0].frameCount;
        int64_t maxFrames = infos[0].frameCount;
        for (const SourceInfo& info : infos) {
            if (info.sampleRate != rate) return kUnsupportedFormat;
            minFrames = std::min(minFrames, info.frameCount);
            maxFrames = std::max(maxFrames, info.frameCount);
        }
        // Los cuatro stems deben ser el mismo material: se tolera solo el redondeo de duración
        // del contenedor (100 ms). El frame count canónico del set es el mínimo.
        if (minFrames <= 0 || maxFrames - minFrames > rate / 10) return kUnsupportedFormat;

        DeckUnit& unit = deck == 0U ? deckA_ : deckB_;
        unit.playing.store(false, std::memory_order_release);
        unit.stemCount.store(0, std::memory_order_release);
        const uint64_t step = sourceStepFor(rate);
        for (uint32_t stem = 0; stem < kMaxStems; ++stem) {
            SourceInfo info = infos[stem];
            info.frameCount = minFrames;
            DeckDecoder& slot = unit.slots[stem];
            slot.setOutputSampleRate(outputSampleRate_);
            if (!slot.prepare(fds[stem], offsets[stem], lengths[stem], trackId, info)) {
                unit.unloadAll();
                return kNonSeekableSource;
            }
            slot.setSourceStep(step);
        }
        // Un set recién cargado arranca audible: preset ALL y ganancias unitarias confirmadas.
        const uint32_t gainBase = deck * kMaxStems;
        for (uint32_t stem = 0; stem < kMaxStems; ++stem) {
            stemGainTargets_[gainBase + stem].store(1.0f, std::memory_order_release);
        }
        unit.presetOrdinal.store(0, std::memory_order_release);
        unit.stemCount.store(kMaxStems, std::memory_order_release);
        return kOk;
    }

    jint commit(uint32_t deck) noexcept {
        if (!valid()) return kInvalidHandle;
        DeckUnit& unit = deck == 0U ? deckA_ : deckB_;
        const uint32_t count = unit.stemCount.load(std::memory_order_acquire);
        if (count == 0U) return kInvalidArgument;
        for (uint32_t slot = 0; slot < count; ++slot) {
            if (!unit.slots[slot].commit()) {
                unit.unloadAll();
                return kDecoderFailure;
            }
        }
        return kOk;
    }

    jint enqueue(const CommandWire& command) noexcept {
        if (!valid() || command.deck > 1U || command.sourceFrame < 0) return kInvalidArgument;
        DeckUnit& unit = command.deck == 0U ? deckA_ : deckB_;
        if (command.type == kPreset) {
            if (command.preset < 0 || command.preset >= kStemPresetCount) return kInvalidArgument;
            const uint32_t gainBase = command.deck * kMaxStems;
            for (uint32_t stem = 0; stem < kMaxStems; ++stem) {
                stemGainTargets_[gainBase + stem].store(
                        kStemPresetGains[command.preset][stem], std::memory_order_release);
            }
            unit.presetOrdinal.store(command.preset, std::memory_order_release);
            return kOk;
        }
        const uint32_t count = unit.stemCount.load(std::memory_order_acquire);
        if (count == 0U) return kInvalidArgument;
        // Entrega todo-o-nada: un seek aplicado a tres de cuatro stems los desalinearía.
        for (uint32_t slot = 0; slot < count; ++slot) {
            if (!unit.slots[slot].hasCommandCapacity()) return kQueueFull;
        }
        for (uint32_t slot = 0; slot < count; ++slot) {
            if (!unit.slots[slot].enqueue(command)) return kQueueFull;
        }
        if (command.type == kPlay) {
            unit.playing.store(true, std::memory_order_release);
            startOutput();
        } else if (command.type == kPause || command.type == kCue) {
            unit.playing.store(false, std::memory_order_release);
        }
        return kOk;
    }

    jint setParameter(jint parameterId, float value) noexcept {
        if (!valid() || std::isnan(value)) return kInvalidArgument;
        if (parameterId == kParamCrossfader) {
            const float bounded = std::max(0.0f, std::min(1.0f, value));
            const float angle = bounded * 1.57079632679f;
            crossfader_.store(bounded, std::memory_order_release);
            crossfadeGainA_.store(std::cos(angle), std::memory_order_release);
            crossfadeGainB_.store(std::sin(angle), std::memory_order_release);
            return kOk;
        }
        if (parameterId >= kParamDeckGainBase &&
                parameterId < kParamDeckGainBase + static_cast<jint>(kDeckGainCount)) {
            const float bounded = std::max(0.0f, std::min(kMaxDeckGain, value));
            deckGainTargets_[static_cast<uint32_t>(parameterId - kParamDeckGainBase)]
                    .store(bounded, std::memory_order_release);
            return kOk;
        }
        if (parameterId >= kParamStemGainBase &&
                parameterId < kParamStemGainBase + static_cast<jint>(kStemGainCount)) {
            const float bounded = std::max(0.0f, std::min(1.0f, value));
            stemGainTargets_[static_cast<uint32_t>(parameterId - kParamStemGainBase)]
                    .store(bounded, std::memory_order_release);
            return kOk;
        }
        return kInvalidArgument;
    }

    jint readSnapshot(void* destination, size_t capacity) const noexcept {
        if (!valid() || destination == nullptr || capacity < sizeof(SnapshotHeaderWire) + (2U * sizeof(DeckSnapshotWire))) {
            return kInvalidArgument;
        }
        refreshOutputLatency();
        auto* output = static_cast<uint8_t*>(destination);
        SnapshotHeaderWire header{
                kAbiVersion,
                static_cast<uint32_t>(sizeof(SnapshotHeaderWire) + (2U * sizeof(DeckSnapshotWire))),
                outputSampleRate_,
                crossfader_.load(std::memory_order_acquire),
        };
        const float latencyMs = outputLatencyMs_.load(std::memory_order_acquire);
        std::memcpy(output, &header, sizeof(header));
        writeDeck(output + sizeof(header), deckA_, 0U, latencyMs);
        writeDeck(output + sizeof(header) + sizeof(DeckSnapshotWire), deckB_, 1U, latencyMs);
        return kOk;
    }

    jint readWaveform(uint32_t deckIndex, void* destination, size_t capacity) const noexcept {
        if (!valid() || destination == nullptr || capacity < sizeof(WaveformHeaderWire)) return kInvalidArgument;
        const DeckUnit& unit = deckIndex == 0U ? deckA_ : deckB_;
        const DeckDecoder& primary = unit.primary();
        const size_t required = sizeof(WaveformHeaderWire) + (kWaveformLevels * sizeof(float));
        if (capacity < required) return kInvalidArgument;
        auto* output = static_cast<uint8_t*>(destination);
        const WaveformHeaderWire header{
                kAbiVersion,
                static_cast<uint32_t>(required),
                primary.sourceSampleRate(),
                static_cast<int32_t>(kWaveformLevels),
                primary.sourceFrameCount(),
        };
        std::memcpy(output, &header, sizeof(header));
        auto* levels = reinterpret_cast<float*>(output + sizeof(header));
        const uint32_t copied = primary.copyWaveform(levels, kWaveformLevels);
        if (copied < kWaveformLevels) return kDecoderFailure;
        // Con stems la forma de onda visible es el pico por bucket de las cuatro capas: representa
        // la suma audible mejor que cualquier stem individual. Se ejecuta en el hilo de polling.
        const uint32_t count = unit.stemCount.load(std::memory_order_acquire);
        if (count > 1U) {
            std::array<float, kWaveformLevels> layer{};
            for (uint32_t slot = 1; slot < count; ++slot) {
                if (unit.slots[slot].copyWaveform(layer.data(), kWaveformLevels) < kWaveformLevels) {
                    continue;
                }
                for (uint32_t level = 0; level < kWaveformLevels; ++level) {
                    levels[level] = std::max(levels[level], layer[level]);
                }
            }
        }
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
            for (uint32_t slot = 0; slot < kDeckGainCount; ++slot) {
                const float target = deckGainTargets_[slot].load(std::memory_order_relaxed);
                deckGainsSmoothed_[slot] += (target - deckGainsSmoothed_[slot]) * gainSmoothingCoeff_;
            }
            for (uint32_t slot = 0; slot < kStemGainCount; ++slot) {
                const float target = stemGainTargets_[slot].load(std::memory_order_relaxed);
                stemGainsSmoothed_[slot] += (target - stemGainsSmoothed_[slot]) * gainSmoothingCoeff_;
            }
            float leftA = 0.0f;
            float rightA = 0.0f;
            float leftB = 0.0f;
            float rightB = 0.0f;
            readDeckFrame(deckA_, 0U, leftA, rightA);
            readDeckFrame(deckB_, kMaxStems, leftB, rightB);
            const float left = (processDeckChannel(0U, 0U, leftA) * gainA) +
                    (processDeckChannel(1U, 0U, leftB) * gainB);
            const float right = (processDeckChannel(0U, 1U, rightA) * gainA) +
                    (processDeckChannel(1U, 1U, rightB) * gainB);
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

    void configureDsp() noexcept {
        const float rate = static_cast<float>(std::max(1, outputSampleRate_));
        const float lowCoefficient = onePoleCoefficient(kEqLowCrossoverHz, rate);
        const float midCoefficient = onePoleCoefficient(kEqHighCrossoverHz, rate);
        for (uint32_t deck = 0; deck < 2U; ++deck) {
            for (uint32_t channel = 0; channel < 2U; ++channel) {
                lowSplit_[deck][channel].setCoefficient(lowCoefficient);
                midSplit_[deck][channel].setCoefficient(midCoefficient);
            }
        }
        gainSmoothingCoeff_ = 1.0f - std::exp(-1.0f / (kGainSmoothingSeconds * rate));
        for (auto& target : deckGainTargets_) target.store(1.0f, std::memory_order_release);
        deckGainsSmoothed_.fill(1.0f);
        for (auto& target : stemGainTargets_) target.store(1.0f, std::memory_order_release);
        stemGainsSmoothed_.fill(1.0f);
    }

    uint64_t sourceStepFor(int32_t sourceSampleRate) const noexcept {
        return static_cast<uint64_t>(std::max(
                1.0, (static_cast<double>(sourceSampleRate) / outputSampleRate_) * kQ32));
    }

    // Solo se invoca desde el callback. Consume un frame de cada slot activo o de ninguno:
    // la desalineación entre stems queda acotada a las carreras de flush, que el reset del
    // seek vuelve a alinear.
    bool readDeckFrame(DeckUnit& unit, uint32_t stemGainBase, float& left, float& right) noexcept {
        const uint32_t count = unit.stemCount.load(std::memory_order_relaxed);
        if (count == 0U || !unit.playing.load(std::memory_order_relaxed)) return false;
        if (count == 1U) return unit.primary().readFrame(left, right);
        for (uint32_t stem = 0; stem < kMaxStems; ++stem) {
            if (!unit.slots[stem].readable()) return false;
        }
        float sumLeft = 0.0f;
        float sumRight = 0.0f;
        for (uint32_t stem = 0; stem < kMaxStems; ++stem) {
            float stemLeft = 0.0f;
            float stemRight = 0.0f;
            if (!unit.slots[stem].readFrame(stemLeft, stemRight)) break;
            const float gain = stemGainsSmoothed_[stemGainBase + stem];
            sumLeft += stemLeft * gain;
            sumRight += stemRight * gain;
        }
        left = sumLeft;
        right = sumRight;
        return true;
    }

    // Solo se invoca desde el callback: los estados de filtro y las ganancias suavizadas no
    // necesitan sincronización adicional.
    float processDeckChannel(uint32_t deck, uint32_t channel, float sample) noexcept {
        const float low = lowSplit_[deck][channel].process(sample);
        const float rest = sample - low;
        const float mid = midSplit_[deck][channel].process(rest);
        const float high = rest - mid;
        const float* gains = &deckGainsSmoothed_[deck * kDeckGainSlots];
        return ((low * gains[1]) + (mid * gains[2]) + (high * gains[3])) * gains[0];
    }

    void startOutput() noexcept {
        if (!stream_ || outputStarted_.exchange(true, std::memory_order_acq_rel)) return;
        if (stream_->requestStart() != oboe::Result::OK) outputStarted_.store(false, std::memory_order_release);
    }

    // La posición del deck avanza cuando el callback consume del ring, es decir, adelantada a
    // lo audible por la latencia del sink (crítico con Bluetooth: 150-300 ms). Aquí se resta
    // esa latencia para que la barra de la UI refleje lo que suena por el altavoz.
    void writeDeck(uint8_t* destination, const DeckUnit& unit, uint32_t deckIndex, float latencyMs) const noexcept {
        const DeckDecoder& primary = unit.primary();
        const uint32_t count = unit.stemCount.load(std::memory_order_acquire);
        const bool playing = unit.playing.load(std::memory_order_acquire) && primary.isPlaying();
        int64_t sourceFrame = primary.sourceFrame();
        if (playing && latencyMs > 0.0f) {
            const int64_t latencyFrames = static_cast<int64_t>(
                    (static_cast<double>(primary.sourceSampleRate()) * latencyMs) / 1000.0);
            sourceFrame = std::max<int64_t>(0, sourceFrame - latencyFrames);
        }
        uint32_t state = kStateEmpty;
        if (count > 0U) {
            state = kStateReady;
            for (uint32_t slot = 0; slot < count; ++slot) {
                const uint32_t slotState = unit.slots[slot].state();
                if (slotState == kStateError) {
                    state = kStateError;
                    break;
                }
                if (slotState != kStateReady) state = kStateLoading;
            }
        }
        DeckSnapshotWire snapshot{
                primary.trackId(),
                sourceFrame,
                primary.sourceFrameCount(),
                primary.sourceSampleRate(),
                state,
                playing ? 1U : 0U,
                count == kMaxStems ? 1U : 0U,
                unit.presetOrdinal.load(std::memory_order_acquire),
                {},
                0U,
        };
        const uint32_t gainBase = deckIndex * kMaxStems;
        for (uint32_t stem = 0; stem < kMaxStems; ++stem) {
            snapshot.stemGains[stem] = stemGainTargets_[gainBase + stem].load(std::memory_order_acquire);
        }
        std::memcpy(destination, &snapshot, sizeof(snapshot));
    }

    // Se invoca desde el hilo de polling (~30 Hz), nunca desde el callback de audio. Si el
    // stream aún no arrancó o el cálculo falla, se conserva la última estimación válida.
    void refreshOutputLatency() const noexcept {
        if (!stream_ || !outputStarted_.load(std::memory_order_acquire)) return;
        const oboe::ResultWithValue<double> latency = stream_->calculateLatencyMillis();
        if (latency.error() != oboe::Result::OK) return;
        const double millis = latency.value();
        if (millis >= 0.0 && millis <= kMaxPlausibleLatencyMs) {
            outputLatencyMs_.store(static_cast<float>(millis), std::memory_order_release);
        }
    }

    static constexpr double kMaxPlausibleLatencyMs = 2000.0;

    mutable std::atomic<uint64_t> magic_{kMagic};
    mutable std::atomic<float> outputLatencyMs_{0.0f};
    int32_t outputSampleRate_ = 48000;
    std::shared_ptr<oboe::AudioStream> stream_;
    std::atomic<bool> outputStarted_{false};
    std::atomic<float> crossfader_{0.5f};
    std::atomic<float> crossfadeGainA_{0.70710677f};
    std::atomic<float> crossfadeGainB_{0.70710677f};
    std::array<std::atomic<float>, kDeckGainCount> deckGainTargets_{};
    std::array<float, kDeckGainCount> deckGainsSmoothed_{};
    std::array<std::atomic<float>, kStemGainCount> stemGainTargets_{};
    std::array<float, kStemGainCount> stemGainsSmoothed_{};
    float gainSmoothingCoeff_ = 0.05f;
    OnePoleLowPass lowSplit_[2][2];
    OnePoleLowPass midSplit_[2][2];
    DeckUnit deckA_;
    DeckUnit deckB_;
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
Java_com_diego_dj_audio_engine_NativeAudioBridge_nativePrepareStems(
        JNIEnv* env,
        jclass,
        jlong handle,
        jint deck,
        jintArray fds,
        jlongArray offsets,
        jlongArray lengths,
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
    if (fds == nullptr || offsets == nullptr || lengths == nullptr ||
            env->GetArrayLength(fds) != static_cast<jsize>(kMaxStems) ||
            env->GetArrayLength(offsets) != static_cast<jsize>(kMaxStems) ||
            env->GetArrayLength(lengths) != static_cast<jsize>(kMaxStems)) {
        return kInvalidArgument;
    }
    jint fdValues[kMaxStems] = {};
    jlong offsetValues[kMaxStems] = {};
    jlong lengthValues[kMaxStems] = {};
    env->GetIntArrayRegion(fds, 0, static_cast<jsize>(kMaxStems), fdValues);
    env->GetLongArrayRegion(offsets, 0, static_cast<jsize>(kMaxStems), offsetValues);
    env->GetLongArrayRegion(lengths, 0, static_cast<jsize>(kMaxStems), lengthValues);
    if (env->ExceptionCheck()) {
        env->ExceptionClear();
        return kInvalidArgument;
    }
    static_assert(sizeof(jint) == sizeof(int32_t) && sizeof(jlong) == sizeof(int64_t),
            "JNI primitive widths");
    NativeAudioEngine* engine = fromHandle(handle);
    if (engine == nullptr) return kInvalidHandle;
    return engine->prepareStems(
            static_cast<uint32_t>(deck),
            reinterpret_cast<const int32_t*>(fdValues),
            reinterpret_cast<const int64_t*>(offsetValues),
            reinterpret_cast<const int64_t*>(lengthValues),
            wire.trackId);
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
