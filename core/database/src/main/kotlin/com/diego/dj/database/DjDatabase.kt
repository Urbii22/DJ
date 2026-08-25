package com.diego.dj.database

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [
        TrackEntity::class,
        PreparedSetEntity::class,
        PreparedAssetEntity::class,
        TrackAnalysisEntity::class,
    ],
    version = 3,
    exportSchema = true,
)
internal abstract class DjDatabase : RoomDatabase() {
    abstract fun trackDao(): TrackDao

    abstract fun preparedSetDao(): PreparedSetDao

    abstract fun trackAnalysisDao(): TrackAnalysisDao
}
