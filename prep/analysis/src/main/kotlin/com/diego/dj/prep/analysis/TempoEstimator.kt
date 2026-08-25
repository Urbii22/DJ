package com.diego.dj.prep.analysis

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToLong

/** Tempo y fase estimados sobre una envolvente de onsets, en el dominio de la fuente. */
internal data class TempoResult(
    val bpm: Double,
    val firstBeatFrame: Long,
    val confidence: Float,
    val alternatives: List<Double>,
)

/**
 * Estimador de tempo constante: autocorrelación de la envolvente de onsets, refuerzo por peine de
 * armónicos, resolución de octava con pesos perceptuales y estimación de fase por tren de pulsos.
 *
 * Es determinista y puro sobre la envolvente, así que se prueba con fixtures sintéticos en JVM.
 */
internal object TempoEstimator {
    const val MIN_BPM: Double = 60.0
    const val MAX_BPM: Double = 200.0

    /** Centro perceptual del tempo; decide ×2/÷2 cuando la autocorrelación empata. */
    private const val PREFERRED_BPM = 122.0
    private const val PREFERRED_SPREAD = 0.85
    private const val COMB_HARMONICS = 4
    private const val REFINE_STEP = 0.02
    private const val PHASE_STEP = 0.1
    private const val MIN_ENVELOPE_HOPS = 64
    private const val OFFBEAT_RATIO_THRESHOLD = 0.65
    private const val MAX_OCTAVE_STEPS = 2

    fun estimate(envelope: OnsetEnvelope): TempoResult? {
        if (envelope.size < MIN_ENVELOPE_HOPS) return null
        val rate = envelope.rate
        val minLag = max(2.0, secondsPerBeat(MAX_BPM) * rate)
        val maxLag = min(envelope.size / 2.0, secondsPerBeat(MIN_BPM) * rate)
        if (maxLag <= minLag) return null

        val autocorrelation = autocorrelation(envelope.values, maxLag.toInt() * COMB_HARMONICS)
        if (autocorrelation.isEmpty()) return null

        val coarseLag = bestCombLag(autocorrelation, minLag, maxLag) ?: return null
        val refinedLag = refineLag(autocorrelation, coarseLag, minLag, maxLag)

        // Candidatos de octava: la autocorrelación no distingue 64 de 128 BPM, la fase y el peso
        // perceptual sí. Se evalúan explícitamente en vez de doblar a ciegas.
        val candidates = octaveCandidates(refinedLag, minLag, maxLag)
        val scored = candidates.map { lag ->
            val bpm = bpmOfLag(lag, rate)
            val comb = combScore(autocorrelation, lag)
            val phase = phaseScore(envelope, lag)
            lag to comb * phase.strength * perceptualWeight(bpm)
        }
        val best = scored.maxByOrNull { it.second } ?: return null
        val bestLag = resolveHalfTempo(envelope, best.first, minLag)
        val bpm = bpmOfLag(bestLag, rate)
        val phase = phaseScore(envelope, bestLag)

        val prominence = prominence(autocorrelation, bestLag, minLag, maxLag)
        val stability = halfConsistency(envelope, bpm)
        val confidence = (0.5 * prominence + 0.3 * (phase.strength - 1.0).coerceIn(0.0, 1.0) + 0.2 * stability)
            .coerceIn(0.0, 1.0)
            .toFloat()

        return TempoResult(
            bpm = bpm,
            firstBeatFrame = envelope.frameOfHop(phase.offsetHops + ONSET_HOP_BIAS),
            confidence = confidence,
            alternatives = scored
                .sortedByDescending { it.second }
                .map { bpmOfLag(it.first, rate) }
                .distinctBy { (it * 10).roundToLong() },
        )
    }

    /**
     * Sesgo entre el hop del flujo y el onset real: el flujo marca la ventana en la que la energía
     * ya ha subido, es decir medio hop después del ataque.
     */
    private const val ONSET_HOP_BIAS = -0.5

    private fun secondsPerBeat(bpm: Double): Double = 60.0 / bpm

    private fun bpmOfLag(lag: Double, rate: Double): Double = 60.0 * rate / lag

