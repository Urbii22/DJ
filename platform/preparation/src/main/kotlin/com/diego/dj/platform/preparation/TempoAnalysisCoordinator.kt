package com.diego.dj.platform.preparation

import com.diego.dj.common.AppDispatchers
import com.diego.dj.common.DjError
import com.diego.dj.common.DjErrorException
import com.diego.dj.database.TrackTempoStore
import com.diego.dj.media.ContentResolverMediaSourceResolver
import com.diego.dj.model.Beatgrid
import com.diego.dj.model.LibraryTrack
import com.diego.dj.model.TempoAnalysisState
import com.diego.dj.model.TrackTempo
import com.diego.dj.prep.analysis.AnalysisModule
import com.diego.dj.prep.api.TempoAnalyzer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Orquesta el análisis de BPM/beatgrid de una pista fuera del path realtime.
 *
 * Reglas que respeta:
 * - Un único análisis pesado a la vez ([mutex]); playback siempre tiene prioridad de recursos.
 * - Cancelación cooperativa: cancelar el job deja el registro en NOT_ANALYZED reanalizable,
 *   nunca un READY parcial.
 * - `sourceHash + analysisVersion` deciden la vigencia; un resultado obsoleto queda OUTDATED
 *   sin borrado destructivo.
 */
class TempoAnalysisCoordinator(
    private val tempoStore: TrackTempoStore,
    private val mediaResolver: ContentResolverMediaSourceResolver,
    private val analyzer: TempoAnalyzer = AnalysisModule.createTempoAnalyzer(),
    private val dispatchers: AppDispatchers = AppDispatchers(),
    private val nowMs: () -> Long = System::currentTimeMillis,
) {
    private val mutex = Mutex()

    /** Análisis en vuelo en este proceso; un RUNNING persistido sin job vivo es un resto de crash. */
    private val activeTrackIds = java.util.Collections.synchronizedSet(mutableSetOf<Long>())

    fun observeTempo(trackId: Long): Flow<Result<TrackTempo?>> = tempoStore.observeTempo(trackId)

    fun observeAllTempos(): Flow<Result<List<TrackTempo>>> = tempoStore.observeAllTempos()

    /**
     * Lanza en [scope] el análisis de [track] si no existe uno vigente (o siempre, con [force]).
     * El job devuelto termina sin trabajo cuando el análisis guardado sigue siendo válido.
     */
    fun analyzeIfNeeded(scope: CoroutineScope, track: LibraryTrack, force: Boolean = false): Job =
        scope.launch(dispatchers.default) {
            val existing = tempoStore.findTempo(track.id.value).getOrNull()
            val current = existing?.validatedAgainst(track.sourceHash, analyzer.analysisVersion, nowMs())
            if (current != null && current !== existing) {
                // Persistir el OUTDATED detectado para que la UI deje de mostrar el grid como vigente.
                tempoStore.upsertTempo(current)
            }
            val needsAnalysis = force || current == null || when (current.state) {
                TempoAnalysisState.READY -> false
                // Un RUNNING persistido sin job en este proceso quedó de un crash: se reanaliza.
                TempoAnalysisState.RUNNING -> track.id.value !in activeTrackIds
                else -> true
            }
            if (needsAnalysis) {
                analyze(track)
            }
        }

    /** Análisis completo de una pista; serializado con el resto de trabajos pesados. */
    suspend fun analyze(track: LibraryTrack): Result<TrackTempo> = mutex.withLock {
        if (!activeTrackIds.add(track.id.value)) {
            return Result.failure(DjErrorException(DjError.QueueFull))
        }
        try {
            analyzeLocked(track)
        } finally {
            activeTrackIds.remove(track.id.value)
        }
    }

    private suspend fun analyzeLocked(track: LibraryTrack): Result<TrackTempo> {
        val startedAt = nowMs()
        val previous = tempoStore.findTempo(track.id.value).getOrNull()
        val running = (previous ?: TrackTempo.notAnalyzed(
            trackId = track.id,
            sourceHash = track.sourceHash,
            analysisVersion = analyzer.analysisVersion,
            nowMs = startedAt,
        )).copy(state = TempoAnalysisState.RUNNING, updatedAtMs = startedAt)
        tempoStore.upsertTempo(running).getOrElse { return Result.failure(it) }

        val estimate = try {
            withContext(dispatchers.default) {
                val resolved = mediaResolver.resolve(track.uri)
                    .getOrElse { return@withContext Result.failure(it) }
                resolved.fileDescriptor.use { descriptor ->
                    AnalysisModule.openPcmSource(
                        fileDescriptor = descriptor.fileDescriptor,
                        offset = resolved.offset,
                        length = resolved.length,
                    ).getOrElse { return@withContext Result.failure(it) }
                        .let { source -> analyzer.analyze(source) }
                }
            }
        } catch (cancellation: CancellationException) {
            // Checkpoint recuperable: cancelar deja NOT_ANALYZED, reanalizable, nunca READY parcial.
            rollbackAfterCancellation(running)
            throw cancellation
        }

        val finishedAt = nowMs()
        return estimate.fold(
            onSuccess = { tempo ->
                val beatgrid = tempo.toBeatgrid()
                val next = if (beatgrid == null) {
                    running.copy(
                        state = TempoAnalysisState.FAILED,
                        analyzedAtMs = finishedAt,
                        updatedAtMs = finishedAt,
                    )
                } else {
                    running.copy(
                        state = TempoAnalysisState.READY,
                        beatgrid = beatgrid,
                        sourceHash = track.sourceHash,
                        analysisVersion = tempo.analysisVersion,
                        gridVersion = running.gridVersion + 1,
                        analyzedAtMs = finishedAt,
                        updatedAtMs = finishedAt,
                    )
                }
                tempoStore.upsertTempo(next).map { next }
            },
            onFailure = { cause ->
                tempoStore.upsertTempo(
                    running.copy(
                        state = TempoAnalysisState.FAILED,
                        analyzedAtMs = finishedAt,
                        updatedAtMs = finishedAt,
                    ),
                )
                Result.failure(if (cause is DjErrorException) cause else DjErrorException(DjError.Unexpected(cause)))
            },
        )
    }

    /**
     * Persiste un beatgrid editado a mano (tap, ×2/÷2, shift, downbeat). Sube `gridVersion` para
     * invalidar de forma explícita cualquier referencia derivada del grid anterior.
     */
    suspend fun saveManualGrid(track: LibraryTrack, beatgrid: Beatgrid): Result<TrackTempo> {
        val now = nowMs()
        val previous = tempoStore.findTempo(track.id.value).getOrNull()
        val next = TrackTempo(
            trackId = track.id,
            state = TempoAnalysisState.READY,
            beatgrid = beatgrid,
            sourceHash = track.sourceHash,
            analysisVersion = previous?.analysisVersion ?: analyzer.analysisVersion,
            gridVersion = (previous?.gridVersion ?: 0) + 1,
            analyzedAtMs = previous?.analyzedAtMs ?: now,
            updatedAtMs = now,
        )
        return tempoStore.upsertTempo(next).map { next }
    }

    private suspend fun rollbackAfterCancellation(running: TrackTempo) {
        withContext(NonCancellable) {
            tempoStore.upsertTempo(
                running.copy(state = TempoAnalysisState.NOT_ANALYZED, updatedAtMs = nowMs()),
            )
        }
    }
}
