package com.diego.dj.model

import org.junit.Assert.assertEquals
import org.junit.Test

class StemPresetTest {
    @Test
    fun `instrumental keeps every non-vocal stem`() {
        assertEquals(0f, StemPreset.INSTRUMENTAL.gains[Stem.VOCALS])
        assertEquals(1f, StemPreset.INSTRUMENTAL.gains[Stem.DRUMS])
        assertEquals(1f, StemPreset.INSTRUMENTAL.gains[Stem.BASS])
        assertEquals(1f, StemPreset.INSTRUMENTAL.gains[Stem.OTHER])
    }

    @Test
    fun `drums preset is explicit and complete`() {
        assertEquals(mapOf(Stem.VOCALS to 0f, Stem.DRUMS to 1f, Stem.BASS to 0f, Stem.OTHER to 0f), StemPreset.DRUMS.gains)
    }
}
