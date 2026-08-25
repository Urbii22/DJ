package com.diego.dj.database

import android.content.Context

object DatabaseModule {
    /** The returned store also implements [PreparedStemStore] over the same database. */
    fun createTrackStore(context: Context, databaseName: String = "dj.db"): RoomTrackStore =
        RoomTrackStore.create(context, databaseName)
}
