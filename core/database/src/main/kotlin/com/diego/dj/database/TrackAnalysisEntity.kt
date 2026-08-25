package com.diego.dj.database

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.diego.dj.model.Beatgrid
import com.diego.dj.model.BeatgridOrigin
import com.diego.dj.model.TempoAnalysisState
import com.diego.dj.model.TrackId
import com.diego.dj.model.TrackTempo

/**
 * Análisis de tempo persistido, uno por pista. El beatgrid se guarda en frames de la fuente y
 * `source_hash + analysis_version` decide si sigue vigente, como manda la arquitectura.
 */
@Entity(
    tableName = "track_analysis",
    indices = [Index(value = ["source_hash"])],
)
internal data class TrackAnalysisEntity(
    @PrimaryKey @ColumnInfo(name = "track_id") val trackId: Long,
    val state: String,
    val bpm: Double?,
    @ColumnInfo(name = "first_beat_frame") val firstBeatFrame: Long?,
    @ColumnInfo(name = "grid_sample_rate") val gridSampleRate: Int?,
    val confidence: Float?,
    @ColumnInfo(name = "beats_per_bar") val beatsPerBar: Int?,
    @ColumnInfo(name = "grid_origin") val gridOrigin: String?,
    @ColumnInfo(name = "source_hash") val sourceHash: String?,
    @ColumnInfo(name = "analysis_version") val analysisVersion: Int,
    @ColumnInfo(name = "grid_version") val gridVersion: Int,
    @ColumnInfo(name = "analyzed_at_ms") val analyzedAtMs: Long,
    @ColumnInfo(name = "updated_at_ms") val updatedAtMs: Long,
)

internal fun TrackAnalysisEntity.toModel(): TrackTempo {
    val grid = if (bpm != null && firstBeatFrame != null && gridSampleRate != null && confidence != null) {
        Beatgrid.create(
            bpm = bpm,
            firstBeatFrame = firstBeatFrame,
            sampleRate = gridSampleRate,
            confidence = confidence,
            beatsPerBar = beatsPerBar ?: Beatgrid.DEFAULT_BEATS_PER_BAR,
            origin = BeatgridOrigin.entries.firstOrNull { it.name == gridOrigin }
                ?: BeatgridOrigin.ANALYSIS,
        )
    } else {
        null
    }
    val storedState = TempoAnalysisState.entries.firstOrNull { it.name == state }
        ?: TempoAnalysisState.FAILED
    return TrackTempo(
        trackId = TrackId(trackId),
        // Un READY cuyo grid no supera la validación del modelo degrada a FAILED en lugar de
        // presentar un beatgrid inválido como usable.
        state = if (storedState == TempoAnalysisState.READY && grid == null) {
            TempoAnalysisState.FAILED
        } else {
            storedState
        },
        beatgrid = grid,
        sourceHash = sourceHash,
        analysisVersion = analysisVersion,
        gridVersion = gridVersion,
        analyzedAtMs = analyzedAtMs,
        updatedAtMs = updatedAtMs,
    )
}

internal fun TrackTempo.toEntity(): TrackAnalysisEntity = TrackAnalysisEntity(
    trackId = trackId.value,
    state = state.name,
    bpm = beatgrid?.bpm,
    firstBeatFrame = beatgrid?.firstBeatFrame?.value,
    gridSampleRate = beatgrid?.sampleRate,
    confidence = beatgrid?.confidence,
    beatsPerBar = beatgrid?.beatsPerBar,
    gridOrigin = beatgrid?.origin?.name,
    sourceHash = sourceHash,
    analysisVersion = analysisVersion,
    gridVersion = gridVersion,
    analyzedAtMs = analyzedAtMs,
    updatedAtMs = updatedAtMs,
)
