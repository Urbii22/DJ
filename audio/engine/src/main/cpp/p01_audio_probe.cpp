#include <oboe/Oboe.h>

#include <array>
#include <atomic>
#include <chrono>
#include <cmath>
#include <cstdint>
#include <cstdio>
#include <cstdlib>
#include <memory>
#include <time.h>
#include <thread>

namespace {

constexpr uint32_t kTableSize = 1024;
constexpr uint32_t kHistogramBuckets = 512;
constexpr uint64_t kHistogramBucketWidthNs = 1000;
constexpr double kPi = 3.14159265358979323846;

static_assert(std::atomic<uint64_t>::is_always_lock_free);

uint64_t monotonicNs() noexcept {
    timespec time{};
    clock_gettime(CLOCK_MONOTONIC, &time);
    return (static_cast<uint64_t>(time.tv_sec) * 1000000000ULL) +
           static_cast<uint64_t>(time.tv_nsec);
}

class ProbeCallback final : public oboe::AudioStreamDataCallback {
public:
    ProbeCallback() noexcept {
        for (uint32_t index = 0; index < kTableSize; ++index) {
            const double phase = (2.0 * kPi * static_cast<double>(index)) /
                                 static_cast<double>(kTableSize);
            mWaveTable[index] = static_cast<float>(std::sin(phase) * 0.05);
        }
        for (auto &bucket : mCallbackHistogram) {
            bucket.store(0, std::memory_order_relaxed);
        }
    }

    oboe::DataCallbackResult onAudioReady(
            oboe::AudioStream *audioStream,
            void *audioData,
            int32_t numFrames) noexcept override {
        const uint64_t startNs = monotonicNs();
        if (audioData == nullptr || numFrames <= 0 || audioStream == nullptr) {
            mInvalidBufferCount.fetch_add(1, std::memory_order_relaxed);
            return oboe::DataCallbackResult::Continue;
        }

        const int32_t channelCount = audioStream->getChannelCount();
        if (channelCount <= 0 || channelCount > 2) {
            mInvalidBufferCount.fetch_add(1, std::memory_order_relaxed);
            return oboe::DataCallbackResult::Continue;
        }

        auto *output = static_cast<float *>(audioData);
        uint32_t tableIndex = mTableIndex;
        for (int32_t frame = 0; frame < numFrames; ++frame) {
            const float sample = mWaveTable[tableIndex];
            for (int32_t channel = 0; channel < channelCount; ++channel) {
                output[(frame * channelCount) + channel] = sample;
            }
            tableIndex = (tableIndex + 1U) & (kTableSize - 1U);
        }
        mTableIndex = tableIndex;

        const uint64_t durationNs = monotonicNs() - startNs;
        const uint64_t bucket = durationNs / kHistogramBucketWidthNs;
        const uint32_t boundedBucket = static_cast<uint32_t>(
                bucket < kHistogramBuckets ? bucket : kHistogramBuckets - 1U);
        mCallbackHistogram[boundedBucket].fetch_add(1, std::memory_order_relaxed);
        mCallbackCount.fetch_add(1, std::memory_order_relaxed);
        mFrameCount.fetch_add(static_cast<uint64_t>(numFrames), std::memory_order_relaxed);

        uint64_t peak = mPeakDurationNs.load(std::memory_order_relaxed);
        while (durationNs > peak &&
               !mPeakDurationNs.compare_exchange_weak(
                       peak, durationNs, std::memory_order_relaxed)) {
        }

        return oboe::DataCallbackResult::Continue;
    }

    uint64_t callbackCount() const noexcept {
        return mCallbackCount.load(std::memory_order_relaxed);
    }

    uint64_t frameCount() const noexcept {
        return mFrameCount.load(std::memory_order_relaxed);
    }

    uint64_t invalidBufferCount() const noexcept {
        return mInvalidBufferCount.load(std::memory_order_relaxed);
    }

    uint64_t peakDurationNs() const noexcept {
        return mPeakDurationNs.load(std::memory_order_relaxed);
    }

