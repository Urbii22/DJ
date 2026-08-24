package com.diego.dj.domain

import com.diego.dj.model.LibraryTrack
import com.diego.dj.model.TrackAvailability
import kotlinx.coroutines.flow.Flow

/** Product-facing library port. Implementations stay outside the domain module. */
interface TrackRepository {
    fun observeAll(): Flow<Result<List<LibraryTrack>>>

    fun observeSearch(query: String): Flow<Result<List<LibraryTrack>>>

    suspend fun findById(id: Long): Result<LibraryTrack?>

    suspend fun findByUri(uri: String): Result<LibraryTrack?>

    suspend fun findBySourceHash(sourceHash: String): Result<LibraryTrack?>

    suspend fun upsert(track: LibraryTrack): Result<Unit>

    suspend fun updateAvailability(
        id: Long,
        availability: TrackAvailability,
        updatedAtMs: Long,
    ): Result<Boolean>
}
