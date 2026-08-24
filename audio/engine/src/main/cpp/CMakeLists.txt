cmake_minimum_required(VERSION 3.22.1)
project(dj_audio_probe LANGUAGES CXX)

find_package(oboe REQUIRED CONFIG)

add_library(dj_audio_probe SHARED native_engine_probe.cpp)
target_compile_features(dj_audio_probe PRIVATE cxx_std_17)
target_compile_options(dj_audio_probe PRIVATE -Wall -Wextra -Werror)
target_link_libraries(dj_audio_probe PRIVATE oboe::oboe)

add_library(dj_audio_engine SHARED native_audio_engine.cpp)
target_compile_features(dj_audio_engine PRIVATE cxx_std_17)
target_compile_options(dj_audio_engine PRIVATE -Wall -Wextra -Werror)
target_link_libraries(dj_audio_engine PRIVATE oboe::oboe mediandk)

add_executable(dj_audio_probe_cli p01_audio_probe.cpp)
target_compile_features(dj_audio_probe_cli PRIVATE cxx_std_17)
target_compile_options(dj_audio_probe_cli PRIVATE -Wall -Wextra -Werror)
target_link_libraries(dj_audio_probe_cli PRIVATE oboe::oboe log)
