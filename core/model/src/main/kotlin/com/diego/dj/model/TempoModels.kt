package com.diego.dj.model

import java.util.Locale
import kotlin.math.floor
import kotlin.math.roundToLong

/**
 * Beatgrid de tempo constante expresado en frames de la fuente. Cambiar el sample rate de salida
 * no reescribe estos valores: [sampleRate] es siempre el de la fuente analizada.
 *
 * [firstBeatFrame] está normalizado a `[0, framesPerBeat)`, de modo que dos grids con el mismo
 * tempo y la misma fase son iguales aunque se hayan construido desde beats distintos.
 */
data class Beatgrid(
    val bpm: Double,
    val firstBeatFrame: SourceFrame,
    val sampleRate: Int,
    val confidence: Float,
    val beatsPerBar: Int = DEFAULT_BEATS_PER_BAR,
    val origin: BeatgridOrigin = BeatgridOrigin.ANALYSIS,
) {
    init {
        require(bpm.isFinite() && bpm in MIN_BPM..MAX_BPM) { "BPM out of the supported range" }
        require(sampleRate > 0) { "Beatgrid sample rate must be positive" }
        require(confidence in 0f..1f) { "Beatgrid confidence must be normalized" }
        require(beatsPerBar > 0) { "Beats per bar must be positive" }
        require(firstBeatFrame.value < beatPeriodFrames(bpm, sampleRate)) {
            "First beat must be normalized into the first beat interval"
        }
    }

    /** Duración de un beat en frames de la fuente. Fraccional a propósito: no se redondea el reloj. */
    val framesPerBeat: Double get() = SECONDS_PER_MINUTE / bpm * sampleRate

    val confidenceLevel: TempoConfidence get() = TempoConfidence.of(confidence)

    /** Un grid poco fiable se muestra, pero no habilita sync automático. */
    val allowsAutomaticSync: Boolean
        get() = origin == BeatgridOrigin.MANUAL || confidenceLevel != TempoConfidence.LOW

    /**
     * Índice de beat (puede ser negativo antes del primer beat) para una posición de fuente.
     * Los frames de beat son enteros redondeados: se tolera medio frame para que el frame
     * devuelto por [frameOfBeat] recupere siempre su propio índice.
     */
    fun beatIndexAt(frame: SourceFrame): Long =
        floor((frame.value - firstBeatFrame.value + 0.5) / framesPerBeat).toLong()

    /** Frame del beat [index]; los índices anteriores al origen se recortan a 0. */
    fun frameOfBeat(index: Long): SourceFrame =
        SourceFrame((firstBeatFrame.value + (index * framesPerBeat).roundToLong()).coerceAtLeast(0L))

    fun nearestBeatFrame(frame: SourceFrame): SourceFrame {
        val exact = (frame.value - firstBeatFrame.value) / framesPerBeat
        return frameOfBeat(Math.round(exact))
    }

    /** Posición dentro del compás en 0..1, útil para el indicador de fase de la UI. */
    fun phaseAt(frame: SourceFrame): Float {
        val beats = (frame.value - firstBeatFrame.value) / framesPerBeat
        val inBar = beats.mod(beatsPerBar.toDouble())
        return (inBar / beatsPerBar).toFloat()
    }

    /** Beat dentro del compás en base 1 (1..[beatsPerBar]). */
    fun beatInBarAt(frame: SourceFrame): Int =
        beatIndexAt(frame).mod(beatsPerBar.toLong()).toInt() + 1

    /** Beats contenidos en `[0, frameCount)`, para dibujar la rejilla sobre la waveform. */
    fun beatFramesUntil(frameCount: Long, limit: Int = MAX_RENDERED_BEATS): List<SourceFrame> {
        if (frameCount <= 0L) return emptyList()
        val beats = ArrayList<SourceFrame>()
        var index = 0L
        while (beats.size < limit) {
            val frame = firstBeatFrame.value + (index * framesPerBeat).roundToLong()
            if (frame >= frameCount) break
            beats += SourceFrame(frame)
            index++
        }
        return beats
    }

    /** Corrección ×2. Devuelve null si el resultado sale del rango soportado. */
    fun doubled(): Beatgrid? = withBpm(bpm * 2.0)

    /** Corrección ÷2. Devuelve null si el resultado sale del rango soportado. */
    fun halved(): Beatgrid? = withBpm(bpm / 2.0)

    /**
     * Cambia el tempo conservando la fase. Una edición manual deja de ser una estimación, así que
     * pasa a [BeatgridOrigin.MANUAL] con confianza plena.
     */
    fun withBpm(newBpm: Double): Beatgrid? {
        if (!newBpm.isFinite() || newBpm !in MIN_BPM..MAX_BPM) return null
        return copy(
            bpm = newBpm,
            firstBeatFrame = SourceFrame(firstBeatFrame.value.mod(beatPeriodFrames(newBpm, sampleRate))),
            origin = BeatgridOrigin.MANUAL,
            confidence = 1f,
        )
    }

    /** Desplaza la rejilla [deltaFrames] frames de fuente (nudge manual del downbeat). */
    fun shiftedBy(deltaFrames: Long): Beatgrid = copy(
        firstBeatFrame = SourceFrame(
            (firstBeatFrame.value + deltaFrames).mod(beatPeriodFrames(bpm, sampleRate)),
        ),
        origin = BeatgridOrigin.MANUAL,
        confidence = 1f,
    )

    /** Fija el downbeat en [frame] conservando el tempo. */
    fun withDownbeatAt(frame: SourceFrame): Beatgrid = copy(
        firstBeatFrame = SourceFrame(frame.value.mod(beatPeriodFrames(bpm, sampleRate))),
        origin = BeatgridOrigin.MANUAL,
        confidence = 1f,
    )

    companion object {
        const val MIN_BPM: Double = 40.0
        const val MAX_BPM: Double = 250.0
        const val DEFAULT_BEATS_PER_BAR: Int = 4
        const val MAX_RENDERED_BEATS: Int = 4096
        private const val SECONDS_PER_MINUTE = 60.0

        private fun beatPeriodFrames(bpm: Double, sampleRate: Int): Long =
            (SECONDS_PER_MINUTE / bpm * sampleRate).roundToLong().coerceAtLeast(1L)

        /** Constructor tolerante: normaliza la fase y rechaza tempos fuera de rango. */
        fun create(
            bpm: Double,
            firstBeatFrame: Long,
            sampleRate: Int,
            confidence: Float,
            beatsPerBar: Int = DEFAULT_BEATS_PER_BAR,
            origin: BeatgridOrigin = BeatgridOrigin.ANALYSIS,
        ): Beatgrid? {
            if (!bpm.isFinite() || bpm !in MIN_BPM..MAX_BPM) return null
            if (sampleRate <= 0 || firstBeatFrame < 0L || beatsPerBar <= 0) return null
            return Beatgrid(
                bpm = bpm,
                firstBeatFrame = SourceFrame(firstBeatFrame.mod(beatPeriodFrames(bpm, sampleRate))),
                sampleRate = sampleRate,
                confidence = confidence.coerceIn(0f, 1f),
                beatsPerBar = beatsPerBar,
                origin = origin,
            )
        }
    }
}

