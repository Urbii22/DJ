package com.diego.dj.common

sealed interface DjError {
    data object UnsupportedFormat : DjError
    data object NonSeekableSource : DjError
    data object InvalidSource : DjError
    data object PermissionLost : DjError
    data object DecoderFailure : DjError
    data object EngineUnavailable : DjError
    data object QueueFull : DjError
    data object RouteRejected : DjError
    data object OutOfStorage : DjError
    data object DatabaseFailure : DjError
    data object ThermalPause : DjError
    data object InvalidHandle : DjError
    data class Unexpected(val cause: Throwable) : DjError
}

/** Keeps a typed domain error when an Android/native boundary still requires Result<T>. */
class DjErrorException(val error: DjError) : IllegalStateException()
