package com.diego.dj.database

import android.content.Context

object DatabaseModule {
    fun createTrackStore(context: Context, databaseName: String = "dj.db"): TrackStore =
        RoomTrackStore.create(context, databaseName)
}
