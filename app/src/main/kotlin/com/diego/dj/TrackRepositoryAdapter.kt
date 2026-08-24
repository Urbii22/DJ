package com.diego.dj

import com.diego.dj.database.TrackStore
import com.diego.dj.domain.TrackRepository
import com.diego.dj.model.LibraryTrack
import com.diego.dj.model.TrackAvailability
import kotlinx.coroutines.flow.Flow

/** Composition-root adapter that keeps Room behind the domain port. */
internal class TrackRepositoryAdapter(
    private val store: TrackStore,
) : TrackRepository {
    override fun observeAll(): Flow<Result<List<LibraryTrack>>> = store.observeAll()

    override fun observeSearch(query: String): Flow<Result<List<LibraryTrack>>> = store.observeSearch(query)

    override suspend fun findById(id: Long): Result<LibraryTrack?> = store.findById(id)

    override suspend fun findByUri(uri: String): Result<LibraryTrack?> = store.findByUri(uri)

    override suspend fun findBySourceHash(sourceHash: String): Result<LibraryTrack?> =
        store.findBySourceHash(sourceHash)

    override suspend fun upsert(track: LibraryTrack): Result<Unit> = store.upsert(track)

    override suspend fun updateAvailability(
        id: Long,
        availability: TrackAvailability,
        updatedAtMs: Long,
    ): Result<Boolean> = store.updateAvailability(id, availability, updatedAtMs)
}
