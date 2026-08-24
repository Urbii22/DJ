package com.diego.dj.audio.api

import com.diego.dj.common.DjError
import com.diego.dj.model.DeckId
import com.diego.dj.model.StemPreset
import com.diego.dj.model.SourceFrame
import com.diego.dj.model.TrackId
import com.diego.dj.model.WaveformData
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

sealed interface EngineSource {
    val trackId: TrackId

    data class Original(
        override val trackId: TrackId,
        val mediaToken: String,
        val sourceSampleRate: Int?,
    ) : EngineSource
}

sealed interface AudioCommand {
    val commandId: Long

    data class Play(override val commandId: Long, val deck: DeckId) : AudioCommand
    data class Pause(override val commandId: Long, val deck: DeckId) : AudioCommand
    data class Seek(
        override val commandId: Long,
        val deck: DeckId,
        val sourceFrame: SourceFrame,
    ) : AudioCommand
    data class SetCue(
        override val commandId: Long,
        val deck: DeckId,
        val sourceFrame: SourceFrame,
    ) : AudioCommand
    data class ApplyStemPreset(
        override val commandId: Long,
        val deck: DeckId,
        val preset: StemPreset,
    ) : AudioCommand
}

enum class ContinuousParameter {
    CROSS_FADER,
}

enum class DeckLoadState {
    EMPTY,
    LOADING,
    READY,
    ERROR,
}

data class CommandReceipt(
    val commandId: Long,
    val accepted: Boolean,
    val error: DjError? = null,
)

data class PreparedLoad(val requestId: Long, val deck: DeckId, val source: EngineSource)

data class DeckSnapshot(
    val deck: DeckId,
    val trackId: TrackId? = null,
    val isPlaying: Boolean = false,
    val preset: StemPreset = StemPreset.ALL,
    val sourceFrame: SourceFrame = SourceFrame(0L),
    val sourceFrameCount: Long = 0L,
    val sourceSampleRate: Int = 0,
    val waveform: WaveformData? = null,
    val loadState: DeckLoadState = DeckLoadState.EMPTY,
)

data class EngineSnapshot(
    val deckA: DeckSnapshot = DeckSnapshot(DeckId.A),
    val deckB: DeckSnapshot = DeckSnapshot(DeckId.B),
    val crossfader: Float = 0.5f,
) {
    fun deck(id: DeckId): DeckSnapshot = if (id == DeckId.A) deckA else deckB

    fun updateDeck(updated: DeckSnapshot): EngineSnapshot =
        if (updated.deck == DeckId.A) copy(deckA = updated) else copy(deckB = updated)
}

data class AudioCapabilities(
    val hasOutput: Boolean = false,
    val supportsPfl: Boolean = false,
    val supportsUsbMultichannel: Boolean = false,
)

sealed interface EngineEvent {
    data class CommandRejected(val commandId: Long, val error: DjError) : EngineEvent
}

interface AudioEngine {
    val snapshots: StateFlow<EngineSnapshot>
    val events: Flow<EngineEvent>
    val capabilities: StateFlow<AudioCapabilities>

    suspend fun prepare(deck: DeckId, source: EngineSource): Result<PreparedLoad>
    fun commit(prepared: PreparedLoad): CommandReceipt
    fun submit(command: AudioCommand): CommandReceipt
    fun setParameter(parameter: ContinuousParameter, value: Float, sequence: Long): Boolean
    suspend fun close()
}