    private fun perceptualWeight(bpm: Double): Double {
        val deviation = ln(bpm / PREFERRED_BPM) / PREFERRED_SPREAD
        return exp(-0.5 * deviation * deviation)
    }

    private fun autocorrelation(values: FloatArray, maxLag: Int): DoubleArray {
        val size = values.size
        val limit = min(maxLag, size - 1)
        if (limit <= 1) return DoubleArray(0)
        val result = DoubleArray(limit + 1)
        for (lag in 0..limit) {
            var sum = 0.0
            var index = 0
            val last = size - lag
            while (index < last) {
                sum += values[index].toDouble() * values[index + lag]
                index++
            }
            // Normalizar por solape evita que los lags largos parezcan siempre peores.
            result[lag] = if (last > 0) sum / last else 0.0
        }
        return result
    }

    private fun interpolate(autocorrelation: DoubleArray, lag: Double): Double {
        if (lag < 0.0 || lag > autocorrelation.size - 1.0) return 0.0
        val index = lag.toInt()
        val fraction = lag - index
        val next = if (index + 1 < autocorrelation.size) autocorrelation[index + 1] else autocorrelation[index]
        return autocorrelation[index] * (1.0 - fraction) + next * fraction
    }

    /** Peine de armónicos: un tempo real refuerza también sus múltiplos enteros. */
    private fun combScore(autocorrelation: DoubleArray, lag: Double): Double {
        var score = 0.0
        var weight = 1.0
        for (harmonic in 1..COMB_HARMONICS) {
            score += weight * interpolate(autocorrelation, lag * harmonic)
            weight *= 0.5
        }
        return score
    }

    private fun bestCombLag(autocorrelation: DoubleArray, minLag: Double, maxLag: Double): Double? {
        var bestLag: Double? = null
        var bestScore = Double.NEGATIVE_INFINITY
        var lag = minLag
        while (lag <= maxLag) {
            val score = combScore(autocorrelation, lag)
            if (score > bestScore) {
                bestScore = score
                bestLag = lag
            }
            lag += 1.0
        }
        return bestLag
    }

    private fun refineLag(
        autocorrelation: DoubleArray,
        coarseLag: Double,
        minLag: Double,
        maxLag: Double,
    ): Double {
        var bestLag = coarseLag
        var bestScore = combScore(autocorrelation, coarseLag)
        var lag = (coarseLag - 1.0).coerceAtLeast(minLag)
        val upper = (coarseLag + 1.0).coerceAtMost(maxLag)
        while (lag <= upper) {
            val score = combScore(autocorrelation, lag)
            if (score > bestScore) {
                bestScore = score
                bestLag = lag
            }
            lag += REFINE_STEP
        }
        return bestLag
    }

    private fun octaveCandidates(lag: Double, minLag: Double, maxLag: Double): List<Double> =
        listOf(lag / 2.0, lag, lag * 2.0, lag * 2.0 / 3.0, lag * 3.0 / 2.0)
            .filter { it in minLag..maxLag }
            .distinct()

    /**
     * Corrige el error de media velocidad: si entre beat y beat hay tanta energía como en los
     * propios beats, el pulso real es el doble. La autocorrelación sola no puede distinguirlo
     * porque el periodo doble también correlaciona.
     */
    private fun resolveHalfTempo(envelope: OnsetEnvelope, lag: Double, minLag: Double): Double {
        var current = lag
        var guard = 0
        while (current / 2.0 >= minLag && guard < MAX_OCTAVE_STEPS) {
            val phase = phaseScore(envelope, current)
            if (offbeatRatio(envelope, current, phase.offsetHops) < OFFBEAT_RATIO_THRESHOLD) break
            current /= 2.0
            guard++
        }
        return current
    }

    /** Energía media a mitad de camino entre beats, relativa a la de los beats. */
    private fun offbeatRatio(envelope: OnsetEnvelope, lag: Double, offset: Double): Double {
        var onBeat = 0.0
        var offBeat = 0.0
        var count = 0
        var position = offset
        while (position + lag / 2.0 < envelope.size) {
            onBeat += envelope.interpolatedAt(position)
            offBeat += envelope.interpolatedAt(position + lag / 2.0)
            count++
            position += lag
        }
        if (count == 0 || onBeat <= 0.0) return 0.0
        return offBeat / onBeat
    }

