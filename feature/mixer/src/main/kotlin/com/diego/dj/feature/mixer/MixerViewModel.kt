package com.diego.dj.feature.mixer

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.diego.dj.audio.api.AudioCommand
import com.diego.dj.audio.api.AudioEngine
import com.diego.dj.audio.api.EngineSnapshot
import com.diego.dj.audio.api.stemGainParameter
import com.diego.dj.domain.ApplyStemPresetUseCase
import com.diego.dj.model.DeckId
import com.diego.dj.model.Stem
import com.diego.dj.model.StemPreset
import com.diego.dj.model.SourceFrame
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

/**
 * Proyección estructural del snapshot: idéntica salvo la posición de reproducción, que se pone
 * a cero para que `distinctUntilChanged` no reemita a 30 Hz mientras suena una pista.
 */
internal fun EngineSnapshot.withoutPlaybackPosition(): EngineSnapshot = copy(
    deckA = deckA.copy(sourceFrame = SourceFrame(0L)),
    deckB = deckB.copy(sourceFrame = SourceFrame(0L)),
)

data class MixerUiState(
    val snapshot: EngineSnapshot,
    val controls: MixerControlState = MixerControlState(),
) {
    val hasTrackA: Boolean get() = snapshot.deckA.trackId != null
    val hasTrackB: Boolean get() = snapshot.deckB.trackId != null
}

class MixerViewModel(private val audioEngine: AudioEngine) : ViewModel() {
    private val applyPreset = ApplyStemPresetUseCase(audioEngine)
    private val controlState = MutableStateFlow(MixerControlState())
    private var nextCommandId = 1L

    /**
     * Snapshot crudo del engine (~30 Hz). Lo consumen la barra de posición y los contadores de
     * tiempo, que lo leen fuera de composición para no recomponer la pantalla en cada tick.
     */
    val positions: StateFlow<EngineSnapshot> = audioEngine.snapshots

    /**
     * Estado estructural de la UI: igual que el snapshot pero con la posición de reproducción
     * puesta a cero y deduplicado, de modo que solo emite cuando cambia algo que de verdad
     * requiere recomponer (carga, play/pause, crossfader, controles...).
     */
    val uiState: StateFlow<MixerUiState> = combine(
        audioEngine.snapshots.map(EngineSnapshot::withoutPlaybackPosition).distinctUntilChanged(),
        controlState,
    ) { snapshot, controls ->
        MixerUiState(snapshot = snapshot, controls = controls)
    }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = MixerUiState(audioEngine.snapshots.value.withoutPlaybackPosition()),
        )

    fun playPause(deck: DeckId) {
        val snapshot = uiState.value.snapshot.deck(deck)
        val command = if (snapshot.isPlaying) {
            AudioCommand.Pause(nextCommandId++, deck)
        } else {
            AudioCommand.Play(nextCommandId++, deck)
        }
        audioEngine.submit(command)
    }

    fun applyPreset(deck: DeckId, preset: StemPreset) {
        applyPreset(deck, preset, nextCommandId++)
    }

    /** Ganancia lineal 0..1 de un stem concreto; 0 silencia la capa sin tocar las demás. */
    fun setStemGain(deck: DeckId, stem: Stem, value: Float) {
        audioEngine.setParameter(
            parameter = stemGainParameter(deck, stem),
            value = value.coerceIn(0f, 1f),
            sequence = nextCommandId++,
        )
    }

    fun toggleStem(deck: DeckId, stem: Stem) {
        val gains = uiState.value.snapshot.deck(deck).stemGains
        val active = (gains[stem] ?: 1f) > 0f
        setStemGain(deck, stem, if (active) 0f else 1f)
    }

    fun seek(deck: DeckId, sourceFrame: SourceFrame) {
        audioEngine.submit(AudioCommand.Seek(nextCommandId++, deck, sourceFrame))
    }

    fun cue(deck: DeckId) {
        audioEngine.submit(AudioCommand.SetCue(nextCommandId++, deck, SourceFrame(0L)))
    }

    fun setCrossfader(value: Float) {
        audioEngine.setParameter(
            parameter = com.diego.dj.audio.api.ContinuousParameter.CROSS_FADER,
            value = value,
            sequence = nextCommandId++,
        )
    }

    /** Devuelve EQ y trim de ambos decks a su valor neutro (0 dB, sin kill). */
    fun resetDeckControls() {
        listOf(DeckId.A, DeckId.B).forEach { deck ->
            MixerControl.entries.forEach { control ->
                setDeckControl(deck, control, NEUTRAL_CONTROL_VALUE)
            }
        }
    }

    fun setDeckControl(deck: DeckId, control: MixerControl, value: Float) {
        controlState.update { current ->
            current.update(deck, current.deck(deck).withValue(control, value))
        }
        audioEngine.setParameter(
            parameter = control.continuousParameter(deck),
            value = control.toLinearGain(value),
            sequence = nextCommandId++,
        )
    }
}
