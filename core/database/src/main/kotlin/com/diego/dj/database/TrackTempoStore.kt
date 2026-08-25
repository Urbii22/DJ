package com.diego.dj.database

import com.diego.dj.model.TempoAnalysisState
import com.diego.dj.model.TrackTempo
import kotlinx.coroutines.flow.Flow

/** Frontera de persistencia del análisis de tempo; expone modelos de dominio, nunca entities. */
interface TrackTempoStore {
    fun observeTempo(trackId: Long): Flow<Result<TrackTempo?>>

    fun observeAllTempos(): Flow<Result<List<TrackTempo>>>

    suspend fun findTempo(trackId: Long): Result<TrackTempo?>

    suspend fun upsertTempo(tempo: TrackTempo): Result<Unit>

    suspend fun updateTempoState(
        trackId: Long,
        state: TempoAnalysisState,
        updatedAtMs: Long,
    ): Result<Boolean>
}