    private data class Phase(val offsetHops: Double, val strength: Double)

    /**
     * Correlación con un tren de pulsos: además de la fase devuelve cuánta energía cae realmente
     * sobre los beats frente a la media, que es la señal más honesta de "esto tiene pulso".
     */
    private fun phaseScore(envelope: OnsetEnvelope, lag: Double): Phase {
        val values = envelope.values
        val mean = values.fold(0.0) { acc, value -> acc + value } / max(1, values.size)
        if (mean <= 0.0) return Phase(0.0, 0.0)
        var bestOffset = 0.0
        var bestMean = 0.0
        var offset = 0.0
        while (offset < lag) {
            var sum = 0.0
            var count = 0
            var position = offset
            while (position < values.size) {
                sum += envelope.interpolatedAt(position)
                count++
                position += lag
            }
            val pulseMean = if (count > 0) sum / count else 0.0
            if (pulseMean > bestMean) {
                bestMean = pulseMean
                bestOffset = offset
            }
            offset += PHASE_STEP
        }
        return Phase(bestOffset, bestMean / mean)
    }

    /** Cuánto destaca el pico elegido sobre el resto del rango: base de la confianza. */
    private fun prominence(
        autocorrelation: DoubleArray,
        bestLag: Double,
        minLag: Double,
        maxLag: Double,
    ): Double {
        val best = combScore(autocorrelation, bestLag)
        if (best <= 0.0) return 0.0
        var sum = 0.0
        var count = 0
        var lag = minLag
        while (lag <= maxLag) {
            sum += combScore(autocorrelation, lag)
            count++
            lag += 1.0
        }
        if (count == 0) return 0.0
        val mean = sum / count
        if (mean <= 0.0) return 1.0
        return ((best / mean - 1.0) / 1.5).coerceIn(0.0, 1.0)
    }

    /**
     * Estabilidad: si las dos mitades del tema no coinciden en tempo, el material no es de tempo
     * constante y la confianza debe bajar aunque el pico sea limpio.
     */
    private fun halfConsistency(envelope: OnsetEnvelope, bpm: Double): Double {
        if (envelope.size < MIN_ENVELOPE_HOPS * 4) return 0.5
        val middle = envelope.size / 2
        val first = estimateBpmOnly(OnsetEnvelope(envelope.values.copyOfRange(0, middle), envelope.hopSize, envelope.sampleRate))
        val second = estimateBpmOnly(OnsetEnvelope(envelope.values.copyOfRange(middle, envelope.size), envelope.hopSize, envelope.sampleRate))
        if (first == null || second == null) return 0.3
        val agree = { value: Double -> abs(value - bpm) / bpm < 0.02 }
        return when {
            agree(first) && agree(second) -> 1.0
            agree(first) || agree(second) -> 0.6
            else -> 0.0
        }
    }

    private fun estimateBpmOnly(envelope: OnsetEnvelope): Double? {
        if (envelope.size < MIN_ENVELOPE_HOPS) return null
        val rate = envelope.rate
        val minLag = max(2.0, secondsPerBeat(MAX_BPM) * rate)
        val maxLag = min(envelope.size / 2.0, secondsPerBeat(MIN_BPM) * rate)
        if (maxLag <= minLag) return null
        val autocorrelation = autocorrelation(envelope.values, maxLag.toInt() * COMB_HARMONICS)
        if (autocorrelation.isEmpty()) return null
        val coarse = bestCombLag(autocorrelation, minLag, maxLag) ?: return null
        val refined = refineLag(autocorrelation, coarse, minLag, maxLag)
        val candidates = octaveCandidates(refined, minLag, maxLag)
        val best = candidates.maxByOrNull { lag ->
            combScore(autocorrelation, lag) * perceptualWeight(bpmOfLag(lag, rate))
        } ?: return null
        return bpmOfLag(resolveHalfTempo(envelope, best, minLag), rate)
    }
}
