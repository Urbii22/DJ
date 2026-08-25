package com.diego.dj.prep.api

import com.diego.dj.model.Beatgrid
import com.diego.dj.model.BeatgridOrigin

/**
 * Fuente PCM mono para análisis. Es pull-based y suspendible: el analizador no crea hilos ni
 * decide de dónde salen las muestras, y la cancelación de la corrutina detiene la lectura.
 *
 * Vive fuera del path realtime: nadie llama a esto desde el callback de audio.
 */
interface MonoPcmSource : AutoCloseable {
    /** Sample rate de la fuente. Las posiciones devueltas por el análisis son de este dominio. */
    val sampleRate: Int

    /** Frames totales si se conocen; 0 cuando el contenedor no los declara. */
    val estimatedFrameCount: Long

    /**
     * Rellena [destination] con muestras mono normalizadas a `-1..1`.
     * Devuelve el número de muestras escritas, o -1 en fin de fuente.
     */
    suspend fun read(destination: FloatArray): Int
}

/** Resultado del detector antes de convertirse en beatgrid persistible. */
data class TempoEstimate(
    val bpm: Double,
    /** Primer beat detectado, en frames de la fuente. */
    val firstBeatFrame: Long,
    val sampleRate: Int,
    val confidence: Float,
    val analysisVersion: Int,
    /** Tempos alternativos evaluados, del mejor al peor. Alimentan la corrección ×2/÷2 de la UI. */
    val alternatives: List<Double> = emptyList(),
) {
    init {
        require(sampleRate > 0) { "Tempo estimate sample rate must be positive" }
        require(firstBeatFrame >= 0L) { "First beat frame must be non-negative" }
    }

    fun toBeatgrid(): Beatgrid? = Beatgrid.create(
        bpm = bpm,
        firstBeatFrame = firstBeatFrame,
        sampleRate = sampleRate,
        confidence = confidence,
        origin = BeatgridOrigin.ANALYSIS,
    )
}

/**
 * Detector de tempo constante. La implementación concreta vive en `:prep:analysis`; features y
 * dominio solo conocen este contrato.
 */
interface TempoAnalyzer {
    /**
     * Versión del algoritmo. Junto al `sourceHash` decide si un análisis guardado sigue vigente;
     * subirla marca los análisis previos como OUTDATED sin borrarlos.
     */
    val analysisVersion: Int

    suspend fun analyze(source: MonoPcmSource): Result<TempoEstimate>
}
