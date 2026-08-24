package com.diego.dj.domain

import com.diego.dj.audio.api.AudioCommand
import com.diego.dj.audio.api.AudioEngine
import com.diego.dj.audio.api.CommandReceipt
import com.diego.dj.model.DeckId
import com.diego.dj.model.StemPreset

class ApplyStemPresetUseCase(private val audioEngine: AudioEngine) {
    operator fun invoke(deck: DeckId, preset: StemPreset, commandId: Long): CommandReceipt =
        audioEngine.submit(AudioCommand.ApplyStemPreset(commandId, deck, preset))
}
