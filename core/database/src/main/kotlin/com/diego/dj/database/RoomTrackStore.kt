package com.diego.dj.database

import android.content.Context
import androidx.room.Room
import com.diego.dj.common.DjError
import com.diego.dj.common.DjErrorException
import com.diego.dj.model.LibraryTrack
import com.diego.dj.model.TrackAvailability
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.CancellationException

class RoomTrackStore private constructor(
    private val database: DjDatabase,
) : TrackStore {
    override fun observeAll(): Flow<Result<List<LibraryTrack>>> = database.trackDao()
        .observeAll()
        .map { entities -> Result.success(entities.map(TrackEntity::toModel)) }
        .catch { cause -> emit(Result.failure(cause.toDatabaseException())) }

    override fun observeSearch(query: String): Flow<Result<List<LibraryTrack>>> = database.trackDao()
        .observeSearch(query.trim())
        .map { entities -> Result.success(entities.map(TrackEntity::toModel)) }
        .catch { cause -> emit(Result.failure(cause.toDatabaseException())) }

    override suspend fun findById(id: Long): Result<LibraryTrack?> = databaseCall {
        database.trackDao().findById(id)?.toModel()
    }

    override suspend fun findByUri(uri: String): Result<LibraryTrack?> = databaseCall {
        database.trackDao().findByUri(uri)?.toModel()
    }

    override suspend fun findBySourceHash(sourceHash: String): Result<LibraryTrack?> = databaseCall {
        database.trackDao().findBySourceHash(sourceHash)?.toModel()
    }

    override suspend fun upsert(track: LibraryTrack): Result<Unit> = databaseCall {
        database.trackDao().upsert(track.toEntity())
    }

    override suspend fun updateAvailability(
        id: Long,
        availability: TrackAvailability,
        updatedAtMs: Long,
    ): Result<Boolean> = databaseCall {
        database.trackDao().updateAvailability(id, availability.name, updatedAtMs) > 0
    }

    override fun close() {
        database.close()
    }

    private suspend fun <T> databaseCall(block: suspend () -> T): Result<T> = try {
        Result.success(block())
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (cause: Throwable) {
        Result.failure(cause.toDatabaseException())
    }

    companion object {
        fun create(context: Context, databaseName: String = "dj.db"): RoomTrackStore = RoomTrackStore(
            Room.databaseBuilder(context.applicationContext, DjDatabase::class.java, databaseName)
                .build(),
        )
    }
}

private fun Throwable.toDatabaseException(): DjErrorException = DjErrorException(DjError.DatabaseFailure)
