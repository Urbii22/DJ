package com.diego.dj.feature.mixer

import com.diego.dj.model.DeckId
import org.junit.Assert.assertEquals
import org.junit.Test

class MixerControlStateTest {
    @Test
    fun controlValuesAreClampedToSupportedRange() {
        val state = DeckControlState()
            .withValue(MixerControl.LOW, -1f)
            .withValue(MixerControl.HIGH, 2f)

        assertEquals(0f, state.low)
        assertEquals(1f, state.high)
    }

    @Test
    fun updatingOneDeckDoesNotChangeTheOtherDeck() {
        val initial = MixerControlState()
        val updatedDeckA = initial.deck(DeckId.A).withValue(MixerControl.MID, 0.75f)
        val updated = initial.update(DeckId.A, updatedDeckA)

        assertEquals(0.75f, updated.deckA.mid)
        assertEquals(0.5f, updated.deckB.mid)
    }

    @Test
    fun normalizedValueMapsToTwelveDbEitherSideOfNeutral() {
        assertEquals(-12f, normalizedControlToDb(0f))
        assertEquals(0f, normalizedControlToDb(0.5f))
        assertEquals(12f, normalizedControlToDb(1f))
    }

    @Test
    fun eqBandsKillAtTheBottomOfTheirTravel() {
        assertEquals(0f, MixerControl.LOW.toLinearGain(0f), 0f)
        assertEquals(0f, MixerControl.MID.toLinearGain(0.01f), 0f)
        assertEquals(0f, MixerControl.HIGH.toLinearGain(-1f), 0f)
    }

    @Test
    fun eqBandsFollowTheDisplayedDbCurveAboveKill() {
        assertEquals(1f, MixerControl.LOW.toLinearGain(0.5f), 1e-4f)
        // +12 dB en el tope y -12 dB justo por encima del kill.
        assertEquals(3.9811f, MixerControl.HIGH.toLinearGain(1f), 1e-3f)
        assertEquals(0.2512f, MixerControl.MID.toLinearGain(0.02f), 2e-2f)
    }

    @Test
    fun trimGainHasNoKillAndClampsToTwelveDb() {
        assertEquals(0.2512f, MixerControl.GAIN.toLinearGain(0f), 1e-3f)
        assertEquals(1f, MixerControl.GAIN.toLinearGain(0.5f), 1e-4f)
        assertEquals(3.9811f, MixerControl.GAIN.toLinearGain(2f), 1e-3f)
    }

    @Test
    fun everyControlMapsToADistinctEngineParameterPerDeck() {
        val parameters = DeckId.entries.flatMap { deck ->
            MixerControl.entries.map { control -> control.continuousParameter(deck) }
        }
        assertEquals(parameters.size, parameters.toSet().size)
    }

    @Test
    fun controlValueLabelsAnnounceKillOnlyForEqBands() {
        assertEquals("KILL", MixerControl.LOW.formatControlValue(0f))
        assertEquals("-12.0 dB", MixerControl.GAIN.formatControlValue(0f))
        assertEquals("+12.0 dB", MixerControl.HIGH.formatControlValue(1f))
    }
}
