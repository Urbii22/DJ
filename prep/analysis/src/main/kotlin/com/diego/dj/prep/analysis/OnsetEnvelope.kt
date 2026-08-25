package com.diego.dj.prep.analysis

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Envolvente de novedad espectral: una muestra por hop con la energía que *aparece* respecto de la
 * ventana anterior. Es la entrada del estimador de tempo.
 *
 * [values] está en el dominio de hops; `hopSize` y `sampleRate` permiten volver a frames de fuente
 * sin ambigüedad, que es lo que se persiste en el beatgrid.
 */
internal class OnsetEnvelope(
    val values: FloatArray,
    val hopSize: Int,
    val sampleRate: Int,
) {
    /** Hops por segundo. */
    val rate: Double get() = sampleRate.toDouble() / hopSize

    val size: Int get() = values.size

    fun frameOfHop(hop: Double): Long = (hop * hopSize).toLong().coerceAtLeast(0L)

    /** Valor interpolado linealmente; fuera de rango devuelve 0 para no inventar energía. */
    fun interpolatedAt(position: Double): Float {
        if (position < 0.0 || position > values.size - 1.0) return 0f
        val index = position.toInt()
        val fraction = (position - index).toFloat()
        val next = if (index + 1 < values.size) values[index + 1] else values[index]
        return values[index] * (1f - fraction) + next * fraction
    }
}

/**
 * Acumula muestras mono y produce la envolvente por flujo espectral rectificado.
 *
 * Todo el trabajo usa buffers preasignados: el coste por hop es una FFT de [windowSize] puntos y
 * una pasada por los bins. Fuera del path realtime, pero acotado igualmente.
 */
internal class SpectralFluxEnvelopeBuilder(
    private val sampleRate: Int,
    private val windowSize: Int = DEFAULT_WINDOW,
    private val hopSize: Int = DEFAULT_HOP,
    maxSeconds: Int = MAX_ANALYSIS_SECONDS,
) {
    init {
        require(sampleRate > 0) { "Envelope sample rate must be positive" }
        require(windowSize > 0 && windowSize and (windowSize - 1) == 0) { "Window must be a power of two" }
        require(hopSize in 1..windowSize) { "Hop must fit inside the window" }
    }

    private val maxHops: Int = (maxSeconds.toLong() * sampleRate / hopSize).toInt().coerceAtLeast(1)
    private val fft = RealFft(windowSize)
    private val window = FloatArray(windowSize) { index ->
        // Hann: evita que el flujo dispare en cada límite de ventana.
        (0.5 - 0.5 * cos(2.0 * PI * index / (windowSize - 1))).toFloat()
    }
    private val ring = FloatArray(windowSize)
    private var ringFill = 0
    private var samplesUntilNextHop = 0
    private val frame = FloatArray(windowSize)
    private val magnitudes = FloatArray(windowSize / 2 + 1)
    private val previousMagnitudes = FloatArray(windowSize / 2 + 1)
    private var hasPreviousFrame = false
    private var flux = FloatArray(INITIAL_CAPACITY)
    private var fluxSize = 0
    private var truncated = false

    val isFull: Boolean get() = truncated

    fun accept(samples: FloatArray, count: Int) {
        if (truncated) return
        var index = 0
        while (index < count) {
            ring[ringFill % windowSize] = samples[index]
            ringFill++
            index++
            if (ringFill < windowSize) continue
            samplesUntilNextHop--
            if (samplesUntilNextHop > 0) continue
            samplesUntilNextHop = hopSize
            emitHop()
            if (truncated) return
        }
    }

    fun build(): OnsetEnvelope = OnsetEnvelope(
        values = normalized(flux.copyOf(fluxSize)),
        hopSize = hopSize,
        sampleRate = sampleRate,
    )

    private fun emitHop() {
        val start = ringFill - windowSize
        for (i in 0 until windowSize) {
            frame[i] = ring[(start + i) % windowSize] * window[i]
        }
        fft.magnitudes(frame, magnitudes)
        if (hasPreviousFrame) {
            var sum = 0.0
            for (bin in magnitudes.indices) {
                // Compresión logarítmica: un cambio de 1 dB pesa igual en pasajes fuertes y suaves,
                // de modo que la envolvente no la domina el estribillo más alto del tema.
                val current = ln(1.0 + COMPRESSION * magnitudes[bin])
                val previous = ln(1.0 + COMPRESSION * previousMagnitudes[bin])
                val difference = current - previous
                if (difference > 0.0) sum += difference
            }
            append(sum.toFloat())
        }
        magnitudes.copyInto(previousMagnitudes)
        hasPreviousFrame = true
    }

    private fun append(value: Float) {
        if (fluxSize == maxHops) {
            truncated = true
            return
        }
        if (fluxSize == flux.size) {
            flux = flux.copyOf((flux.size * 2).coerceAtMost(maxHops))
        }
        flux[fluxSize++] = value
    }

    /**
     * Resta la media móvil y rectifica: deja picos de onset comparables entre secciones con
     * densidad distinta, que es lo que el autocorrelador necesita.
     */
    private fun normalized(raw: FloatArray): FloatArray {
        if (raw.isEmpty()) return raw
        val windowHops = max(1, (rateOf(sampleRate, hopSize) * MOVING_AVERAGE_SECONDS).toInt())
        val result = FloatArray(raw.size)
        var runningSum = 0.0
        var count = 0
        // Media móvil centrada mediante suma acumulada, sin asignar por muestra.
        val prefix = DoubleArray(raw.size + 1)
        for (i in raw.indices) prefix[i + 1] = prefix[i] + raw[i]
        for (i in raw.indices) {
            val from = max(0, i - windowHops)
            val to = kotlin.math.min(raw.size, i + windowHops + 1)
            val mean = (prefix[to] - prefix[from]) / (to - from)
            val value = raw[i] - mean
            result[i] = if (value > 0f) value.toFloat() else 0f
            runningSum += result[i].toDouble() * result[i]
            count++
        }
        val rms = sqrt(runningSum / max(1, count)).toFloat()
        if (rms > 0f) {
            for (i in result.indices) result[i] = result[i] / rms
        }
        return result
    }

    companion object {
        const val DEFAULT_WINDOW: Int = 1024
        const val DEFAULT_HOP: Int = 256
        const val MAX_ANALYSIS_SECONDS: Int = 900
        private const val INITIAL_CAPACITY = 4096
        private const val COMPRESSION = 1000.0
        private const val MOVING_AVERAGE_SECONDS = 0.4

        private fun rateOf(sampleRate: Int, hopSize: Int): Double = sampleRate.toDouble() / hopSize
    }
}