enum class BeatgridOrigin {
    ANALYSIS,
    MANUAL,
}

/** Bandas de confianza del análisis. LOW nunca habilita sync silencioso. */
enum class TempoConfidence {
    LOW,
    MEDIUM,
    HIGH,
    ;

    companion object {
        const val MEDIUM_THRESHOLD: Float = 0.45f
        const val HIGH_THRESHOLD: Float = 0.75f

        fun of(confidence: Float): TempoConfidence = when {
            confidence >= HIGH_THRESHOLD -> HIGH
            confidence >= MEDIUM_THRESHOLD -> MEDIUM
            else -> LOW
        }
    }
}

enum class TempoAnalysisState {
    NOT_ANALYZED,
    RUNNING,
    READY,

    /** El audio o la versión de análisis cambiaron: el grid sigue guardado pero no es válido. */
    OUTDATED,
    FAILED,
}

/**
 * Análisis de tempo persistido de una pista. `sourceHash + analysisVersion` decide si sigue siendo
 * válido; un reanálisis con versión nueva marca OUTDATED sin borrar el grid anterior.
 */
data class TrackTempo(
    val trackId: TrackId,
    val state: TempoAnalysisState,
    val beatgrid: Beatgrid?,
    val sourceHash: String?,
    val analysisVersion: Int,
    val gridVersion: Int,
    val analyzedAtMs: Long,
    val updatedAtMs: Long,
) {
    init {
        require(analysisVersion >= 0) { "Analysis version must be non-negative" }
        require(gridVersion >= 0) { "Grid version must be non-negative" }
        require(state != TempoAnalysisState.READY || beatgrid != null) {
            "A READY tempo analysis requires a beatgrid"
        }
    }

    val isUsable: Boolean get() = state == TempoAnalysisState.READY && beatgrid != null

    /** El BPM que la UI puede mostrar; null mientras el análisis no sea utilizable. */
    val displayBpm: Double? get() = beatgrid?.bpm?.takeIf { isUsable }

    /** Devuelve el análisis marcado OUTDATED si el contenido o la versión ya no coinciden. */
    fun validatedAgainst(sourceHash: String?, analysisVersion: Int, nowMs: Long): TrackTempo {
        val matches = this.analysisVersion == analysisVersion &&
            (sourceHash == null || this.sourceHash == null || this.sourceHash == sourceHash)
        return when {
            matches -> this
            state == TempoAnalysisState.OUTDATED -> this
            else -> copy(state = TempoAnalysisState.OUTDATED, updatedAtMs = nowMs)
        }
    }

    companion object {
        fun notAnalyzed(
            trackId: TrackId,
            sourceHash: String?,
            analysisVersion: Int,
            nowMs: Long,
        ): TrackTempo = TrackTempo(
            trackId = trackId,
            state = TempoAnalysisState.NOT_ANALYZED,
            beatgrid = null,
            sourceHash = sourceHash,
            analysisVersion = analysisVersion,
            gridVersion = 0,
            analyzedAtMs = 0L,
            updatedAtMs = nowMs,
        )
    }
}

/** Formato único de BPM en toda la UI: un decimal, o guion cuando no hay análisis usable. */
fun formatBpm(bpm: Double?): String =
    if (bpm == null || !bpm.isFinite()) "—" else String.format(Locale.US, "%.1f", bpm)
