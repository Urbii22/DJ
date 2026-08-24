package com.diego.dj.feature.mixer

import com.diego.dj.model.DeckId

enum class MixerControl {
    LOW,
    MID,
    HIGH,
    GAIN,
}

data class DeckControlState(
    val low: Float = NEUTRAL_CONTROL_VALUE,
    val mid: Float = NEUTRAL_CONTROL_VALUE,
    val high: Float = NEUTRAL_CONTROL_VALUE,
    val gain: Float = NEUTRAL_CONTROL_VALUE,
) {
    fun value(control: MixerControl): Float = when (control) {
        MixerControl.LOW -> low
        MixerControl.MID -> mid
        MixerControl.HIGH -> high
        MixerControl.GAIN -> gain
    }

    fun withValue(control: MixerControl, value: Float): DeckControlState {
        val boundedValue = value.coerceIn(MIN_CONTROL_VALUE, MAX_CONTROL_VALUE)
        return when (control) {
            MixerControl.LOW -> copy(low = boundedValue)
            MixerControl.MID -> copy(mid = boundedValue)
            MixerControl.HIGH -> copy(high = boundedValue)
            MixerControl.GAIN -> copy(gain = boundedValue)
        }
    }
}

data class MixerControlState(
    val deckA: DeckControlState = DeckControlState(),
    val deckB: DeckControlState = DeckControlState(),
) {
    fun deck(deck: DeckId): DeckControlState = if (deck == DeckId.A) deckA else deckB

    fun update(deck: DeckId, updated: DeckControlState): MixerControlState =
        if (deck == DeckId.A) copy(deckA = updated) else copy(deckB = updated)
}

internal fun normalizedControlToDb(value: Float): Float =
    (value.coerceIn(MIN_CONTROL_VALUE, MAX_CONTROL_VALUE) - NEUTRAL_CONTROL_VALUE) * CONTROL_DB_RANGE

private const val MIN_CONTROL_VALUE = 0f
private const val MAX_CONTROL_VALUE = 1f
private const val NEUTRAL_CONTROL_VALUE = 0.5f
private const val CONTROL_DB_RANGE = 24f
