package com.diego.dj.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BeatgridTest {

    private val grid = Beatgrid.create(
        bpm = 128.0,
        firstBeatFrame = 11_025L,
        sampleRate = 44_100,
        confidence = 0.9f,
    )!!

    @Test
    fun `frames per beat follows source sample rate not output rate`() {
        // 128 BPM at 44.1 kHz -> 20 671.875 frames per beat exactly.
        assertEquals(20_671.875, grid.framesPerBeat, 1e-9)
    }

    @Test
    fun `create normalizes the first beat into the first period`() {
        val shifted = Beatgrid.create(
            bpm = 128.0,
            firstBeatFrame = 11_025L + 20_672L * 7L,
            sampleRate = 44_100,
            confidence = 0.9f,
        )
        assertNotNull(shifted)
        assertTrue(shifted!!.firstBeatFrame.value < grid.framesPerBeat)
    }

    @Test
    fun `create rejects out of range tempo`() {
        assertNull(Beatgrid.create(20.0, 0L, 44_100, 0.9f))
        assertNull(Beatgrid.create(400.0, 0L, 44_100, 0.9f))
        assertNull(Beatgrid.create(Double.NaN, 0L, 44_100, 0.9f))
    }

    @Test
    fun `beat index and frame round trip`() {
        for (index in listOf(0L, 1L, 4L, 63L, 1024L)) {
            val frame = grid.frameOfBeat(index)
            assertEquals(index, grid.beatIndexAt(frame))
        }
    }

    @Test
    fun `nearest beat snaps in both directions`() {
        val beat = grid.frameOfBeat(16L)
        assertEquals(beat, grid.nearestBeatFrame(SourceFrame(beat.value + 500L)))
        assertEquals(beat, grid.nearestBeatFrame(SourceFrame(beat.value - 500L)))
    }

    @Test
    fun `doubled and halved stay inside the supported range`() {
        // 128 * 2 = 256 exceeds MAX_BPM (250): the correction is refused, not clamped.
        assertNull(grid.doubled())
        val halved = grid.halved()
        assertNotNull(halved)
        assertEquals(64.0, halved!!.bpm, 1e-9)
        assertEquals(BeatgridOrigin.MANUAL, halved.origin)
        val doubled = halved.doubled()
        assertNotNull(doubled)
        assertEquals(128.0, doubled!!.bpm, 1e-9)
    }

    @Test
    fun `shift moves the downbeat and marks the grid manual`() {
        val shifted = grid.shiftedBy(1_000L)
        assertEquals((11_025L + 1_000L), shifted.firstBeatFrame.value)
        assertEquals(BeatgridOrigin.MANUAL, shifted.origin)
        assertEquals(1f, shifted.confidence)
        // A negative shift wraps into the first period instead of going negative.
        val wrapped = grid.shiftedBy(-12_000L)
        assertTrue(wrapped.firstBeatFrame.value >= 0L)
        assertTrue(wrapped.firstBeatFrame.value < grid.framesPerBeat)
    }

    @Test
    fun `phase and beat in bar are stable`() {
        val downbeat = grid.frameOfBeat(0L)
        assertEquals(1, grid.beatInBarAt(downbeat))
        assertEquals(2, grid.beatInBarAt(grid.frameOfBeat(1L)))
        assertEquals(1, grid.beatInBarAt(grid.frameOfBeat(4L)))
        assertEquals(0f, grid.phaseAt(downbeat), 1e-4f)
    }

    @Test
    fun `beat frames for waveform stay bounded`() {
        val beats = grid.beatFramesUntil(44_100L * 60L * 60L)
        assertEquals(Beatgrid.MAX_RENDERED_BEATS, beats.size)
        assertTrue(beats.zipWithNext().all { (a, b) -> a.value < b.value })
    }

    @Test
    fun `low confidence never allows automatic sync`() {
        val low = grid.copy(confidence = 0.2f)
        assertFalse(low.allowsAutomaticSync)
        assertEquals(TempoConfidence.LOW, low.confidenceLevel)
        // Manual edits are trusted even though they started from a low confidence estimate.
        assertTrue(low.shiftedBy(0L).allowsAutomaticSync)
    }

    @Test
    fun `track tempo validation marks stale analysis as outdated without deleting the grid`() {
        val tempo = TrackTempo(
            trackId = TrackId(1L),
            state = TempoAnalysisState.READY,
            beatgrid = grid,
            sourceHash = "abc",
            analysisVersion = 1,
            gridVersion = 1,
            analyzedAtMs = 10L,
            updatedAtMs = 10L,
        )
        val same = tempo.validatedAgainst("abc", 1, 20L)
        assertEquals(tempo, same)
        val newVersion = tempo.validatedAgainst("abc", 2, 20L)
        assertEquals(TempoAnalysisState.OUTDATED, newVersion.state)
        assertNotNull(newVersion.beatgrid)
        val newContent = tempo.validatedAgainst("zzz", 1, 20L)
        assertEquals(TempoAnalysisState.OUTDATED, newContent.state)
        assertFalse(newVersion.isUsable)
        assertNull(newVersion.displayBpm)
    }

    @Test
    fun `bpm formatting is locale stable`() {
        assertEquals("128.0", formatBpm(128.0))
        assertEquals("87.5", formatBpm(87.46))
        assertEquals("—", formatBpm(null))
        assertEquals("—", formatBpm(Double.NaN))
    }
}
