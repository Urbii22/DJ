package com.diego.dj.media

import android.content.ContentResolver
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.system.Os
import android.system.OsConstants
import com.diego.dj.common.AppDispatchers
import com.diego.dj.common.DjError
import com.diego.dj.common.DjErrorException
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import kotlinx.coroutines.withContext

data class ResolvedMediaSource(
    val fileDescriptor: ParcelFileDescriptor,
    val offset: Long,
    val length: Long,
    val seekable: Boolean,
)

/**
 * Resolves a content URI without ever turning it into a filesystem path. Pipe-like providers
 * are staged into private regenerable storage so the native decoder always receives a seekable FD.
 */
class ContentResolverMediaSourceResolver(
    private val contentResolver: ContentResolver,
    private val stagingDirectory: File,
    private val dispatchers: AppDispatchers = AppDispatchers(),
) {
    suspend fun resolve(mediaToken: String): Result<ResolvedMediaSource> = withContext(dispatchers.io) {
        val uri = runCatching { Uri.parse(mediaToken) }
            .getOrElse { return@withContext Result.failure(DjErrorException(DjError.InvalidSource)) }
        val asset = try {
            contentResolver.openAssetFileDescriptor(uri, "r")
        } catch (_: SecurityException) {
            return@withContext Result.failure(DjErrorException(DjError.PermissionLost))
        } catch (_: IOException) {
            return@withContext Result.failure(DjErrorException(DjError.InvalidSource))
        } ?: return@withContext Result.failure(DjErrorException(DjError.InvalidSource))

        asset.use { descriptor ->
            val offset = descriptor.startOffset.coerceAtLeast(0L)
            val length = descriptor.length
            val duplicate = runCatching { ParcelFileDescriptor.dup(descriptor.fileDescriptor) }
                .getOrElse { return@withContext Result.failure(DjErrorException(DjError.InvalidSource)) }
            val seekable = isSeekable(duplicate, offset)
            if (seekable && length > 0L) {
                return@withContext Result.success(
                    ResolvedMediaSource(duplicate, offset, length, seekable = true),
                )
            }
            duplicate.close()
            val staged = stage(uri)
            return@withContext staged.map { file ->
                ResolvedMediaSource(
                    fileDescriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY),
                    offset = 0L,
                    length = file.length(),
                    seekable = true,
                )
            }
        }
    }

    private fun isSeekable(descriptor: ParcelFileDescriptor, offset: Long): Boolean = runCatching {
        val current = Os.lseek(descriptor.fileDescriptor, 0L, OsConstants.SEEK_CUR)
        Os.lseek(descriptor.fileDescriptor, offset, OsConstants.SEEK_SET)
        Os.lseek(descriptor.fileDescriptor, current, OsConstants.SEEK_SET)
        true
    }.getOrDefault(false)

    private fun stage(uri: Uri): Result<File> {
        return try {
            stagingDirectory.mkdirs()
            val staged = File.createTempFile("media-", ".bin.tmp", stagingDirectory)
            val input = contentResolver.openInputStream(uri)
                ?: return Result.failure(DjErrorException(DjError.InvalidSource))
            input.use { source ->
                FileOutputStream(staged).use { output ->
                    copyBounded(source, output)
                    output.fd.sync()
                }
            }
            val committed = File(staged.parentFile, staged.name.removeSuffix(".tmp"))
            if (!staged.renameTo(committed)) {
                staged.delete()
                return Result.failure(DjErrorException(DjError.OutOfStorage))
            }
            Result.success(committed)
        } catch (_: SecurityException) {
            Result.failure(DjErrorException(DjError.PermissionLost))
        } catch (_: IOException) {
            Result.failure(DjErrorException(DjError.OutOfStorage))
        }
    }

    private fun copyBounded(input: InputStream, output: FileOutputStream) {
        val buffer = ByteArray(COPY_BUFFER_BYTES)
        var copied = 0L
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            copied += read
            if (copied > MAX_STAGED_BYTES) throw IOException("source exceeds staging budget")
            output.write(buffer, 0, read)
        }
    }

    private companion object {
        const val COPY_BUFFER_BYTES = 64 * 1024
        const val MAX_STAGED_BYTES = 512L * 1024L * 1024L
    }
}