/**
 * FFT real radix-2 con tablas precalculadas. Se usa solo en análisis, nunca en el callback de
 * audio, pero mantiene el mismo estilo: sin asignaciones por invocación.
 */
internal class RealFft(private val size: Int) {
    private val real = FloatArray(size)
    private val imaginary = FloatArray(size)
    private val cosTable = FloatArray(size / 2) { cos(2.0 * PI * it / size).toFloat() }
    private val sinTable = FloatArray(size / 2) { sin(2.0 * PI * it / size).toFloat() }
    private val reversed = IntArray(size) { bitReverse(it, Integer.numberOfTrailingZeros(size)) }

    /** Escribe en [destination] las magnitudes de los `size/2 + 1` bins útiles de [input]. */
    fun magnitudes(input: FloatArray, destination: FloatArray) {
        for (i in 0 until size) {
            real[i] = input[reversed[i]]
            imaginary[i] = 0f
        }
        var span = 2
        while (span <= size) {
            val half = span / 2
            val step = size / span
            var start = 0
            while (start < size) {
                var k = 0
                for (offset in start until start + half) {
                    val cosine = cosTable[k]
                    val sine = -sinTable[k]
                    val pair = offset + half
                    val realPart = real[pair] * cosine - imaginary[pair] * sine
                    val imaginaryPart = real[pair] * sine + imaginary[pair] * cosine
                    real[pair] = real[offset] - realPart
                    imaginary[pair] = imaginary[offset] - imaginaryPart
                    real[offset] += realPart
                    imaginary[offset] += imaginaryPart
                    k += step
                }
                start += span
            }
            span *= 2
        }
        for (bin in destination.indices) {
            destination[bin] = sqrt(real[bin] * real[bin] + imaginary[bin] * imaginary[bin])
        }
    }

    private fun bitReverse(value: Int, bits: Int): Int {
        var result = 0
        var input = value
        repeat(bits) {
            result = (result shl 1) or (input and 1)
            input = input shr 1
        }
        return result
    }
}
