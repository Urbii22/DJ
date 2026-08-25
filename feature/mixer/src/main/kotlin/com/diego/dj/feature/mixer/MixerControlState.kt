package com.diego.dj.feature.mixer

import com.diego.dj.audio.api.ContinuousParameter
import com.diego.dj.model.DeckId
import kotlin.math.pow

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

/** True si el control es una banda de EQ cuyo extremo inferior es kill (silencio de banda). */
internal val MixerControl.isEqBand: Boolean get() = this != MixerControl.GAIN

/**
 * Ganancia lineal enviada al engine. EQ: 0 => kill real; resto sigue la curva ±12 dB mostrada
 * en UI. GAIN (trim) no tiene kill: su mínimo es -12 dB.
 */
internal fun MixerControl.toLinearGain(value: Float): Float {
    val bounded = value.coerceIn(MIN_CONTROL_VALUE, MAX_CONTROL_VALUE)
    if (isEqBand && bounded <= EQ_KILL_THRESHOLD) return 0f
    return 10f.pow(normalizedControlToDb(bounded) / 20f)
}

internal fun MixerControl.continuousParameter(deck: DeckId): ContinuousParameter = when (deck) {
    DeckId.A -> when (this) {
        MixerControl.GAIN -> ContinuousParameter.DECK_A_GAIN
        MixerControl.LOW -> ContinuousParameter.DECK_A_EQ_LOW
        MixerControl.MID -> ContinuousParameter.DECK_A_EQ_MID
        MixerControl.HIGH -> ContinuousParameter.DECK_A_EQ_HIGH
    }
    DeckId.B -> when (this) {
        MixerControl.GAIN -> ContinuousParameter.DECK_B_GAIN
        MixerControl.LOW -> ContinuousParameter.DECK_B_EQ_LOW
        MixerControl.MID -> ContinuousParameter.DECK_B_EQ_MID
        MixerControl.HIGH -> ContinuousParameter.DECK_B_EQ_HIGH
    }
}

/** Texto de valor para knobs: las bandas de EQ anuncian KILL en su extremo inferior. */
internal fun MixerControl.formatControlValue(value: Float): String {
    if (isEqBand && value.coerceIn(MIN_CONTROL_VALUE, MAX_CONTROL_VALUE) <= EQ_KILL_THRESHOLD) return "KILL"
    val dbValue = normalizedControlToDb(value)
    val sign = if (dbValue >= 0f) "+" else ""
    return sign + "%.1f dB".format(java.util.Locale.ROOT, dbValue)
}

private const val MIN_CONTROL_VALUE = 0f
private const val MAX_CONTROL_VALUE = 1f
internal const val NEUTRAL_CONTROL_VALUE = 0.5f
private const val CONTROL_DB_RANGE = 24f
private const val EQ_KILL_THRESHOLD = 0.01f
