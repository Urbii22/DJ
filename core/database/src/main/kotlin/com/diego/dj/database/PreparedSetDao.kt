package com.diego.dj.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
internal interface PreparedSetDao {
    @Transaction
    @Query("SELECT * FROM prepared_sets WHERE track_id = :trackId ORDER BY updated_at_ms DESC")
    fun observeForTrack(trackId: Long): Flow<List<PreparedSetWithAssets>>

    @Transaction
    @Query("SELECT * FROM prepared_sets WHERE id = :id LIMIT 1")
    suspend fun findById(id: Long): PreparedSetWithAssets?

    @Transaction
    @Query(
        "SELECT * FROM prepared_sets WHERE source_hash = :sourceHash AND pipeline_id = :pipelineId LIMIT 1",
    )
    suspend fun findBySourceHashAndPipeline(
        sourceHash: String,
        pipelineId: String,
    ): PreparedSetWithAssets?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSet(set: PreparedSetEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAssets(assets: List<PreparedAssetEntity>)

    @Query("DELETE FROM prepared_assets WHERE set_id = :setId")
    suspend fun deleteAssetsForSet(setId: Long)

    @Query("UPDATE prepared_sets SET state = :state, updated_at_ms = :updatedAtMs WHERE id = :id")
    suspend fun updateState(id: Long, state: String, updatedAtMs: Long): Int

    @Query("DELETE FROM prepared_sets WHERE id = :id")
    suspend fun delete(id: Long): Int

    /** Replaces the set row and its assets atomically; returns the effective set id. */
    @Transaction
    suspend fun upsertWithAssets(
        set: PreparedSetEntity,
        assetsForSet: (Long) -> List<PreparedAssetEntity>,
    ): Long {
        val rowId = insertSet(set)
        val setId = if (set.id != 0L) set.id else rowId
        deleteAssetsForSet(setId)
        insertAssets(assetsForSet(setId))
        return setId
    }
}
