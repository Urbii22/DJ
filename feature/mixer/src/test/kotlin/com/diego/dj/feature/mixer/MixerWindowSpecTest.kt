package com.diego.dj.feature.mixer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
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

    @Test
    fun narrowLandscapeFallsBackToSingleDeckInsteadOfSqueezingBoth() {
        // Ventana partida en multi-window: dos decks dejarian menos de 250 dp a cada uno.
        assertEquals(MixerWindowMode.COMPACT_SINGLE, resolveMixerWindowMode(480f, 360f))
    }

    @Test
    fun deckMetricsNeverExceedTheAvailableHeightAcrossRealViewports() {
        // Alto util del panel de deck en moviles reales, del mas pequeno al mas grande, incluyendo
        // ventanas partidas. Ninguno debe recortar contenido.
        val heights = listOf(
            120f, 160f, 200f, 240f, 260f, 280f, 300f, 312f, 340f, 360f,
            400f, 460f, 520f, 640f, 800f, 1000f,
        )
        val fontScales = listOf(0.85f, 1.0f, 1.15f, 1.3f, 1.5f, 2.0f)
        heights.forEach { height ->
            fontScales.forEach { fontScale ->
                val metrics = resolveMixerDeckMetrics(height, 300f, fontScale)
                if (!metrics.requiresScroll) {
                    assertTrue(
                        "El panel de $height dp con fontScale $fontScale pide ${metrics.requiredHeightDp} dp",
                        metrics.requiredHeightDp <= height + TOLERANCE_DP,
                    )
                }
            }
        }
    }

    @Test
    fun essentialTouchTargetsStayAtFortyEightDpEvenWhenTheWindowIsTiny() {
        val metrics = resolveMixerDeckMetrics(availableHeightDp = 130f, availableWidthDp = 240f)
        assertEquals(48f, metrics.controlRowHeight.value, TOLERANCE_DP)
    }

    @Test
    fun theTimeRowIsTheFirstContentDroppedWhenHeightRunsOut() {
        val comfortable = resolveMixerDeckMetrics(availableHeightDp = 320f, availableWidthDp = 300f)
        val tight = resolveMixerDeckMetrics(availableHeightDp = 250f, availableWidthDp = 300f)
        assertTrue(comfortable.showTimeRow)
        assertFalse(tight.showTimeRow)
        assertFalse(tight.requiresScroll)
    }

    @Test
    fun belowTheAccessibleFloorThePanelScrollsInsteadOfClipping() {
        val metrics = resolveMixerDeckMetrics(availableHeightDp = 120f, availableWidthDp = 300f)
        assertTrue(metrics.requiresScroll)
        assertEquals(48f, metrics.controlRowHeight.value, TOLERANCE_DP)
    }

    @Test
    fun tallWindowsGrowTheWaveformInsteadOfLeavingDeadSpace() {
        val metrics = resolveMixerDeckMetrics(availableHeightDp = 700f, availableWidthDp = 400f)
        assertTrue(metrics.waveformFlexible)
        assertTrue(metrics.showTimeRow)
    }

    @Test
    fun flexibleWaveformAndScrollAreNeverRequestedTogether() {
        (100..900 step 5).forEach { height ->
            val metrics = resolveMixerDeckMetrics(height.toFloat(), 300f, 1.3f)
            assertFalse(metrics.waveformFlexible && metrics.requiresScroll)
        }
    }

    @Test
    fun metricsGrowMonotonicallyWithAvailableHeight() {
        var previous = 0f
        (150..400 step 10).forEach { height ->
            val metrics = resolveMixerDeckMetrics(height.toFloat(), 300f)
            val current = metrics.waveformHeight.value + metrics.trackRowHeight.value
            assertTrue("Regresion de tamano en $height dp", current >= previous - TOLERANCE_DP)
            previous = current
        }
    }

    @Test
    fun loopChipsDisappearOnNarrowDecksToProtectTransportTargets() {
        assertFalse(resolveMixerDeckMetrics(320f, 240f).showLoopChips)
        assertTrue(resolveMixerDeckMetrics(320f, 300f).showLoopChips)
    }

    private companion object {
        const val TOLERANCE_DP = 0.01f
    }
}
