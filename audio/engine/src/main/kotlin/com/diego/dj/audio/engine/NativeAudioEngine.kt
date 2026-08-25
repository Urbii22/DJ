package com.diego.dj.audio.engine

import com.diego.dj.audio.api.AudioCapabilities
import com.diego.dj.audio.api.AudioCommand
import com.diego.dj.audio.api.AudioEngine
import com.diego.dj.audio.api.CommandReceipt
import com.diego.dj.audio.api.ContinuousParameter
import com.diego.dj.audio.api.DeckLoadState
import com.diego.dj.audio.api.DeckSnapshot
import com.diego.dj.audio.api.EngineEvent
import com.diego.dj.audio.api.EngineSnapshot
import com.diego.dj.audio.api.EngineSource
import com.diego.dj.audio.api.PreparedLoad
import com.diego.dj.common.DjError
import com.diego.dj.common.DjErrorException
import com.diego.dj.model.DeckId
import com.diego.dj.model.SourceFrame
import com.diego.dj.model.Stem
import com.diego.dj.model.StemPreset
import com.diego.dj.model.TrackId
import com.diego.dj.model.WaveformData
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Android adapter for the native engine. The resolver is supplied by :app so this module does
 * not know MediaStore, SAF or URI policy.
 */
class NativeAudioEngine(
    private val resolveMedia: suspend (String) -> Result<NativeMediaDescriptor>,
) : AudioEngine {
    private val handle = NativeAudioBridge.nativeCreate()
    private val closed = AtomicBoolean(false)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val snapshotState = MutableStateFlow(EngineSnapshot())
    private val eventState = MutableSharedFlow<EngineEvent>(extraBufferCapacity = 32)
    private val capabilityState = MutableStateFlow(AudioCapabilities(hasOutput = handle != 0L))
    private val snapshotBuffer = directBuffer(SNAPSHOT_BYTES)
    private val waveformBuffers = arrayOf(directBuffer(WAVEFORM_BYTES), directBuffer(WAVEFORM_BYTES))
    private val waveformCaches = arrayOf(WaveformCache(), WaveformCache())
    private var nextRequestId = 1L
    private var pollJob: Job? = null

    init {
        if (handle != 0L) {
            pollJob = scope.launch {
                while (isActive && !closed.get()) {
                    try {
                        refreshSnapshot()
                    } catch (error: Throwable) {
                        if (error is CancellationException) throw error
                        // Keep the last confirmed snapshot. A malformed native response must
                        // not terminate the polling coroutine or invent a UI state.
                    }
                    delay(SNAPSHOT_PERIOD_MS)
                }
            }
        }
    }

    override val snapshots: StateFlow<EngineSnapshot> = snapshotState
    override val events: Flow<EngineEvent> = eventState
    override val capabilities: StateFlow<AudioCapabilities> = capabilityState

    override suspend fun prepare(deck: DeckId, source: EngineSource): Result<PreparedLoad> {
        if (closed.get() || handle == 0L) return Result.failure(DjErrorException(DjError.EngineUnavailable))
        return when (source) {
            is EngineSource.Original -> prepareOriginal(deck, source)
            is EngineSource.Stems -> prepareStems(deck, source)
        }
    }

    private suspend fun prepareOriginal(deck: DeckId, source: EngineSource.Original): Result<PreparedLoad> {
        val descriptor = resolveMedia(source.mediaToken).getOrElse { return Result.failure(it) }
        try {
            if (!descriptor.seekable) return Result.failure(DjErrorException(DjError.NonSeekableSource))
            val status = NativeAudioBridge.nativePrepareOriginal(
                handle = handle,
                deck = deck.index,
                fd = descriptor.fileDescriptor.fd,
                offset = descriptor.offset,
                length = descriptor.length,
                source = sourceWire(source.trackId, source.sourceSampleRate),
            )
            return if (status == STATUS_OK) {
                Result.success(PreparedLoad(nextRequestId++, deck, source))
            } else {
                Result.failure(DjErrorException(status.toDjError()))
            }
        } finally {
            descriptor.fileDescriptor.close()
        }
    }

    private suspend fun prepareStems(deck: DeckId, source: EngineSource.Stems): Result<PreparedLoad> {
        val descriptors = ArrayList<NativeMediaDescriptor>(Stem.entries.size)
        try {
            for (stem in Stem.entries) {
                val token = source.mediaTokens.getValue(stem)
                val descriptor = resolveMedia(token).getOrElse { return Result.failure(it) }
                descriptors.add(descriptor)
                if (!descriptor.seekable) {
                    return Result.failure(DjErrorException(DjError.NonSeekableSource))
                }
            }
            val status = NativeAudioBridge.nativePrepareStems(
                handle = handle,
                deck = deck.index,
                fds = IntArray(descriptors.size) { descriptors[it].fileDescriptor.fd },
                offsets = LongArray(descriptors.size) { descriptors[it].offset },
                lengths = LongArray(descriptors.size) { descriptors[it].length },
                source = sourceWire(source.trackId, source.sourceSampleRate),
            )
            return if (status == STATUS_OK) {
                Result.success(PreparedLoad(nextRequestId++, deck, source))
            } else {
                Result.failure(DjErrorException(status.toDjError()))
            }
        } finally {
            descriptors.forEach { runCatching { it.fileDescriptor.close() } }
        }
    }

    private fun sourceWire(trackId: TrackId, sourceSampleRate: Int?): ByteBuffer =
        directBuffer(SOURCE_BYTES).apply {
            putInt(ABI_VERSION)
            putInt(SOURCE_BYTES)
            putLong(trackId.value)
            putInt(sourceSampleRate ?: 0)
            putInt(0)
            rewind()
        }

    override fun commit(prepared: PreparedLoad): CommandReceipt {
        val status = NativeAudioBridge.nativeCommitLoad(handle, prepared.deck.index)
        return receipt(prepared.requestId, status)
    }

    override fun submit(command: AudioCommand): CommandReceipt {
        val wire = directBuffer(COMMAND_BYTES).apply {
            putInt(ABI_VERSION)
            putInt(COMMAND_BYTES)
            putInt(command.type)
            putInt(command.deck.index)
            putLong(command.commandId)
            putLong(command.sourceFrameOrZero)
            putInt(command.presetOrdinal)
            putInt(0)
            rewind()
        }
        val status = NativeAudioBridge.nativeEnqueueCommand(handle, wire)
        val result = receipt(command.commandId, status)
        if (!result.accepted) eventState.tryEmit(EngineEvent.CommandRejected(command.commandId, result.error!!))
        return result
    }

    override fun setParameter(parameter: ContinuousParameter, value: Float, sequence: Long): Boolean =
        NativeAudioBridge.nativeSetParameter(handle, parameter.id, value, sequence) == STATUS_OK

    override suspend fun close() {
        if (!closed.compareAndSet(false, true)) return
        pollJob?.cancel()
        scope.coroutineContext[Job]?.cancel()
        if (handle != 0L) NativeAudioBridge.nativeDestroy(handle)
    }

    private suspend fun refreshSnapshot() {
        snapshotBuffer.rewind()
        if (NativeAudioBridge.nativeReadSnapshot(handle, snapshotBuffer) != STATUS_OK) return
        snapshotBuffer.rewind()
        val abi = snapshotBuffer.int
        val structSize = snapshotBuffer.int
        if (abi != ABI_VERSION || structSize < SNAPSHOT_BYTES) return
        snapshotBuffer.int // output sample rate; deck rate is authoritative for source time.
        val crossfader = snapshotBuffer.float.coerceIn(0f, 1f)
        val deckA = readDeck(snapshotBuffer, DeckId.A, waveformBuffers[0])
        val deckB = readDeck(snapshotBuffer, DeckId.B, waveformBuffers[1])
        snapshotState.value = EngineSnapshot(deckA = deckA, deckB = deckB, crossfader = crossfader)
    }

    private fun readDeck(buffer: ByteBuffer, deck: DeckId, waveformBuffer: ByteBuffer): DeckSnapshot {
        val trackId = buffer.long
        val sourceFrame = buffer.long.coerceAtLeast(0L)
        val frameCount = buffer.long.coerceAtLeast(0L)
        val sampleRate = buffer.int.coerceAtLeast(0)
        val state = buffer.int
        val isPlaying = buffer.int != 0
        val hasStems = buffer.int != 0
        val presetOrdinal = buffer.int
        val stemGains = Stem.entries.associateWith { buffer.float.coerceIn(0f, 1f) }
        buffer.int // reserved
        // La forma de onda es estática una vez el deck está READY: se lee por JNI solo mientras
        // se analiza (progreso) y una última vez al completarse; después se reusa la instancia
        // cacheada para que cada snapshot no asigne listas nuevas ni cruce JNI a 30 Hz.
        val cache = waveformCaches[deck.index]
        val isReady = state == STATE_READY
        val waveform = if (trackId != 0L && sampleRate > 0 && frameCount > 0L) {
            val cached = cache.data
            if (cached != null && cache.trackId == trackId && cache.complete && isReady) {
                cached
            } else {
                readWaveform(deck.index, waveformBuffer, sampleRate, frameCount)?.also {
                    cache.trackId = trackId
                    cache.complete = isReady
                    cache.data = it
                }
            }
        } else {
            cache.data = null
            cache.complete = false
            null
        }
        return DeckSnapshot(
            deck = deck,
            trackId = trackId.takeIf { it != 0L }?.let(::TrackId),
            isPlaying = isPlaying,
            preset = StemPreset.entries.getOrElse(presetOrdinal) { StemPreset.ALL },
            sourceFrame = SourceFrame(sourceFrame.coerceAtMost(frameCount)),
            sourceFrameCount = frameCount,
            sourceSampleRate = sampleRate,
            waveform = waveform,
            loadState = when (state) {
                STATE_LOADING -> DeckLoadState.LOADING
                STATE_READY -> DeckLoadState.READY
                STATE_ERROR -> DeckLoadState.ERROR
                else -> DeckLoadState.EMPTY
            },
            hasStems = hasStems,
            stemGains = stemGains,
        )
    }

    private fun readWaveform(deckIndex: Int, buffer: ByteBuffer, sampleRate: Int, frameCount: Long): WaveformData? {
        buffer.rewind()
        if (NativeAudioBridge.nativeReadWaveform(handle, deckIndex, buffer) != STATUS_OK) return null
        buffer.rewind()
        val abi = buffer.int
        val size = buffer.int
        val actualSampleRate = buffer.int
        val count = buffer.int
        val actualFrameCount = buffer.long
        if (abi != ABI_VERSION || size < WAVEFORM_HEADER_BYTES || count !in 1..MAX_WAVEFORM_LEVELS) return null
        val values = List(count) { buffer.float.coerceIn(0f, 1f) }
        return WaveformData(
            sampleRate = actualSampleRate.takeIf { it > 0 } ?: sampleRate,
            frameCount = actualFrameCount.takeIf { it > 0L } ?: frameCount,
            levels = values,
        )
    }

    private fun receipt(commandId: Long, status: Int): CommandReceipt =
        CommandReceipt(commandId, status == STATUS_OK, status.takeIf { it != STATUS_OK }?.toDjError())

    private fun Int.toDjError(): DjError = when (this) {
        STATUS_INVALID_HANDLE -> DjError.InvalidHandle
        STATUS_INVALID_ARGUMENT -> DjError.InvalidSource
        STATUS_DECODER_FAILURE -> DjError.DecoderFailure
        STATUS_QUEUE_FULL -> DjError.QueueFull
        STATUS_UNSUPPORTED_FORMAT -> DjError.UnsupportedFormat
        STATUS_NON_SEEKABLE -> DjError.NonSeekableSource
        STATUS_ENGINE_UNAVAILABLE -> DjError.EngineUnavailable
        else -> DjError.DecoderFailure
    }

    private val DeckId.index: Int get() = if (this == DeckId.A) 0 else 1

    private val AudioCommand.deck: DeckId
        get() = when (this) {
            is AudioCommand.Play -> deck
            is AudioCommand.Pause -> deck
            is AudioCommand.Seek -> deck
            is AudioCommand.SetCue -> deck
            is AudioCommand.ApplyStemPreset -> deck
        }

    private val AudioCommand.type: Int
        get() = when (this) {
            is AudioCommand.Play -> COMMAND_PLAY
            is AudioCommand.Pause -> COMMAND_PAUSE
            is AudioCommand.Seek -> COMMAND_SEEK
            is AudioCommand.SetCue -> COMMAND_CUE
            is AudioCommand.ApplyStemPreset -> COMMAND_PRESET
        }

    private val AudioCommand.sourceFrameOrZero: Long
        get() = when (this) {
            is AudioCommand.Seek -> sourceFrame.value
            is AudioCommand.SetCue -> sourceFrame.value
            else -> 0L
        }

    private val AudioCommand.presetOrdinal: Int
        get() = (this as? AudioCommand.ApplyStemPreset)?.preset?.ordinal ?: StemPreset.ALL.ordinal

    private val ContinuousParameter.id: Int
        get() = when (this) {
            ContinuousParameter.CROSS_FADER -> 1
            ContinuousParameter.DECK_A_GAIN -> 2
            ContinuousParameter.DECK_A_EQ_LOW -> 3
            ContinuousParameter.DECK_A_EQ_MID -> 4
            ContinuousParameter.DECK_A_EQ_HIGH -> 5
            ContinuousParameter.DECK_B_GAIN -> 6
            ContinuousParameter.DECK_B_EQ_LOW -> 7
            ContinuousParameter.DECK_B_EQ_MID -> 8
            ContinuousParameter.DECK_B_EQ_HIGH -> 9
            ContinuousParameter.DECK_A_STEM_VOCALS -> 10
            ContinuousParameter.DECK_A_STEM_DRUMS -> 11
            ContinuousParameter.DECK_A_STEM_BASS -> 12
            ContinuousParameter.DECK_A_STEM_OTHER -> 13
            ContinuousParameter.DECK_B_STEM_VOCALS -> 14
            ContinuousParameter.DECK_B_STEM_DRUMS -> 15
            ContinuousParameter.DECK_B_STEM_BASS -> 16
            ContinuousParameter.DECK_B_STEM_OTHER -> 17
        }

    private fun directBuffer(size: Int): ByteBuffer = ByteBuffer.allocateDirect(size).order(ByteOrder.LITTLE_ENDIAN)

    private class WaveformCache {
        var trackId: Long = 0L
        var complete: Boolean = false
        var data: WaveformData? = null
    }

    private companion object {
        const val ABI_VERSION = 2
        const val STATUS_OK = 0
        const val STATUS_INVALID_HANDLE = 1
        const val STATUS_INVALID_ARGUMENT = 2
        const val STATUS_DECODER_FAILURE = 3
        const val STATUS_QUEUE_FULL = 4
        const val STATUS_UNSUPPORTED_FORMAT = 5
        const val STATUS_NON_SEEKABLE = 6
        const val STATUS_ENGINE_UNAVAILABLE = 7
        const val STATE_LOADING = 1
        const val STATE_READY = 2
        const val STATE_ERROR = 3
        const val COMMAND_PLAY = 1
        const val COMMAND_PAUSE = 2
        const val COMMAND_SEEK = 3
        const val COMMAND_CUE = 4
        const val COMMAND_PRESET = 5
        const val SOURCE_BYTES = 24
        const val COMMAND_BYTES = 40
        const val SNAPSHOT_BYTES = 16 + (2 * 64)
        const val WAVEFORM_HEADER_BYTES = 24
        const val MAX_WAVEFORM_LEVELS = 1024
        const val WAVEFORM_BYTES = WAVEFORM_HEADER_BYTES + (MAX_WAVEFORM_LEVELS * 4)
        const val SNAPSHOT_PERIOD_MS = 33L
    }
}
