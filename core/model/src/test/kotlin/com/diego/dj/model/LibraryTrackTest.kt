package com.diego.dj.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class LibraryTrackTest {
    @Test
    fun `track identity keeps URI and availability`() {
        val track = sampleTrack()

        assertEquals("content://media/external/audio/media/42", track.uri)
        assertEquals(TrackAvailability.AVAILABLE, track.availability)
        assertEquals(TrackSourceType.MEDIA_STORE, track.sourceType)
    }

    @Test
    fun `track rejects invalid temporal metadata`() {
        assertThrows(IllegalArgumentException::class.java) {
            sampleTrack(importedAtMs = 100L, updatedAtMs = 99L)
        }
    }

    private fun sampleTrack(importedAtMs: Long = 100L, updatedAtMs: Long = 100L) = LibraryTrack(
        id = TrackId(42L),
        uri = "content://media/external/audio/media/42",
        sourceType = TrackSourceType.MEDIA_STORE,
        title = "Fixture",
        artist = "Test Artist",
        album = null,
        durationMs = 1_000L,
        sourceHash = null,
        quickFingerprint = "quick-42",
        mimeType = "audio/ogg",
        sizeBytes = 10L,
        lastModifiedMs = 100L,
        availability = TrackAvailability.AVAILABLE,
        sampleRate = 48_000,
        channels = 2,
        frameCount = 48_000L,
        importedAtMs = importedAtMs,
        updatedAtMs = updatedAtMs,
    )
}
