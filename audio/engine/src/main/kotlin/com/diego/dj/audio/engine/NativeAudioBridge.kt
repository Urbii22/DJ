package com.diego.dj.audio.engine

import java.nio.ByteBuffer

/** Control-only JNI surface. PCM never crosses this boundary. */
internal object NativeAudioBridge {
    init {
        System.loadLibrary("dj_audio_engine")
    }

    @JvmStatic external fun nativeCreate(): Long
    @JvmStatic external fun nativeDestroy(handle: Long)
    @JvmStatic external fun nativePrepareOriginal(
        handle: Long,
        deck: Int,
        fd: Int,
        offset: Long,
        length: Long,
        source: ByteBuffer,
    ): Int
    @JvmStatic external fun nativePrepareStems(
        handle: Long,
        deck: Int,
        fds: IntArray,
        offsets: LongArray,
        lengths: LongArray,
        source: ByteBuffer,
    ): Int
    @JvmStatic external fun nativeCommitLoad(handle: Long, deck: Int): Int
    @JvmStatic external fun nativeEnqueueCommand(handle: Long, command: ByteBuffer): Int
    @JvmStatic external fun nativeSetParameter(handle: Long, parameterId: Int, value: Float, sequence: Long): Int
    @JvmStatic external fun nativeReadSnapshot(handle: Long, destination: ByteBuffer): Int
    @JvmStatic external fun nativeReadWaveform(handle: Long, deck: Int, destination: ByteBuffer): Int
}
