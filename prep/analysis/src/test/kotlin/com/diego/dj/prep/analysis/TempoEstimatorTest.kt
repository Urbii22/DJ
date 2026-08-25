package com.diego.dj.prep.analysis

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Fixtures sintéticos y con licencia trivial: se generan aquí, no se versiona audio comercial.
 */
class TempoEstimatorTest {

    @Test
    fun `detects a steady four on the floor tempo`() {
        val result = estimate(bpm = 128.0, seconds = 40.0)
        assertNotNull(result)
        assertEquals(128.0, result!!.bpm, 128.0 * TEMPO_TOLERANCE)
    }

    @Test
    fun `detects a slower tempo`() {
        val result = estimate(bpm = 92.0, seconds = 40.0)
        assertNotNull(result)
        assertEquals(92.0, result!!.bpm, 92.0 * TEMPO_TOLERANCE)
    }

    @Test
    fun `fast tempo is not reported at half speed`() {
        // 174 BPM: la autocorrelación por sí sola devuelve 87; la comprobación de energía
        // entre beats es la que evita el clásico error de media velocidad.
        val result = estimate(bpm = 174.0, seconds = 40.0)
        assertNotNull(result)
        assertEquals(174.0, result!!.bpm, 174.0 * TEMPO_TOLERANCE)
    }

    @Test
    fun `eighth note hats do not double the reported tempo`() {
        val result = estimate(bpm = 124.0, seconds = 40.0, subdivisions = 2)
        assertNotNull(result)
        assertEquals(124.0, result!!.bpm, 124.0 * TEMPO_TOLERANCE)
    }

    @Test
    fun `phase lands on the first beat of the source`() {
        val sampleRate = 44_100
        val bpm = 128.0
        val offsetFrames = 7_000
        val result = estimate(bpm = bpm, seconds = 40.0, sampleRate = sampleRate, offsetFrames = offsetFrames)
        assertNotNull(result)
        val period = (60.0 / bpm * sampleRate)
        val expected = offsetFrames % period
        val actual = result!!.firstBeatFrame % period.toLong()
        val error = min(abs(actual - expected), period - abs(actual - expected))
        assertTrue(
            "First beat off by ${error / sampleRate * 1000} ms",
            error < PHASE_TOLERANCE_SECONDS * sampleRate,
        )
    }

    @Test
    fun `confidence collapses on unpitched noise without pulse`() {
        val random = Random(7)
        val samples = FloatArray(44_100 * 20) { random.nextFloat() * 2f - 1f }
        val result = estimate(samples, 44_100)
        // Puede devolver un tempo, pero nunca con confianza alta: la UI no debe sincronizar solo.
        if (result != null) {
            assertTrue("Confidence was ${result.confidence}", result.confidence < 0.75f)
        }
    }

    @Test
    fun `high confidence on a clean loop`() {
        val result = estimate(bpm = 128.0, seconds = 60.0)
        assertNotNull(result)
        assertTrue("Confidence was ${result!!.confidence}", result.confidence >= 0.45f)
    }

    private fun estimate(
        bpm: Double,
        seconds: Double,
        sampleRate: Int = 44_100,
        offsetFrames: Int = 0,
        subdivisions: Int = 1,
    ): TempoResult? = estimate(
        percussiveTrack(bpm, seconds, sampleRate, offsetFrames, subdivisions),
        sampleRate,
    )

    private fun estimate(samples: FloatArray, sampleRate: Int): TempoResult? {
        val builder = SpectralFluxEnvelopeBuilder(sampleRate)
        builder.accept(samples, samples.size)
        return TempoEstimator.estimate(builder.build())
    }

    /**
     * Patrón percusivo determinista: bombo en cada beat, hi-hat opcional en las subdivisiones y
     * un bajo sostenido para que la envolvente no sea un tren de impulsos perfecto.
     */
    private fun percussiveTrack(
        bpm: Double,
        seconds: Double,
        sampleRate: Int,
        offsetFrames: Int,
        subdivisions: Int,
    ): FloatArray {
        val total = (seconds * sampleRate).toInt()
        val samples = FloatArray(total)
        val random = Random(42)
        for (index in 0 until total) {
            samples[index] = (0.05 * sin(2.0 * PI * 55.0 * index / sampleRate)).toFloat()
        }
        val framesPerBeat = 60.0 / bpm * sampleRate
        val framesPerHit = framesPerBeat / subdivisions
        var hit = 0
        while (true) {
            val start = (offsetFrames + hit * framesPerHit).roundToInt()
            if (start >= total) break
            val onBeat = hit % subdivisions == 0
            val length = if (onBeat) (0.12 * sampleRate).toInt() else (0.04 * sampleRate).toInt()
            val amplitude = if (onBeat) 0.9 else 0.35
            for (offset in 0 until length) {
                val position = start + offset
                if (position >= total) break
                val decay = exp(-offset / (length / 4.0))
                val body = if (onBeat) {
                    sin(2.0 * PI * 60.0 * offset / sampleRate) * 0.8 + (random.nextDouble() * 2 - 1) * 0.2
                } else {
                    (random.nextDouble() * 2 - 1)
                }
                samples[position] = (samples[position] + amplitude * decay * body).toFloat()
                    .coerceIn(-1f, 1f)
            }
            hit++
        }
        return samples
    }

    private companion object {
        const val TEMPO_TOLERANCE = 0.01
        const val PHASE_TOLERANCE_SECONDS = 0.03
    }
}
