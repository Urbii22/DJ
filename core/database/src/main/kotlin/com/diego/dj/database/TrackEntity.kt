package com.diego.dj.database

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.diego.dj.model.LibraryTrack
import com.diego.dj.model.TrackAvailability
import com.diego.dj.model.TrackId
import com.diego.dj.model.TrackSourceType

@Entity(
    tableName = "tracks",
    indices = [
        Index(value = ["uri"], unique = true),
        Index(value = ["source_hash"]),
        Index(value = ["quick_fingerprint"]),
    ],
)
internal data class TrackEntity(
    @PrimaryKey val id: Long,
    val uri: String,
    @ColumnInfo(name = "source_type") val sourceType: String,
    val title: String,
    val artist: String?,
    val album: String?,
    @ColumnInfo(name = "duration_ms") val durationMs: Long,
    @ColumnInfo(name = "source_hash") val sourceHash: String?,
    @ColumnInfo(name = "quick_fingerprint") val quickFingerprint: String?,
    @ColumnInfo(name = "mime_type") val mimeType: String,
    @ColumnInfo(name = "size_bytes") val sizeBytes: Long,
    @ColumnInfo(name = "last_modified_ms") val lastModifiedMs: Long?,
    val availability: String,
    @ColumnInfo(name = "sample_rate") val sampleRate: Int?,
    val channels: Int?,
    @ColumnInfo(name = "frame_count") val frameCount: Long?,
    @ColumnInfo(name = "imported_at_ms") val importedAtMs: Long,
    @ColumnInfo(name = "updated_at_ms") val updatedAtMs: Long,
)

internal fun TrackEntity.toModel(): LibraryTrack = LibraryTrack(
    id = TrackId(id),
    uri = uri,
    sourceType = TrackSourceType.entries.firstOrNull { it.name == sourceType } ?: TrackSourceType.SAF,
    title = title,
    artist = artist,
    album = album,
    durationMs = durationMs,
    sourceHash = sourceHash,
    quickFingerprint = quickFingerprint,
    mimeType = mimeType,
    sizeBytes = sizeBytes,
    lastModifiedMs = lastModifiedMs,
    availability = TrackAvailability.entries.firstOrNull { it.name == availability }
        ?: TrackAvailability.OUTDATED,
    sampleRate = sampleRate,
    channels = channels,
    frameCount = frameCount,
    importedAtMs = importedAtMs,
    updatedAtMs = updatedAtMs,
)

internal fun LibraryTrack.toEntity(): TrackEntity = TrackEntity(
    id = id.value,
    uri = uri,
    sourceType = sourceType.name,
    title = title,
    artist = artist,
    album = album,
    durationMs = durationMs,
    sourceHash = sourceHash,
    quickFingerprint = quickFingerprint,
    mimeType = mimeType,
    sizeBytes = sizeBytes,
    lastModifiedMs = lastModifiedMs,
    availability = availability.name,
    sampleRate = sampleRate,
    channels = channels,
    frameCount = frameCount,
    importedAtMs = importedAtMs,
    updatedAtMs = updatedAtMs,
)
