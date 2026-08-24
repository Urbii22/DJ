package com.diego.dj.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class SourceFrameTest {
    @Test
    fun sourceFrameCannotBeNegative() {
        assertThrows(IllegalArgumentException::class.java) { SourceFrame(-1L) }
    }

    @Test
    fun waveformAcceptsNormalizedLevelsAndPreservesSourceDuration() {
        val waveform = WaveformData(
            sampleRate = 44_100,
            frameCount = 88_200L,
            levels = listOf(0f, 0.25f, 1f),
        )

        assertEquals(44_100, waveform.sampleRate)
        assertEquals(88_200L, waveform.frameCount)
        assertEquals(listOf(0f, 0.25f, 1f), waveform.levels)
    }

    @Test
    fun waveformRejectsMoreThanThePublishedLevelBudget() {
        assertThrows(IllegalArgumentException::class.java) {
            WaveformData(
                sampleRate = 48_000,
                frameCount = 48_000L,
                levels = List(WaveformData.MAX_LEVELS + 1) { 0.5f },
            )
        }
    }
}
