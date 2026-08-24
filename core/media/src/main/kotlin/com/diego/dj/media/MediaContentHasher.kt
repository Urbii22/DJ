package com.diego.dj.media

import com.diego.dj.common.DjError
import com.diego.dj.common.DjErrorException
import java.io.IOException
import java.io.InputStream
import java.nio.ByteBuffer
import java.security.MessageDigest

internal data class MediaContentIdentity(
    val sizeBytes: Long,
    val sourceHash: String,
    val quickFingerprint: String,
)

/** Pure stream hashing keeps identity calculations deterministic and unit-testable. */
internal object MediaContentHasher {
    fun read(input: InputStream): Result<MediaContentIdentity> {
        val digest = MessageDigest.getInstance("SHA-256")
        val first = ByteArray(QUICK_CHUNK_BYTES)
        val tail = ByteArray(QUICK_CHUNK_BYTES)
        val buffer = ByteArray(COPY_BUFFER_BYTES)
        var firstSize = 0
        var tailSize = 0
        var tailWrite = 0
        var total = 0L
        while (true) {
            val read = try {
                input.read(buffer)
            } catch (_: IOException) {
                return Result.failure(DjErrorException(DjError.InvalidSource))
            }
            if (read < 0) break
            if (read == 0) continue
            total += read
            if (total > MAX_SOURCE_BYTES) {
                return Result.failure(DjErrorException(DjError.OutOfStorage))
            }
            digest.update(buffer, 0, read)
            val firstBytes = (QUICK_CHUNK_BYTES - firstSize).coerceAtMost(read)
            if (firstBytes > 0) {
                buffer.copyInto(first, firstSize, 0, firstBytes)
                firstSize += firstBytes
            }
            tailWrite = appendTail(buffer, read, tail, tailWrite)
            tailSize = (tailSize + read).coerceAtMost(QUICK_CHUNK_BYTES)
        }
        if (total == 0L) {
            return Result.failure(DjErrorException(DjError.InvalidSource))
        }
        val quickDigest = MessageDigest.getInstance("SHA-256")
        quickDigest.update(first, 0, firstSize)
        if (tailSize < QUICK_CHUNK_BYTES) {
            quickDigest.update(tail, 0, tailSize)
        } else {
            quickDigest.update(tail, tailWrite, QUICK_CHUNK_BYTES - tailWrite)
            if (tailWrite > 0) quickDigest.update(tail, 0, tailWrite)
        }
        quickDigest.update(ByteBuffer.allocate(Long.SIZE_BYTES).putLong(total).array())
        return Result.success(
            MediaContentIdentity(
                sizeBytes = total,
                sourceHash = digest.digest().toHexString(),
                quickFingerprint = quickDigest.digest().toHexString(),
            ),
        )
    }

    private fun appendTail(
        source: ByteArray,
        length: Int,
        tail: ByteArray,
        tailWrite: Int,
    ): Int {
        if (length >= QUICK_CHUNK_BYTES) {
            source.copyInto(tail, 0, length - QUICK_CHUNK_BYTES, length)
            return 0
        }
        val firstPart = (QUICK_CHUNK_BYTES - tailWrite).coerceAtMost(length)
        source.copyInto(tail, tailWrite, 0, firstPart)
        if (firstPart < length) source.copyInto(tail, 0, firstPart, length)
        return (tailWrite + length) % QUICK_CHUNK_BYTES
    }

    const val MAX_SOURCE_BYTES = 512L * 1024L * 1024L

    private const val COPY_BUFFER_BYTES = 64 * 1024
    private const val QUICK_CHUNK_BYTES = 64 * 1024
}

private fun ByteArray.toHexString(): String = joinToString(separator = "") { byte -> "%02x".format(byte) }
