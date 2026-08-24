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
}
