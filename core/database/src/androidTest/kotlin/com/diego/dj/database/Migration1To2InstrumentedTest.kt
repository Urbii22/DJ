package com.diego.dj.database

import android.content.Context
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.diego.dj.model.PreparedSetState
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class Migration1To2InstrumentedTest {
    @get:Rule
    val migrationHelper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        DjDatabase::class.java,
    )

    @Test
    fun migrate1To2PreservesTracksAndEnablesPreparedSets() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val databaseName = "dj-migration-1-2-${System.nanoTime()}.db"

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
                        21, 'content://com.example/migration-fixture', 'SAF', 'Migration fixture',
                        NULL, NULL, 3000, 'migration-hash', 'migration-quick',
                        'audio/flac', 200, 20, 'AVAILABLE', 44100, 2, 132300, 20, 20
                    )
                    """.trimIndent(),
                )
                close()
            }

            migrationHelper.runMigrationsAndValidate(
                databaseName,
                2,
                true,
                DjDatabaseMigrations.MIGRATION_1_2,
            )

            val database = Room.databaseBuilder(context, DjDatabase::class.java, databaseName)
                .addMigrations(*DjDatabaseMigrations.ALL)
                .build()
            migrationHelper.closeWhenFinished(database)

            runBlocking {
                val track = database.trackDao().findById(21L)?.toModel()
                requireNotNull(track)
                assertEquals("migration-hash", track.sourceHash)

                val setId = database.preparedSetDao().upsertWithAssets(
                    PreparedSetEntity(
                        id = 0L,
                        trackId = 21L,
                        sourceHash = "migration-hash",
                        pipelineId = "external-v1",
                        state = PreparedSetState.PENDING.name,
                        sampleRate = 44100,
                        channels = 2,
                        frameCount = 132_300L,
                        directory = "sets/migration-hash/external-v1",
                        createdAtMs = 30L,
                        updatedAtMs = 30L,
                    ),
                ) { id ->
                    listOf(
                        PreparedAssetEntity(0L, id, "VOCALS", "vocals.flac", 10L, "c1"),
                    )
                }
                val stored = database.preparedSetDao().findById(setId)
                assertNotNull(stored)
                assertEquals(1, stored?.assets?.size)
            }
        } finally {
            context.deleteDatabase(databaseName)
        }
    }
}
