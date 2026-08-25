package com.diego.dj.feature.mixer

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

internal enum class MixerWindowMode {
    COMPACT_SINGLE,
    COMPACT_DUAL,
    MEDIUM,
    EXPANDED,
}

/**
 * Elige la composicion del mixer a partir de la ventana disponible. Nunca asume un dispositivo
 * concreto: solo compara el ancho y el alto utiles con los minimos que cada composicion necesita.
 */
internal fun resolveMixerWindowMode(widthDp: Float, heightDp: Float): MixerWindowMode = when {
    heightDp > widthDp -> MixerWindowMode.COMPACT_SINGLE
    widthDp / 2f < MIN_DECK_WIDTH_DP -> MixerWindowMode.COMPACT_SINGLE
    widthDp < MIN_DUAL_DECK_WIDTH_DP -> MixerWindowMode.COMPACT_SINGLE
    widthDp >= EXPANDED_WIDTH_DP && heightDp >= EXPANDED_HEIGHT_DP -> MixerWindowMode.EXPANDED
    heightDp < MEDIUM_HEIGHT_DP || widthDp < MEDIUM_WIDTH_DP -> MixerWindowMode.COMPACT_DUAL
    else -> MixerWindowMode.MEDIUM
}

/**
 * Medidas verticales del panel compacto de deck. Se derivan del alto realmente disponible y del
 * fontScale del usuario en lugar de escalones fijos, de modo que la misma composicion entra en
 * cualquier movil: los objetivos tactiles esenciales nunca bajan de 48 dp y lo que cede primero es
 * el espaciado, despues la portada y la forma de onda, y por ultimo la fila de tiempos.
 */
internal data class MixerDeckMetrics(
    val scale: Float,
    val verticalPadding: Dp,
    val horizontalPadding: Dp,
    val itemSpacing: Dp,
    val headerHeight: Dp,
    val trackRowHeight: Dp,
    val coverSize: Dp,
    val waveformHeight: Dp,
    val timeRowHeight: Dp,
    val controlRowHeight: Dp,
    val showTimeRow: Boolean,
    val showLoopChips: Boolean,
    val waveformFlexible: Boolean,
    val requiresScroll: Boolean,
) {
    /** Alto minimo que ocupa el panel con estas medidas, incluyendo padding y separaciones. */
    val requiredHeightDp: Float
        get() {
            val rows = headerHeight.value + trackRowHeight.value + waveformHeight.value +
                (if (showTimeRow) timeRowHeight.value else 0f) + controlRowHeight.value * CONTROL_ROWS
            val gaps = itemSpacing.value * (if (showTimeRow) FULL_GAP_COUNT else REDUCED_GAP_COUNT)
            return rows + gaps + verticalPadding.value * 2f
        }
}

internal fun resolveMixerDeckMetrics(
    availableHeightDp: Float,
    availableWidthDp: Float,
    fontScale: Float = 1f,
): MixerDeckMetrics {
    val height = availableHeightDp.coerceAtLeast(1f)
    val textScale = fontScale.coerceIn(MIN_TEXT_SCALE, MAX_TEXT_SCALE)
    val controls = CONTROL_ROW_DP * CONTROL_ROWS
    val showLoopChips = availableWidthDp >= LOOP_CHIPS_MIN_WIDTH_DP

    val referenceWithTime = rowBudget(textScale, reference = true, withTime = true) + controls
    val referenceNoTime = rowBudget(textScale, reference = true, withTime = false) + controls
    val floorNoTime = rowBudget(textScale, reference = false, withTime = false) + controls

    return when {
        // La fila de tiempos solo vuelve cuando todo lo demas ya esta en su tamano de referencia,
        // de modo que ganar alto nunca encoge el resto del panel.
        height >= referenceWithTime -> {
            val extra = height - referenceWithTime
            metricsAt(
                fraction = 1f,
                textScale = textScale,
                showTimeRow = true,
                showLoopChips = showLoopChips,
                waveformFlexible = extra >= WAVEFORM_GROWTH_THRESHOLD_DP,
                spacingBonus = (extra / SPACING_GROWTH_DIVISOR_DP).coerceAtMost(SPACING_MAX_BONUS_DP),
                requiresScroll = false,
            )
        }
        height >= referenceNoTime -> {
            val extra = height - referenceNoTime
            metricsAt(
                fraction = 1f,
                textScale = textScale,
                showTimeRow = false,
                showLoopChips = showLoopChips,
                waveformFlexible = extra >= WAVEFORM_GROWTH_THRESHOLD_DP,
                spacingBonus = 0f,
                requiresScroll = false,
            )
        }
        height >= floorNoTime -> metricsAt(
            fraction = ((height - floorNoTime) / (referenceNoTime - floorNoTime)).coerceIn(0f, 1f),
            textScale = textScale,
            showTimeRow = false,
            showLoopChips = showLoopChips,
            waveformFlexible = false,
            spacingBonus = 0f,
            requiresScroll = false,
        )
        // Por debajo del minimo tactil accesible no se recorta ningun control: el panel se desplaza
        // para que todo siga siendo alcanzable en ventanas extremas (multi-window, fuentes enormes).
        else -> metricsAt(
            fraction = 0f,
            textScale = textScale,
            showTimeRow = false,
            showLoopChips = showLoopChips,
            waveformFlexible = false,
            spacingBonus = 0f,
            requiresScroll = true,
        )
    }
}

