package com.diego.dj.database

import android.content.Context
import androidx.room.Room
import com.diego.dj.common.DjError
import com.diego.dj.common.DjErrorException
import com.diego.dj.model.LibraryTrack
import com.diego.dj.model.PreparedSetState
import com.diego.dj.model.PreparedStemSet
import com.diego.dj.model.TempoAnalysisState
import com.diego.dj.model.TrackAvailability
import com.diego.dj.model.TrackTempo
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.CancellationException

class RoomTrackStore private constructor(
    private val database: DjDatabase,
) : TrackStore, PreparedStemStore, TrackTempoStore {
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

    override fun observeSetsForTrack(trackId: Long): Flow<Result<List<PreparedStemSet>>> = database
        .preparedSetDao()
        .observeForTrack(trackId)
        .map { sets -> Result.success(sets.map(PreparedSetWithAssets::toModel)) }
        .catch { cause -> emit(Result.failure(cause.toDatabaseException())) }

    override suspend fun findSetById(id: Long): Result<PreparedStemSet?> = databaseCall {
        database.preparedSetDao().findById(id)?.toModel()
    }

    override suspend fun findSetBySource(
        sourceHash: String,
        pipelineId: String,
    ): Result<PreparedStemSet?> = databaseCall {
        database.preparedSetDao().findBySourceHashAndPipeline(sourceHash, pipelineId)?.toModel()
    }

    override suspend fun upsertSet(set: PreparedStemSet): Result<PreparedStemSet> = databaseCall {
        val setId = database.preparedSetDao().upsertWithAssets(set.toEntity(), set::toAssetEntities)
        requireNotNull(database.preparedSetDao().findById(setId)).toModel()
    }

    override suspend fun updateSetState(
        id: Long,
        state: PreparedSetState,
        updatedAtMs: Long,
    ): Result<Boolean> = databaseCall {
        database.preparedSetDao().updateState(id, state.name, updatedAtMs) > 0
    }

    override suspend fun deleteSet(id: Long): Result<Boolean> = databaseCall {
        database.preparedSetDao().delete(id) > 0
    }

    override fun observeTempo(trackId: Long): Flow<Result<TrackTempo?>> = database
        .trackAnalysisDao()
        .observeByTrackId(trackId)
        .map { entity -> Result.success(entity?.toModel()) }
        .catch { cause -> emit(Result.failure(cause.toDatabaseException())) }

    override fun observeAllTempos(): Flow<Result<List<TrackTempo>>> = database
        .trackAnalysisDao()
        .observeAll()
        .map { entities -> Result.success(entities.map(TrackAnalysisEntity::toModel)) }
        .catch { cause -> emit(Result.failure(cause.toDatabaseException())) }

    override suspend fun findTempo(trackId: Long): Result<TrackTempo?> = databaseCall {
        database.trackAnalysisDao().findByTrackId(trackId)?.toModel()
    }

    override suspend fun upsertTempo(tempo: TrackTempo): Result<Unit> = databaseCall {
        database.trackAnalysisDao().upsert(tempo.toEntity())
    }

    override suspend fun updateTempoState(
        trackId: Long,
        state: TempoAnalysisState,
        updatedAtMs: Long,
    ): Result<Boolean> = databaseCall {
        database.trackAnalysisDao().updateState(trackId, state.name, updatedAtMs) > 0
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
                .addMigrations(*DjDatabaseMigrations.ALL)
                .build(),
        )
    }
}

private fun Throwable.toDatabaseException(): DjErrorException = DjErrorException(DjError.DatabaseFailure)
