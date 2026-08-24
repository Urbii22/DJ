#include <oboe/Oboe.h>

extern "C" int dj_audio_probe_api_version() noexcept {
    return static_cast<int>(oboe::PerformanceMode::LowLatency);
}
