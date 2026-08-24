package com.diego.dj.designsystem

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

object DjPalette {
    val background = Color(0xFF080A0E)
    val surface = Color(0xFF0E1218)
    val surfaceRaised = Color(0xFF151A22)
    val surfaceStrong = Color(0xFF1B212B)
    val divider = Color(0xFF272E39)
    val textPrimary = Color(0xFFE9EDF5)
    val textSecondary = Color(0xFF9AA4B3)
    val textMuted = Color(0xFF677181)
    val deckA = Color(0xFF008BFF)
    val deckB = Color(0xFFB61DFF)
    val success = Color(0xFF63E56F)
    val warning = Color(0xFFFFB84D)
}

object DjDimens {
    val topBarHeight = 48.dp
    val navigationRailWidth = 60.dp
    val panelRadius = 6.dp
    val controlRadius = 5.dp
    val pagePadding = 8.dp
}

private val DjColors = darkColorScheme(
    primary = DjPalette.deckA,
    onPrimary = Color.White,
    secondary = DjPalette.deckB,
    onSecondary = Color.White,
    tertiary = DjPalette.success,
    background = DjPalette.background,
    onBackground = DjPalette.textPrimary,
    surface = DjPalette.surface,
    onSurface = DjPalette.textPrimary,
    surfaceVariant = DjPalette.surfaceRaised,
    onSurfaceVariant = DjPalette.textSecondary,
    outline = DjPalette.divider,
)

private val DjTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        letterSpacing = (-0.4).sp,
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        letterSpacing = 0.6.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 9.sp,
        letterSpacing = 0.6.sp,
    ),
)

@Composable
fun DjTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DjColors,
        typography = DjTypography,
        shapes = MaterialTheme.shapes.copy(
            small = RoundedCornerShape(DjDimens.controlRadius),
            medium = RoundedCornerShape(DjDimens.panelRadius),
            large = RoundedCornerShape(12.dp),
        ),
        content = content,
    )
}

@Composable
fun DjPanel(
    modifier: Modifier = Modifier,
    color: Color = DjPalette.surface,
    borderColor: Color = DjPalette.divider,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier,
        color = color,
        shape = RoundedCornerShape(DjDimens.panelRadius),
        border = BorderStroke(1.dp, borderColor),
    ) {
        Column(modifier = Modifier.padding(8.dp), content = content)
    }
}
