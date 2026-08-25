package com.diego.dj.prep.analysis

import com.diego.dj.prep.api.MonoPcmSource
import com.diego.dj.prep.api.TempoAnalyzer
import java.io.FileDescriptor

/** Analysis implementations are deliberately outside the realtime audio path. */
object AnalysisModule {
    /** Detector de tempo por defecto. La versión del algoritmo viaja con el resultado. */
    fun createTempoAnalyzer(): TempoAnalyzer = SpectralFluxTempoAnalyzer()

    /**
     * Fuente mono para análisis a partir de un descriptor ya abierto por la capa de plataforma.
     * El descriptor debe seguir válido hasta que el análisis termine.
     */
    fun openPcmSource(
        fileDescriptor: FileDescriptor,
        offset: Long,
        length: Long,
    ): Result<MonoPcmSource> = MediaCodecMonoPcmSource.open(fileDescriptor, offset, length)
}
