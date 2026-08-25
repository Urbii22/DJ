package com.diego.dj.designsystem

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Clase de tamaño de una dimensión de la ventana. No describe el dispositivo sino la ventana
 * realmente disponible, por lo que también cubre multi-window, foldables e insets consumidos.
 */
enum class DjSizeClass { COMPACT, MEDIUM, EXPANDED }

/**
 * Descripción pura y testeable del shell adaptativo. Todas las medidas están en dp y se derivan
 * del tamaño de ventana disponible y del `fontScale` del usuario, nunca de un dispositivo concreto.
 */
data class DjLayoutSpec(
    val widthDp: Float,
    val heightDp: Float,
    val fontScale: Float,
    val scale: Float,
    val widthClass: DjSizeClass,
    val heightClass: DjSizeClass,
    val isLandscape: Boolean,
    val topBarHeightDp: Float,
    val pagePaddingDp: Float,
    val railWidthDp: Float,
    val railItemHeightDp: Float,
    val showRailLabels: Boolean,
)

/**
 * Factor de escala continuo. Se ancla a la dimensión corta de la ventana porque es la que limita
 * una interfaz densa, y queda acotado para no degradar la legibilidad ni inflar la UI en tablets.
 */
fun resolveDjScale(widthDp: Float, heightDp: Float): Float {
    val shortest = minOf(widthDp, heightDp).coerceAtLeast(1f)
    return (shortest / REFERENCE_SHORT_SIDE_DP).coerceIn(MIN_SCALE, MAX_SCALE)
}

fun resolveDjLayoutSpec(widthDp: Float, heightDp: Float, fontScale: Float): DjLayoutSpec {
    val safeWidth = widthDp.coerceAtLeast(1f)
    val safeHeight = heightDp.coerceAtLeast(1f)
    val textScale = fontScale.coerceIn(MIN_TEXT_SCALE, MAX_TEXT_SCALE)
    val scale = resolveDjScale(safeWidth, safeHeight)

    val topBarHeight = (TOP_BAR_REFERENCE_DP * scale * textScale)
        .coerceIn(TOP_BAR_MIN_DP, TOP_BAR_MAX_DP)
        .coerceAtMost(safeHeight * MAX_TOP_BAR_FRACTION)
    // La barra superior dibuja ademas un divisor de 1 dp: se reserva para que el rail no quede
    // recortado justo por debajo del ultimo destino.
    val railHeight = (safeHeight - topBarHeight - TOP_BAR_DIVIDER_RESERVE_DP)
        .coerceAtLeast(MIN_TOUCH_TARGET_DP)
    val railItemHeight = (railHeight / RAIL_ITEM_COUNT)
        .coerceIn(MIN_TOUCH_TARGET_DP, RAIL_ITEM_MAX_DP)
    val labelsFit = railItemHeight >= RAIL_LABEL_MIN_ITEM_DP &&
        safeWidth >= RAIL_LABEL_MIN_WIDTH_DP &&
        textScale <= RAIL_LABEL_MAX_TEXT_SCALE
    val railWidth = if (labelsFit) {
        (RAIL_LABELLED_WIDTH_DP * scale * textScale).coerceIn(RAIL_LABELLED_WIDTH_DP, RAIL_MAX_WIDTH_DP)
    } else {
        MIN_TOUCH_TARGET_DP
    }.coerceAtMost(safeWidth * MAX_RAIL_FRACTION)

    return DjLayoutSpec(
        widthDp = safeWidth,
        heightDp = safeHeight,
        fontScale = fontScale,
        scale = scale,
        widthClass = sizeClassOf(safeWidth),
        heightClass = sizeClassOf(safeHeight),
        isLandscape = safeWidth >= safeHeight,
        topBarHeightDp = topBarHeight,
        pagePaddingDp = (PAGE_PADDING_REFERENCE_DP * scale).coerceIn(PAGE_PADDING_MIN_DP, PAGE_PADDING_MAX_DP),
        railWidthDp = railWidth,
        railItemHeightDp = railItemHeight,
        showRailLabels = labelsFit && railWidth >= RAIL_LABELLED_WIDTH_DP,
    )
}

