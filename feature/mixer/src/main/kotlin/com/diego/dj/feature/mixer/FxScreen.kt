package com.diego.dj.feature.mixer

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.diego.dj.designsystem.DjDimens
import com.diego.dj.designsystem.DjPalette
import com.diego.dj.designsystem.DjPanel

@Composable
fun FxScreen() {
    Column(
        modifier = Modifier.fillMaxSize().padding(DjDimens.pagePadding),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column {
                Text("FX", style = MaterialTheme.typography.headlineSmall)
                Text("Asignación rápida por deck", color = DjPalette.textSecondary, style = MaterialTheme.typography.bodyMedium)
            }
            Spacer(Modifier.weight(1f))
            OutlinedButton(
                onClick = { },
                colors = ButtonDefaults.outlinedButtonColors(contentColor = DjPalette.deckA),
            ) { Text("A  /  B", style = MaterialTheme.typography.labelSmall) }
        }
        androidx.compose.foundation.layout.BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (maxWidth >= 850.dp) {
                Row(modifier = Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(modifier = Modifier.widthIn(max = 280.dp).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        FxCard("FILTER", "LPF", "60%", DjPalette.deckA)
                        FxCard("ECHO", "3/4", "35%", DjPalette.deckA)
                        FxCard("REVERB", "HALL", "50%", DjPalette.deckA)
                    }
                    FxPad(Modifier.weight(1f).fillMaxHeight())
                    Column(modifier = Modifier.widthIn(max = 280.dp).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        FxCard("DELAY", "1/2", "45%", DjPalette.deckB)
                        FxCard("BEAT ROLL", "1/4", "70%", DjPalette.deckB)
                        DjPanel(modifier = Modifier.weight(1f).fillMaxWidth(), borderColor = DjPalette.deckB.copy(alpha = 0.3f)) {
                            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                                Icon(Icons.Filled.Add, contentDescription = null, tint = DjPalette.deckB, modifier = Modifier.size(30.dp))
                                Text("ADD EFFECT", color = DjPalette.deckB, style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
            } else {
                Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        FxCard("FILTER", "LPF", "60%", DjPalette.deckA, Modifier.weight(1f))
                        FxCard("DELAY", "1/2", "45%", DjPalette.deckB, Modifier.weight(1f))
                    }
                    FxPad(Modifier.weight(1f).fillMaxWidth())
                }
            }
        }
    }
}

@Composable
private fun FxCard(
    title: String,
    mode: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    var enabled by remember(title) { mutableStateOf(true) }
    var amount by remember(title) { mutableStateOf(0.58f) }
    DjPanel(modifier = modifier.fillMaxWidth(), borderColor = accent.copy(alpha = 0.28f)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.weight(1f))
            IconButton(
                onClick = { enabled = !enabled },
                modifier = Modifier.size(38.dp),
            ) {
                Surface(shape = CircleShape, color = accent.copy(alpha = if (enabled) 0.22f else 0.06f)) {
                    Icon(Icons.Filled.PowerSettingsNew, contentDescription = "${if (enabled) "Desactivar" else "Activar"} $title", tint = if (enabled) accent else DjPalette.textMuted, modifier = Modifier.padding(8.dp))
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            CircularFxMeter(amount = amount, accent = accent)
            Spacer(Modifier.weight(1f))
            Column(horizontalAlignment = Alignment.End) {
                Text(mode, color = DjPalette.textPrimary, style = MaterialTheme.typography.labelLarge)
                Text(value, color = accent, style = MaterialTheme.typography.labelSmall)
                Spacer(Modifier.height(4.dp))
                Slider(
                    value = amount,
                    onValueChange = { amount = it },
                    modifier = Modifier.width(100.dp),
                    colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent),
                )
            }
        }
    }
}

@Composable
private fun CircularFxMeter(amount: Float, accent: Color) {
    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(66.dp)) {
        androidx.compose.material3.CircularProgressIndicator(
            progress = { amount },
            modifier = Modifier.fillMaxSize(),
            color = accent,
            trackColor = DjPalette.surfaceStrong,
            strokeWidth = 4.dp,
        )
        Icon(Icons.Filled.Tune, contentDescription = null, tint = DjPalette.textSecondary, modifier = Modifier.size(22.dp))
    }
}

@Composable
private fun FxPad(modifier: Modifier) {
    DjPanel(modifier = modifier, borderColor = DjPalette.deckA.copy(alpha = 0.5f)) {
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("FX ASSIGN", style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.weight(1f))
                Text("A", color = DjPalette.deckA, style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.width(8.dp))
                Icon(Icons.Filled.Close, contentDescription = "Desasignar FX", tint = DjPalette.textSecondary, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(8.dp))
                Text("B", color = DjPalette.deckB, style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.height(12.dp))
            Box(
                modifier = Modifier.fillMaxWidth().weight(1f).border(1.dp, DjPalette.deckB.copy(alpha = 0.55f), RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    val grid = Color.White.copy(alpha = 0.055f)
                    val stepX = size.width / 8f
                    val stepY = size.height / 6f
                    repeat(8) { index -> drawLine(grid, androidx.compose.ui.geometry.Offset(stepX * index, 0f), androidx.compose.ui.geometry.Offset(stepX * index, size.height)) }
                    repeat(6) { index -> drawLine(grid, androidx.compose.ui.geometry.Offset(0f, stepY * index), androidx.compose.ui.geometry.Offset(size.width, stepY * index)) }
                }
                Surface(modifier = Modifier.size(48.dp), shape = CircleShape, color = DjPalette.deckA.copy(alpha = 0.22f), border = androidx.compose.foundation.BorderStroke(1.dp, DjPalette.deckA)) {
                    Box(contentAlignment = Alignment.Center) { Surface(Modifier.size(8.dp), CircleShape, color = Color.White) {} }
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("DRY", color = DjPalette.textSecondary, style = MaterialTheme.typography.labelSmall)
                Slider(value = 0.52f, onValueChange = { }, modifier = Modifier.weight(1f), colors = SliderDefaults.colors(thumbColor = DjPalette.deckA, activeTrackColor = DjPalette.deckA))
                Text("WET", color = DjPalette.textSecondary, style = MaterialTheme.typography.labelSmall)
            }
            Text("FX PAD", color = DjPalette.textMuted, style = MaterialTheme.typography.labelSmall)
        }
    }
}
