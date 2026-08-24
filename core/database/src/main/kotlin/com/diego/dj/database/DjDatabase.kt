package com.diego.dj.database

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [TrackEntity::class],
    version = 1,
    exportSchema = true,
)
internal abstract class DjDatabase : RoomDatabase() {
    abstract fun trackDao(): TrackDao
}
