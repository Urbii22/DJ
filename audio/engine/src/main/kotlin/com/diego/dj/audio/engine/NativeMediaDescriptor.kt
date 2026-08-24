package com.diego.dj.audio.engine

import android.os.ParcelFileDescriptor

/** Ownership stays with the caller until nativePrepareOriginal returns. */
data class NativeMediaDescriptor(
    val fileDescriptor: ParcelFileDescriptor,
    val offset: Long,
    val length: Long,
    val seekable: Boolean,
)
