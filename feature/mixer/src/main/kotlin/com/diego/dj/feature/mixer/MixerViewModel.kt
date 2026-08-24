package com.diego.dj.feature.mixer

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.diego.dj.audio.api.AudioCommand
import com.diego.dj.audio.api.AudioEngine
import com.diego.dj.audio.api.EngineSnapshot
import com.diego.dj.domain.ApplyStemPresetUseCase
import com.diego.dj.model.DeckId
import com.diego.dj.model.StemPreset
import com.diego.dj.model.SourceFrame
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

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

    val uiState: StateFlow<MixerUiState> = combine(audioEngine.snapshots, controlState) { snapshot, controls ->
        MixerUiState(snapshot = snapshot, controls = controls)
    }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = MixerUiState(audioEngine.snapshots.value),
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

    fun setDeckControl(deck: DeckId, control: MixerControl, value: Float) {
        controlState.update { current ->
            current.update(deck, current.deck(deck).withValue(control, value))
        }
    }
}
