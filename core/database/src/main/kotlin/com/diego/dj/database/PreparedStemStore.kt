package com.diego.dj.database

import com.diego.dj.model.PreparedSetState
import com.diego.dj.model.PreparedStemSet
import kotlinx.coroutines.flow.Flow

/** Database boundary for prepared stem sets. Exposes domain models, never Room entities. */
interface PreparedStemStore {
    fun observeSetsForTrack(trackId: Long): Flow<Result<List<PreparedStemSet>>>

    suspend fun findSetById(id: Long): Result<PreparedStemSet?>

    /** `sourceHash + pipelineId` is the canonical prepared-set identity. */
    suspend fun findSetBySource(sourceHash: String, pipelineId: String): Result<PreparedStemSet?>

    /** Persists the set and its assets atomically; returns the stored set with its final id. */
    suspend fun upsertSet(set: PreparedStemSet): Result<PreparedStemSet>

    suspend fun updateSetState(id: Long, state: PreparedSetState, updatedAtMs: Long): Result<Boolean>

    suspend fun deleteSet(id: Long): Result<Boolean>
}
