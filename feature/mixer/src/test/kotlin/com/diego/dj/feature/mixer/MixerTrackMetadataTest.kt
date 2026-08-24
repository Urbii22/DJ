package com.diego.dj.feature.mixer

import com.diego.dj.model.TrackId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MixerTrackMetadataTest {
    @Test
    fun `metadata resolves using the confirmed engine track id`() {
        val trackId = TrackId(42L)
        val metadata = MixerTrackMetadata(title = "thoughtness", artist = null)

        assertEquals(metadata, resolveMixerTrackMetadata(trackId, mapOf(trackId to metadata)))
    }

    @Test
    fun `unknown engine track keeps the design fallback`() {
        assertNull(resolveMixerTrackMetadata(TrackId(7L), emptyMap()))
        assertNull(resolveMixerTrackMetadata(null, emptyMap()))
    }
}
