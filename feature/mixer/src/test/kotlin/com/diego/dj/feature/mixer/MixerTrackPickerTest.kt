package com.diego.dj.feature.mixer

import com.diego.dj.model.LibraryTrack
import com.diego.dj.model.TrackAvailability
import com.diego.dj.model.TrackId
import com.diego.dj.model.TrackSourceType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MixerTrackPickerTest {

    @Test
    fun availableTracksComeFirstAndAreSortedByTitle() {
        val options = toMixerTrackOptions(
            listOf(
                track(1, "Zenith", TrackAvailability.AVAILABLE),
                track(2, "Aurora", TrackAvailability.MISSING),
                track(3, "midnight", TrackAvailability.AVAILABLE),
            ),
        )
        assertEquals(listOf("midnight", "Zenith", "Aurora"), options.map(MixerTrackOption::title))
    }

    @Test
    fun unavailableTracksStayVisibleButDisabledWithTheReason() {
        val options = toMixerTrackOptions(
            listOf(
                track(1, "Perdida", TrackAvailability.MISSING),
                track(2, "Cambiada", TrackAvailability.OUTDATED),
            ),
        ).associateBy(MixerTrackOption::title)

        assertFalse(options.getValue("Perdida").available)
        assertEquals("NO DISPONIBLE", options.getValue("Perdida").stateLabel)
        assertFalse(options.getValue("Cambiada").available)
        assertEquals("CAMBIÓ EN ORIGEN", options.getValue("Cambiada").stateLabel)
    }

    @Test
    fun availableTracksCarryNoStateLabel() {
        val option = toMixerTrackOptions(listOf(track(1, "Lista", TrackAvailability.AVAILABLE))).single()
        assertTrue(option.available)
        assertNull(option.stateLabel)
        assertEquals(TrackId(1), option.trackId)
    }

    @Test
    fun anEmptyLibraryProducesAnEmptyMenu() {
        assertTrue(toMixerTrackOptions(emptyList()).isEmpty())
    }

    private fun track(id: Long, title: String, availability: TrackAvailability) = LibraryTrack(
        id = TrackId(id),
        uri = "content://media/audio/$id",
        sourceType = TrackSourceType.SAF,
        title = title,
        artist = "Artista $id",
        album = null,
        durationMs = 0L,
        sourceHash = null,
        quickFingerprint = null,
        mimeType = "audio/mpeg",
        sizeBytes = 1L,
        lastModifiedMs = 0L,
        availability = availability,
        sampleRate = null,
        channels = null,
        frameCount = null,
        importedAtMs = 0L,
        updatedAtMs = 0L,
    )
}
