package com.diego.dj.database

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.diego.dj.model.LibraryTrack
import com.diego.dj.model.TrackAvailability
import com.diego.dj.model.TrackId
import com.diego.dj.model.TrackSourceType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TrackDaoInstrumentedTest {
    private lateinit var database: DjDatabase

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, DjDatabase::class.java).build()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun insertAndSearchMapWithoutExposingEntity() = runBlocking {
        database.trackDao().upsert(sampleTrack().toEntity())

        val result = database.trackDao().observeSearch("fixture").first().single().toModel()

        assertEquals(TrackId(7L), result.id)
        assertEquals("content://com.example/fixture", result.uri)
        assertEquals(TrackAvailability.AVAILABLE, result.availability)
    }

    @Test
    fun availabilityUpdateReturnsChangedRowCount() = runBlocking {
        database.trackDao().upsert(sampleTrack().toEntity())

        val changed = database.trackDao().updateAvailability(7L, TrackAvailability.MISSING.name, 11L)
        val result = database.trackDao().findById(7L)?.toModel()

        assertEquals(1, changed)
        assertNotNull(result)
        assertEquals(TrackAvailability.MISSING, result?.availability)
    }

    @Test
    fun sourceHashLookupFindsCanonicalTrack() = runBlocking {
        database.trackDao().upsert(sampleTrack().copy(sourceHash = "sha-256").toEntity())

        val result = database.trackDao().findBySourceHash("sha-256")?.toModel()

        assertNotNull(result)
        assertEquals(TrackId(7L), result?.id)
    }

    private fun sampleTrack() = LibraryTrack(
        id = TrackId(7L),
        uri = "content://com.example/fixture",
        sourceType = TrackSourceType.SAF,
        title = "Fixture Track",
        artist = "Test Artist",
        album = null,
        durationMs = 2_000L,
        sourceHash = "sha-256",
        quickFingerprint = "fixture-quick",
        mimeType = "audio/ogg",
        sizeBytes = 100L,
        lastModifiedMs = 10L,
        availability = TrackAvailability.AVAILABLE,
        sampleRate = 48_000,
        channels = 2,
        frameCount = 96_000L,
        importedAtMs = 10L,
        updatedAtMs = 10L,
    )
}
