package com.diego.dj.prep.analysis

import com.diego.dj.common.DjError
import com.diego.dj.common.DjErrorException
import com.diego.dj.prep.api.MonoPcmSource
import com.diego.dj.prep.api.TempoAnalyzer
import com.diego.dj.prep.api.TempoEstimate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/**
 * Detector de tempo constante por flujo espectral + autocorrelación.
 *
 * Consume la fuente en bloques acotados, no la carga entera en memoria y respeta la cancelación
 * de la corrutina en cada bloque, como exige el contrato de PREP.
 */
class SpectralFluxTempoAnalyzer(
    override val analysisVersion: Int = ANALYSIS_VERSION,
    private val blockSize: Int = DEFAULT_BLOCK_SIZE,
) : TempoAnalyzer {

    override suspend fun analyze(source: MonoPcmSource): Result<TempoEstimate> = try {
        source.use { pcm ->
            val builder = SpectralFluxEnvelopeBuilder(pcm.sampleRate)
            val block = FloatArray(blockSize)
            while (true) {
                currentCoroutineContext().ensureActive()
                val read = pcm.read(block)
                if (read <= 0) break
                builder.accept(block, read)
                if (builder.isFull) break
            }
            val envelope = builder.build()
            val result = TempoEstimator.estimate(envelope)
                ?: return@use Result.failure(DjErrorException(DjError.UnsupportedFormat))
            Result.success(
                TempoEstimate(
                    bpm = result.bpm,
                    firstBeatFrame = result.firstBeatFrame,
                    sampleRate = pcm.sampleRate,
                    confidence = result.confidence,
                    analysisVersion = analysisVersion,
                    alternatives = result.alternatives,
                ),
            )
        }
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (cause: DjErrorException) {
        Result.failure(cause)
    } catch (cause: Throwable) {
        Result.failure(DjErrorException(DjError.Unexpected(cause)))
    }

    companion object {
        /**
         * Versión del algoritmo de tempo. Subirla invalida los análisis guardados: quedan
         * OUTDATED y se recalculan, nunca se borran en silencio.
         */
        const val ANALYSIS_VERSION: Int = 1
        const val DEFAULT_BLOCK_SIZE: Int = 8192
    }
}
