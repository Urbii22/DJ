package com.diego.dj.feature.mixer

import org.junit.Assert.assertEquals
import org.junit.Test

class MixerWindowSpecTest {
    @Test
    fun phoneLandscapeUsesTwoCompactDecks() {
        assertEquals(MixerWindowMode.COMPACT_DUAL, resolveMixerWindowMode(914f, 411f))
    }

    @Test
    fun shortLandscapeStillAvoidsVerticalScroll() {
        assertEquals(MixerWindowMode.COMPACT_DUAL, resolveMixerWindowMode(600f, 360f))
    }

    @Test
    fun portraitUsesOneDeckSelector() {
        assertEquals(MixerWindowMode.COMPACT_SINGLE, resolveMixerWindowMode(411f, 914f))
    }

    @Test
    fun largeWindowGetsExpandedMode() {
        assertEquals(MixerWindowMode.EXPANDED, resolveMixerWindowMode(1200f, 800f))
    }
}
