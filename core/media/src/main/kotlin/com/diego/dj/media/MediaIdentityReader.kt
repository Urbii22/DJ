package com.diego.dj.media

import android.content.ContentResolver
import android.net.Uri
import android.provider.MediaStore
import android.provider.OpenableColumns
import com.diego.dj.common.AppDispatchers
import com.diego.dj.common.DjError
import com.diego.dj.common.DjErrorException
import java.io.IOException
import kotlinx.coroutines.withContext

data class MediaIdentity(
    val displayName: String?,
    val mimeType: String,
    val sizeBytes: Long,
    val lastModifiedMs: Long?,
    val sourceHash: String,
    val quickFingerprint: String,
)

interface MediaIdentitySource {
    suspend fun read(mediaToken: String): Result<MediaIdentity>
}

/** Reads identity data off the main thread without converting a content URI to a path. */
class MediaIdentityReader(
    private val contentResolver: ContentResolver,
    private val dispatchers: AppDispatchers = AppDispatchers(),
) : MediaIdentitySource {
    override suspend fun read(mediaToken: String): Result<MediaIdentity> = withContext(dispatchers.io) {
        val uri = runCatching { Uri.parse(mediaToken) }
            .getOrElse { return@withContext Result.failure(DjErrorException(DjError.InvalidSource)) }
        val metadata = try {
            readMetadata(uri)
        } catch (_: SecurityException) {
            return@withContext Result.failure(DjErrorException(DjError.PermissionLost))
        }
        val mimeType = try {
            contentResolver.getType(uri) ?: metadata.mimeType ?: "audio/*"
        } catch (_: SecurityException) {
            return@withContext Result.failure(DjErrorException(DjError.PermissionLost))
        }
        if (!mimeType.startsWith("audio/", ignoreCase = true) && mimeType != "audio/*") {
            return@withContext Result.failure(DjErrorException(DjError.UnsupportedFormat))
        }
        if (metadata.sizeBytes != null && metadata.sizeBytes > MediaContentHasher.MAX_SOURCE_BYTES) {
            return@withContext Result.failure(DjErrorException(DjError.OutOfStorage))
        }

        val input = try {
            contentResolver.openInputStream(uri)
        } catch (_: SecurityException) {
            return@withContext Result.failure(DjErrorException(DjError.PermissionLost))
        } catch (_: IOException) {
            return@withContext Result.failure(DjErrorException(DjError.InvalidSource))
        } ?: return@withContext Result.failure(DjErrorException(DjError.InvalidSource))

        input.use { source ->
            val content = MediaContentHasher.read(source)
                .getOrElse { return@withContext Result.failure(it) }
            Result.success(
                MediaIdentity(
                    displayName = metadata.displayName,
                    mimeType = mimeType,
                    sizeBytes = metadata.sizeBytes ?: content.sizeBytes,
                    lastModifiedMs = metadata.lastModifiedMs,
                    sourceHash = content.sourceHash,
                    quickFingerprint = content.quickFingerprint,
                ),
            )
        }
    }

    private fun readMetadata(uri: Uri): MediaMetadata {
        var result = MediaMetadata()
        contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            if (!cursor.moveToFirst()) return@use
            val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
            val modifiedIndex = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_MODIFIED)
            val mimeIndex = cursor.getColumnIndex(MediaStore.MediaColumns.MIME_TYPE)
            result = MediaMetadata(
                displayName = nameIndex.takeIf { it >= 0 && !cursor.isNull(it) }?.let(cursor::getString),
                    sizeBytes = sizeIndex.takeIf { it >= 0 && !cursor.isNull(it) }
                        ?.let(cursor::getLong)
                        ?.takeIf { it >= 0L },
                lastModifiedMs = modifiedIndex.takeIf { it >= 0 && !cursor.isNull(it) }
                    ?.let(cursor::getLong)
                    ?.takeIf { it > 0L }
                    ?.times(1000L),
                mimeType = mimeIndex.takeIf { it >= 0 && !cursor.isNull(it) }?.let(cursor::getString),
            )
        }
        return result
    }

    private data class MediaMetadata(
        val displayName: String? = null,
        val sizeBytes: Long? = null,
        val lastModifiedMs: Long? = null,
        val mimeType: String? = null,
    )

}
