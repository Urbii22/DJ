package com.diego.dj.database

import android.content.Context
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class Schema1CompatibilityInstrumentedTest {
    @get:Rule
    val migrationHelper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        DjDatabase::class.java,
    )

    @Test
    fun schema1FixtureOpensWithCurrentDatabaseAndPreservesData() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val databaseName = "dj-schema-1-${System.nanoTime()}.db"

        try {
            migrationHelper.createDatabase(databaseName, 1).apply {
                execSQL(
                    """
                    INSERT INTO tracks (
                        id, uri, source_type, title, artist, album, duration_ms,
                        source_hash, quick_fingerprint, mime_type, size_bytes,
                        last_modified_ms, availability, sample_rate, channels,
                        frame_count, imported_at_ms, updated_at_ms
                    ) VALUES (
                        7, 'content://com.example/schema-1', 'SAF', 'Schema 1 fixture',
                        'Fixture Artist', NULL, 2000, 'schema-1-hash', 'schema-1-quick',
                        'audio/ogg', 100, 10, 'AVAILABLE', 48000, 2, 96000, 10, 10
                    )
                    """.trimIndent(),
                )
                close()
            }

            val database = Room.databaseBuilder(context, DjDatabase::class.java, databaseName)
                .addMigrations(*DjDatabaseMigrations.ALL)
                .build()
            migrationHelper.closeWhenFinished(database)

            val track = runBlocking { database.trackDao().findById(7L)?.toModel() }

            requireNotNull(track)
            assertEquals("content://com.example/schema-1", track.uri)
            assertEquals("Schema 1 fixture", track.title)
            assertEquals("schema-1-hash", track.sourceHash)
            assertEquals(96_000L, track.frameCount)
        } finally {
            context.deleteDatabase(databaseName)
        }
    }
}