private fun metricsAt(
    fraction: Float,
    textScale: Float,
    showTimeRow: Boolean,
    showLoopChips: Boolean,
    waveformFlexible: Boolean,
    spacingBonus: Float,
    requiresScroll: Boolean,
): MixerDeckMetrics {
    val t = fraction.coerceIn(0f, 1f)
    val header = lerp(HEADER_FLOOR_DP, HEADER_REFERENCE_DP, t) * textScale
    val track = lerp(TRACK_FLOOR_DP, TRACK_REFERENCE_DP, t) * textScale
    val time = lerp(TIME_FLOOR_DP, TIME_REFERENCE_DP, t) * textScale
    val waveform = lerp(WAVEFORM_FLOOR_DP, WAVEFORM_REFERENCE_DP, t)
    val spacing = lerp(SPACING_FLOOR_DP, SPACING_REFERENCE_DP, t) + spacingBonus
    val verticalPadding = lerp(VERTICAL_PADDING_FLOOR_DP, VERTICAL_PADDING_REFERENCE_DP, t)
    val horizontalPadding = lerp(HORIZONTAL_PADDING_FLOOR_DP, HORIZONTAL_PADDING_REFERENCE_DP, t)
    return MixerDeckMetrics(
        scale = (track / (TRACK_REFERENCE_DP * textScale)).coerceIn(0.6f, 1.4f),
        verticalPadding = verticalPadding.dp,
        horizontalPadding = horizontalPadding.dp,
        itemSpacing = spacing.dp,
        headerHeight = header.dp,
        trackRowHeight = track.dp,
        coverSize = (track * COVER_RATIO).coerceAtLeast(COVER_MIN_DP).dp,
        waveformHeight = waveform.dp,
        timeRowHeight = time.dp,
        controlRowHeight = CONTROL_ROW_DP.dp,
        showTimeRow = showTimeRow,
        showLoopChips = showLoopChips,
        waveformFlexible = waveformFlexible,
        requiresScroll = requiresScroll,
    )
}

private fun rowBudget(textScale: Float, reference: Boolean, withTime: Boolean): Float {
    val header = if (reference) HEADER_REFERENCE_DP else HEADER_FLOOR_DP
    val track = if (reference) TRACK_REFERENCE_DP else TRACK_FLOOR_DP
    val time = if (reference) TIME_REFERENCE_DP else TIME_FLOOR_DP
    val waveform = if (reference) WAVEFORM_REFERENCE_DP else WAVEFORM_FLOOR_DP
    val spacing = if (reference) SPACING_REFERENCE_DP else SPACING_FLOOR_DP
    val padding = if (reference) VERTICAL_PADDING_REFERENCE_DP else VERTICAL_PADDING_FLOOR_DP
    val text = (header + track + if (withTime) time else 0f) * textScale
    val gaps = spacing * (if (withTime) FULL_GAP_COUNT else REDUCED_GAP_COUNT)
    return text + waveform + gaps + padding * 2f
}

private fun lerp(from: Float, to: Float, t: Float): Float = from + (to - from) * t

/** Objetivo tactil minimo exigido por las reglas de accesibilidad del proyecto. */
private const val CONTROL_ROW_DP = 48f
private const val CONTROL_ROWS = 3f
private const val FULL_GAP_COUNT = 6f
private const val REDUCED_GAP_COUNT = 5f
private const val HEADER_REFERENCE_DP = 24f
private const val HEADER_FLOOR_DP = 18f
private const val TRACK_REFERENCE_DP = 40f
private const val TRACK_FLOOR_DP = 30f
private const val TIME_REFERENCE_DP = 14f
private const val TIME_FLOOR_DP = 11f
private const val WAVEFORM_REFERENCE_DP = 48f
private const val WAVEFORM_FLOOR_DP = 22f
private const val SPACING_REFERENCE_DP = 4f
private const val SPACING_FLOOR_DP = 0f
private const val VERTICAL_PADDING_REFERENCE_DP = 4f
private const val VERTICAL_PADDING_FLOOR_DP = 1f
private const val HORIZONTAL_PADDING_REFERENCE_DP = 6f
private const val HORIZONTAL_PADDING_FLOOR_DP = 3f
private const val COVER_RATIO = 0.9f
private const val COVER_MIN_DP = 24f
private const val WAVEFORM_GROWTH_THRESHOLD_DP = 16f
private const val SPACING_GROWTH_DIVISOR_DP = 40f
private const val SPACING_MAX_BONUS_DP = 6f
private const val MIN_TEXT_SCALE = 0.85f
private const val MAX_TEXT_SCALE = 1.6f
private const val LOOP_CHIPS_MIN_WIDTH_DP = 260f

private const val MIN_DECK_WIDTH_DP = 250f
private const val MIN_DUAL_DECK_WIDTH_DP = 520f
private const val MEDIUM_WIDTH_DP = 700f
private const val EXPANDED_WIDTH_DP = 1050f
private const val MEDIUM_HEIGHT_DP = 500f
private const val EXPANDED_HEIGHT_DP = 500f
