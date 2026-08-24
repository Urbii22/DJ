package com.diego.dj.domain

import com.diego.dj.audio.api.AudioCapabilities
import com.diego.dj.audio.api.AudioCommand
import com.diego.dj.audio.api.AudioEngine
import com.diego.dj.audio.api.CommandReceipt
import com.diego.dj.audio.api.ContinuousParameter
import com.diego.dj.audio.api.EngineEvent
import com.diego.dj.audio.api.EngineSnapshot
import com.diego.dj.audio.api.EngineSource
import com.diego.dj.audio.api.PreparedLoad
import com.diego.dj.model.DeckId
import com.diego.dj.model.StemPreset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class ApplyStemPresetUseCaseTest {
    @Test
    fun `use case sends a typed command to the engine`() {
        val engine = RecordingAudioEngine()
        val useCase = ApplyStemPresetUseCase(engine)

        useCase(DeckId.A, StemPreset.INSTRUMENTAL, commandId = 7)

        assertEquals(AudioCommand.ApplyStemPreset(7, DeckId.A, StemPreset.INSTRUMENTAL), engine.lastCommand)
    }

    private class RecordingAudioEngine : AudioEngine {
        private val snapshot = MutableStateFlow(EngineSnapshot())
        override val snapshots = snapshot
        override val events: Flow<EngineEvent> = MutableSharedFlow()
        override val capabilities = MutableStateFlow(AudioCapabilities())
        var lastCommand: AudioCommand? = null

        override suspend fun prepare(deck: DeckId, source: EngineSource): Result<PreparedLoad> =
            Result.success(PreparedLoad(1, deck, source))

        override fun commit(prepared: PreparedLoad): CommandReceipt = CommandReceipt(prepared.requestId, true)

        override fun submit(command: AudioCommand): CommandReceipt {
            lastCommand = command
            return CommandReceipt(command.commandId, true)
        }

        override fun setParameter(parameter: ContinuousParameter, value: Float, sequence: Long): Boolean = true

        override suspend fun close() = Unit
    }
}
