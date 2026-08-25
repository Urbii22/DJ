package com.diego.dj.feature.mixer

import com.diego.dj.audio.api.DeckLoadState
import com.diego.dj.audio.api.DeckSnapshot
import com.diego.dj.audio.api.EngineSnapshot
import com.diego.dj.model.DeckId
import com.diego.dj.model.SourceFrame
import com.diego.dj.model.TrackId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class MixerPlaybackPositionProjectionTest {
    private fun snapshot(frameA: Long, frameB: Long = 0L, playingA: Boolean = true) = EngineSnapshot(
        deckA = DeckSnapshot(
            deck = DeckId.A,
            trackId = TrackId(7L),
            isPlaying = playingA,
            sourceFrame = SourceFrame(frameA),
            sourceFrameCount = 48_000L * 180L,
            sourceSampleRate = 48_000,
            loadState = DeckLoadState.READY,
        ),
        deckB = DeckSnapshot(
            deck = DeckId.B,
            sourceFrame = SourceFrame(frameB),
        ),
        crossfader = 0.5f,
    )

    @Test
    fun `la proyeccion elimina la posicion de ambos decks`() {
        val projected = snapshot(frameA = 96_000L, frameB = 12_345L).withoutPlaybackPosition()

        assertEquals(SourceFrame(0L), projected.deckA.sourceFrame)
        assertEquals(SourceFrame(0L), projected.deckB.sourceFrame)
    }

    @Test
    fun `dos snapshots que solo difieren en posicion proyectan al mismo valor`() {
        val first = snapshot(frameA = 96_000L).withoutPlaybackPosition()
        val second = snapshot(frameA = 97_600L).withoutPlaybackPosition()

        assertEquals(first, second)
    }

    @Test
    fun `un cambio estructural sigue emitiendo tras la proyeccion`() {
        val playing = snapshot(frameA = 96_000L, playingA = true).withoutPlaybackPosition()
        val paused = snapshot(frameA = 96_000L, playingA = false).withoutPlaybackPosition()

        assertNotEquals(playing, paused)
    }

    @Test
    fun `la proyeccion conserva el resto del estado`() {
        val original = snapshot(frameA = 96_000L)
        val projected = original.withoutPlaybackPosition()

        assertEquals(original.deckA.trackId, projected.deckA.trackId)
        assertEquals(original.deckA.sourceFrameCount, projected.deckA.sourceFrameCount)
        assertEquals(original.deckA.loadState, projected.deckA.loadState)
        assertEquals(original.crossfader, projected.crossfader, 0f)
    }
}
