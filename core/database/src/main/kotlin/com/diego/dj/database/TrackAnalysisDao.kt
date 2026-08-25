package com.diego.dj.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
internal interface TrackAnalysisDao {
    @Query("SELECT * FROM track_analysis WHERE track_id = :trackId LIMIT 1")
    suspend fun findByTrackId(trackId: Long): TrackAnalysisEntity?

    @Query("SELECT * FROM track_analysis WHERE track_id = :trackId LIMIT 1")
    fun observeByTrackId(trackId: Long): Flow<TrackAnalysisEntity?>

    @Query("SELECT * FROM track_analysis")
    fun observeAll(): Flow<List<TrackAnalysisEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(analysis: TrackAnalysisEntity)

    @Query(
        "UPDATE track_analysis SET state = :state, updated_at_ms = :updatedAtMs WHERE track_id = :trackId",
    )
    suspend fun updateState(trackId: Long, state: String, updatedAtMs: Long): Int
}
