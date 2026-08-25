package com.diego.dj.database

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import com.diego.dj.model.PreparedSetId
import com.diego.dj.model.PreparedSetState
import com.diego.dj.model.PreparedStemAsset
import com.diego.dj.model.PreparedStemSet
import com.diego.dj.model.Stem
import com.diego.dj.model.TrackId

@Entity(
    tableName = "prepared_sets",
    indices = [
        Index(value = ["source_hash", "pipeline_id"], unique = true),
        Index(value = ["track_id"]),
    ],
)
internal data class PreparedSetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long,
    @ColumnInfo(name = "track_id") val trackId: Long,
    @ColumnInfo(name = "source_hash") val sourceHash: String,
    @ColumnInfo(name = "pipeline_id") val pipelineId: String,
    val state: String,
    @ColumnInfo(name = "sample_rate") val sampleRate: Int,
    val channels: Int,
    @ColumnInfo(name = "frame_count") val frameCount: Long,
    val directory: String,
    @ColumnInfo(name = "created_at_ms") val createdAtMs: Long,
    @ColumnInfo(name = "updated_at_ms") val updatedAtMs: Long,
)

@Entity(
    tableName = "prepared_assets",
    indices = [
        Index(value = ["set_id", "stem"], unique = true),
    ],
    foreignKeys = [
        ForeignKey(
            entity = PreparedSetEntity::class,
            parentColumns = ["id"],
            childColumns = ["set_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
internal data class PreparedAssetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long,
    @ColumnInfo(name = "set_id") val setId: Long,
    val stem: String,
    @ColumnInfo(name = "relative_path") val relativePath: String,
    @ColumnInfo(name = "size_bytes") val sizeBytes: Long,
    val checksum: String,
)

internal data class PreparedSetWithAssets(
    @Embedded val set: PreparedSetEntity,
    @Relation(parentColumn = "id", entityColumn = "set_id")
    val assets: List<PreparedAssetEntity>,
)

internal fun PreparedSetWithAssets.toModel(): PreparedStemSet = PreparedStemSet(
    id = PreparedSetId(set.id),
    trackId = TrackId(set.trackId),
    sourceHash = set.sourceHash,
    pipelineId = set.pipelineId,
    state = PreparedSetState.entries.firstOrNull { it.name == set.state }
        ?: PreparedSetState.INVALID,
    sampleRate = set.sampleRate,
    channels = set.channels,
    frameCount = set.frameCount,
    directory = set.directory,
    assets = assets.mapNotNull { asset ->
        val stem = Stem.entries.firstOrNull { it.name == asset.stem } ?: return@mapNotNull null
        stem to PreparedStemAsset(
            relativePath = asset.relativePath,
            sizeBytes = asset.sizeBytes,
            checksum = asset.checksum,
        )
    }.toMap(),
    createdAtMs = set.createdAtMs,
    updatedAtMs = set.updatedAtMs,
)

internal fun PreparedStemSet.toEntity(): PreparedSetEntity = PreparedSetEntity(
    id = id.value,
    trackId = trackId.value,
    sourceHash = sourceHash,
    pipelineId = pipelineId,
    state = state.name,
    sampleRate = sampleRate,
    channels = channels,
    frameCount = frameCount,
    directory = directory,
    createdAtMs = createdAtMs,
    updatedAtMs = updatedAtMs,
)

internal fun PreparedStemSet.toAssetEntities(setId: Long): List<PreparedAssetEntity> =
    assets.map { (stem, asset) ->
        PreparedAssetEntity(
            id = 0L,
            setId = setId,
            stem = stem.name,
            relativePath = asset.relativePath,
            sizeBytes = asset.sizeBytes,
            checksum = asset.checksum,
        )
    }
