package com.diego.dj.feature.mixer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.diego.dj.designsystem.DjDimens
import com.diego.dj.designsystem.DjPalette
import com.diego.dj.designsystem.DjPanel

@Composable
fun EqualizerScreen() {
    val bands = listOf("60Hz", "120Hz", "400Hz", "1kHz", "4kHz", "12kHz")
    var enabled by remember { mutableStateOf(true) }
    val values = remember { mutableStateOf(listOf(0.25f, 0.42f, 0.54f, 0.66f, 0.44f, 0.57f)) }

    Column(
        modifier = Modifier.fillMaxSize().padding(DjDimens.pagePadding),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column {
                Text("EQUALIZER", style = androidx.compose.material3.MaterialTheme.typography.headlineSmall)
                Text("Salida master · 6 bandas paramétricas", color = DjPalette.textSecondary, style = androidx.compose.material3.MaterialTheme.typography.bodyMedium)
            }
            Spacer(Modifier.weight(1f))
            FilterChip(
                selected = enabled,
                onClick = { enabled = !enabled },
                label = { Text(if (enabled) "ON" else "OFF", style = androidx.compose.material3.MaterialTheme.typography.labelSmall) },
                leadingIcon = { Icon(Icons.Filled.GraphicEq, contentDescription = null, modifier = Modifier.size(16.dp)) },
                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = DjPalette.deckA.copy(alpha = 0.2f), selectedLabelColor = DjPalette.deckA, selectedLeadingIconColor = DjPalette.deckA),
            )
        }
        DjPanel(modifier = Modifier.weight(1f).fillMaxWidth(), borderColor = DjPalette.deckA.copy(alpha = 0.32f)) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                FilterChip(
                    selected = true,
                    onClick = { },
                    label = { Text("CUSTOM", style = androidx.compose.material3.MaterialTheme.typography.labelSmall) },
                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = DjPalette.surfaceStrong, selectedLabelColor = DjPalette.textPrimary),
                )
                Spacer(Modifier.weight(1f))
                OutlinedButton(
                    onClick = { values.value = List(6) { 0.5f } },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = DjPalette.textSecondary),
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("RESET", style = androidx.compose.material3.MaterialTheme.typography.labelSmall)
                }
            }
            Spacer(Modifier.height(16.dp))
            androidx.compose.foundation.layout.BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                if (maxWidth >= 680.dp) {
                    Row(modifier = Modifier.fillMaxSize(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        bands.forEachIndexed { index, band -> EqBand(band, values.value[index], enabled) { next -> values.value = values.value.toMutableList().also { it[index] = next } } }
                    }
                } else {
                    Row(modifier = Modifier.fillMaxSize(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        bands.forEachIndexed { index, band -> EqBand(band, values.value[index], enabled) { next -> values.value = values.value.toMutableList().also { it[index] = next } } }
                    }
                }
            }
        }
    }
}

@Composable
private fun EqBand(label: String, value: Float, enabled: Boolean, onValueChange: (Float) -> Unit) {
    Column(modifier = Modifier.fillMaxHeight().widthIn(min = 62.dp, max = 110.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, color = DjPalette.textPrimary, style = androidx.compose.material3.MaterialTheme.typography.titleMedium)
        Text("${if (value >= 0.5f) "+" else ""}${((value - 0.5f) * 24).toInt()} dB", color = DjPalette.textSecondary, style = androidx.compose.material3.MaterialTheme.typography.labelSmall)
        Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            Slider(
                value = value,
                onValueChange = onValueChange,
                enabled = enabled,
                modifier = Modifier.width(230.dp).rotate(-90f),
                colors = SliderDefaults.colors(
                    thumbColor = DjPalette.deckA,
                    activeTrackColor = DjPalette.deckA,
                    inactiveTrackColor = DjPalette.divider,
                    disabledThumbColor = DjPalette.textMuted,
                    disabledActiveTrackColor = DjPalette.textMuted,
                ),
            )
        }
        Text("0", color = DjPalette.textMuted, style = androidx.compose.material3.MaterialTheme.typography.labelSmall)
    }
}