    uint64_t p99UpperBoundNs() const noexcept {
        const uint64_t total = callbackCount();
        if (total == 0) return 0;

        const uint64_t rank = (total * 99U + 99U) / 100U;
        uint64_t cumulative = 0;
        for (uint32_t bucket = 0; bucket < kHistogramBuckets; ++bucket) {
            cumulative += mCallbackHistogram[bucket].load(std::memory_order_relaxed);
            if (cumulative >= rank) {
                return static_cast<uint64_t>(bucket) * kHistogramBucketWidthNs;
            }
        }
        return static_cast<uint64_t>(kHistogramBuckets - 1U) * kHistogramBucketWidthNs;
    }

private:
    std::array<float, kTableSize> mWaveTable{};
    std::array<std::atomic<uint64_t>, kHistogramBuckets> mCallbackHistogram{};
    std::atomic<uint64_t> mCallbackCount{0};
    std::atomic<uint64_t> mFrameCount{0};
    std::atomic<uint64_t> mInvalidBufferCount{0};
    std::atomic<uint64_t> mPeakDurationNs{0};
    uint32_t mTableIndex{0};
};

int requestedSeconds(int argc, char **argv) noexcept {
    if (argc < 2) return 30;
    const long parsed = std::strtol(argv[1], nullptr, 10);
    if (parsed < 1 || parsed > 3600) return 30;
    return static_cast<int>(parsed);
}

const char *sharingModeName(oboe::SharingMode mode) noexcept {
    return mode == oboe::SharingMode::Exclusive ? "Exclusive" : "Shared";
}

const char *performanceModeName(oboe::PerformanceMode mode) noexcept {
    switch (mode) {
        case oboe::PerformanceMode::None:
            return "None";
        case oboe::PerformanceMode::PowerSaving:
            return "PowerSaving";
        case oboe::PerformanceMode::LowLatency:
            return "LowLatency";
    }
    return "Unknown";
}

int runProbe(int seconds) noexcept {
    auto callback = std::make_shared<ProbeCallback>();
    std::shared_ptr<oboe::AudioStream> stream;
    oboe::AudioStreamBuilder builder;
    builder.setDirection(oboe::Direction::Output)
            ->setChannelCount(2)
            ->setFormat(oboe::AudioFormat::Float)
            ->setSharingMode(oboe::SharingMode::Exclusive)
            ->setPerformanceMode(oboe::PerformanceMode::LowLatency)
            ->setUsage(oboe::Usage::Media)
            ->setContentType(oboe::ContentType::Music)
            ->setDataCallback(callback);

    const oboe::Result openResult = builder.openStream(stream);
    if (openResult != oboe::Result::OK || !stream) {
        std::printf("open_result=%s\n", oboe::convertToText(openResult));
        return 2;
    }

    std::printf("requested_sharing=Exclusive\n");
    std::printf("effective_sharing=%s\n", sharingModeName(stream->getSharingMode()));
    std::printf("effective_performance=%s\n", performanceModeName(stream->getPerformanceMode()));
    std::printf("device_id=%d\n", stream->getDeviceId());
    std::printf("sample_rate=%d\n", stream->getSampleRate());
    std::printf("channel_count=%d\n", stream->getChannelCount());
    std::printf("format=%d\n", static_cast<int>(stream->getFormat()));
    std::printf("frames_per_burst=%d\n", stream->getFramesPerBurst());

    const oboe::Result startResult = stream->requestStart();
    if (startResult != oboe::Result::OK) {
        std::printf("start_result=%s\n", oboe::convertToText(startResult));
        stream->close();
        return 3;
    }

    std::this_thread::sleep_for(std::chrono::seconds(seconds));

    const oboe::Result stopResult = stream->requestStop();
    const oboe::ResultWithValue<int32_t> xrunResult = stream->getXRunCount();
    stream->close();

    std::printf("stop_result=%s\n", oboe::convertToText(stopResult));
    if (xrunResult) {
        std::printf("xrun_count=%d\n", xrunResult.value());
    } else {
        std::printf("xrun_result=%s\n", oboe::convertToText(xrunResult.error()));
    }
    std::printf("callback_count=%llu\n",
                static_cast<unsigned long long>(callback->callbackCount()));
    std::printf("frame_count=%llu\n",
                static_cast<unsigned long long>(callback->frameCount()));
    std::printf("invalid_buffer_count=%llu\n",
                static_cast<unsigned long long>(callback->invalidBufferCount()));
    std::printf("callback_p99_upper_us=%llu\n",
                static_cast<unsigned long long>(callback->p99UpperBoundNs() / 1000U));
    std::printf("callback_peak_us=%llu\n",
                static_cast<unsigned long long>(callback->peakDurationNs() / 1000U));
    return stopResult == oboe::Result::OK ? 0 : 4;
}

} // namespace

int main(int argc, char **argv) {
    return runProbe(requestedSeconds(argc, argv));
}