private fun sizeClassOf(valueDp: Float): DjSizeClass = when {
    valueDp < MEDIUM_CLASS_DP -> DjSizeClass.COMPACT
    valueDp < EXPANDED_CLASS_DP -> DjSizeClass.MEDIUM
    else -> DjSizeClass.EXPANDED
}

/** Vista Compose del [DjLayoutSpec] con las medidas ya convertidas a [Dp]. */
class DjLayout internal constructor(val spec: DjLayoutSpec) {
    val width: Dp = spec.widthDp.dp
    val height: Dp = spec.heightDp.dp
    val scale: Float = spec.scale
    val widthClass: DjSizeClass = spec.widthClass
    val heightClass: DjSizeClass = spec.heightClass
    val isLandscape: Boolean = spec.isLandscape
    val topBarHeight: Dp = spec.topBarHeightDp.dp
    val pagePadding: Dp = spec.pagePaddingDp.dp
    val railWidth: Dp = spec.railWidthDp.dp
    val railItemHeight: Dp = spec.railItemHeightDp.dp
    val showRailLabels: Boolean = spec.showRailLabels
    val minTouchTarget: Dp = MIN_TOUCH_TARGET_DP.dp

    /** Escala una medida de diseño manteniendo un mínimo legible. */
    fun scaled(referenceDp: Dp, minDp: Dp = 0.dp): Dp =
        (referenceDp * scale).coerceAtLeast(minDp)
}

val LocalDjLayout: ProvidableCompositionLocal<DjLayout> = compositionLocalOf {
    DjLayout(resolveDjLayoutSpec(REFERENCE_SHORT_SIDE_DP * 2f, REFERENCE_SHORT_SIDE_DP, 1f))
}

/**
 * Mide la ventana realmente disponible y publica el [DjLayout] resultante. Se coloca dentro de los
 * insets ya aplicados para que las medidas sean del área usable, no de la pantalla física.
 */
@Composable
fun DjAdaptiveShell(
    modifier: Modifier = Modifier,
    content: @Composable (DjLayout) -> Unit,
) {
    BoxWithConstraints(modifier = modifier) {
        val fontScale = LocalDensity.current.fontScale
        val widthDp = maxWidth.value
        val heightDp = maxHeight.value
        val layout = remember(widthDp, heightDp, fontScale) {
            DjLayout(resolveDjLayoutSpec(widthDp, heightDp, fontScale))
        }
        CompositionLocalProvider(LocalDjLayout provides layout) { content(layout) }
    }
}

internal const val REFERENCE_SHORT_SIDE_DP = 411f
private const val MIN_SCALE = 0.78f
private const val MAX_SCALE = 1.25f
private const val MIN_TEXT_SCALE = 0.85f
private const val MAX_TEXT_SCALE = 1.6f
private const val MEDIUM_CLASS_DP = 600f
private const val EXPANDED_CLASS_DP = 840f
internal const val MIN_TOUCH_TARGET_DP = 48f
private const val TOP_BAR_DIVIDER_RESERVE_DP = 2f
private const val TOP_BAR_REFERENCE_DP = 48f
private const val TOP_BAR_MIN_DP = 36f
private const val TOP_BAR_MAX_DP = 64f
private const val MAX_TOP_BAR_FRACTION = 0.16f
private const val PAGE_PADDING_REFERENCE_DP = 8f
private const val PAGE_PADDING_MIN_DP = 3f
private const val PAGE_PADDING_MAX_DP = 16f
private const val RAIL_ITEM_COUNT = 6f
private const val RAIL_ITEM_MAX_DP = 60f
private const val RAIL_LABEL_MIN_ITEM_DP = 46f
private const val RAIL_LABEL_MIN_WIDTH_DP = 420f
private const val RAIL_LABEL_MAX_TEXT_SCALE = 1.3f
private const val RAIL_LABELLED_WIDTH_DP = 56f
private const val RAIL_MAX_WIDTH_DP = 76f
private const val MAX_RAIL_FRACTION = 0.22f
