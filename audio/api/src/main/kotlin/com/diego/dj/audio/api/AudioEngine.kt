package com.diego.dj.audio.api

import com.diego.dj.common.DjError
import com.diego.dj.model.DeckId
import com.diego.dj.model.Stem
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

    /**
     * Set de cuatro stems sample-locked generados fuera del dispositivo. Los cuatro tokens deben
     * resolver a fuentes seekables con el mismo sample rate; el engine valida la alineación de
     * frame count antes de aceptar la carga.
     */
    data class Stems(
        override val trackId: TrackId,
        val mediaTokens: Map<Stem, String>,
        val sourceSampleRate: Int?,
    ) : EngineSource {
        init {
            require(mediaTokens.keys == Stem.entries.toSet()) {
                "A stems source requires exactly one token per stem"
            }
        }
    }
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

/**
 * Parámetros continuos coalescibles. [CROSS_FADER] recibe posición normalizada 0..1; el resto
 * recibe ganancia lineal (0 = kill/silencio, 1 = unidad) acotada por el engine.
 */
enum class ContinuousParameter {
    CROSS_FADER,
    DECK_A_GAIN,
    DECK_A_EQ_LOW,
    DECK_A_EQ_MID,
    DECK_A_EQ_HIGH,
    DECK_B_GAIN,
    DECK_B_EQ_LOW,
    DECK_B_EQ_MID,
    DECK_B_EQ_HIGH,
    DECK_A_STEM_VOCALS,
    DECK_A_STEM_DRUMS,
    DECK_A_STEM_BASS,
    DECK_A_STEM_OTHER,
    DECK_B_STEM_VOCALS,
    DECK_B_STEM_DRUMS,
    DECK_B_STEM_BASS,
    DECK_B_STEM_OTHER,
}

/** Parámetro de ganancia (lineal 0..1) para un stem concreto de un deck. */
fun stemGainParameter(deck: DeckId, stem: Stem): ContinuousParameter = when (deck) {
    DeckId.A -> when (stem) {
        Stem.VOCALS -> ContinuousParameter.DECK_A_STEM_VOCALS
        Stem.DRUMS -> ContinuousParameter.DECK_A_STEM_DRUMS
        Stem.BASS -> ContinuousParameter.DECK_A_STEM_BASS
        Stem.OTHER -> ContinuousParameter.DECK_A_STEM_OTHER
    }
    DeckId.B -> when (stem) {
        Stem.VOCALS -> ContinuousParameter.DECK_B_STEM_VOCALS
        Stem.DRUMS -> ContinuousParameter.DECK_B_STEM_DRUMS
        Stem.BASS -> ContinuousParameter.DECK_B_STEM_BASS
        Stem.OTHER -> ContinuousParameter.DECK_B_STEM_OTHER
    }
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
    /** true si la fuente activa es un set de cuatro stems; los presets y ganancias por stem suenan. */
    val hasStems: Boolean = false,
    /** Ganancia objetivo confirmada por el engine para cada stem (lineal 0..1). */
    val stemGains: Map<Stem, Float> = DEFAULT_STEM_GAINS,
) {
    companion object {
        val DEFAULT_STEM_GAINS: Map<Stem, Float> = Stem.entries.associateWith { 1f }
    }
}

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
