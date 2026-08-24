package com.diego.dj

import com.diego.dj.audio.api.AudioCommand
import com.diego.dj.audio.api.ContinuousParameter
import com.diego.dj.model.DeckId
import com.diego.dj.model.StemPreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppContainerTest {
    @Test
    fun `composition root provides an audio engine`() {
        assertNotNull(AppContainer().audioEngine)
    }

    @Test
    fun `fake engine exposes confirmed command state`() {
        val engine = AppContainer().audioEngine

        val receipt = engine.submit(AudioCommand.Play(commandId = 7, deck = DeckId.A))
        assertTrue(receipt.accepted)
        assertEquals(7L, receipt.commandId)
        assertTrue(engine.snapshots.value.deckA.isPlaying)

        engine.submit(
            AudioCommand.ApplyStemPreset(
                commandId = 8,
                deck = DeckId.A,
                preset = StemPreset.INSTRUMENTAL,
            ),
        )
        assertEquals(StemPreset.INSTRUMENTAL, engine.snapshots.value.deckA.preset)
    }

    @Test
    fun `fake engine coalesces stale continuous parameters and clamps values`() {
        val engine = AppContainer().audioEngine

        assertTrue(engine.setParameter(ContinuousParameter.CROSS_FADER, 2f, sequence = 1))
        assertFalse(engine.setParameter(ContinuousParameter.CROSS_FADER, 0f, sequence = 1))
        assertEquals(1f, engine.snapshots.value.crossfader, 0f)
    }
}
