package com.diego.dj.feature.prep

import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.diego.dj.designsystem.DjDimens
import com.diego.dj.designsystem.DjPalette
import com.diego.dj.designsystem.DjPanel

@Composable
fun PrepScreen() {
    Column(
        modifier = Modifier.fillMaxSize().padding(DjDimens.pagePadding),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column {
                Text("PREP", style = MaterialTheme.typography.headlineSmall)
                Text("Analiza, valida y deja tus tracks listos para mezclar", color = DjPalette.textSecondary, style = MaterialTheme.typography.bodyMedium)
            }
            Spacer(Modifier.weight(1f))
            Button(onClick = { }, colors = ButtonDefaults.buttonColors(containerColor = DjPalette.deckA.copy(alpha = 0.18f), contentColor = DjPalette.deckA)) { Text("ADD TRACKS", style = MaterialTheme.typography.labelSmall) }
        }
        androidx.compose.foundation.layout.BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (maxWidth >= 820.dp) {
                Row(modifier = Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PrepQueue(Modifier.weight(1.25f).fillMaxHeight())
                    PrepOverview(Modifier.weight(0.75f).fillMaxHeight())
                }
            } else {
                Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    PrepQueue(Modifier.weight(1f).fillMaxWidth())
                    PrepOverview(Modifier.weight(1f).fillMaxWidth())
                }
            }
        }
    }
}

@Composable
private fun PrepQueue(modifier: Modifier) {
    DjPanel(modifier = modifier, borderColor = DjPalette.deckA.copy(alpha = 0.28f)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("PREPARATION QUEUE", style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.weight(1f))
            Text("1 ACTIVE", color = DjPalette.success, style = MaterialTheme.typography.labelSmall)
        }
        Spacer(Modifier.height(12.dp))
        PrepJob("Midnight Pulse", "Stem separation", 0.86f, DjPalette.deckA, active = true)
        PrepJob("Electric Dreams", "Waveform + beatgrid", 1f, DjPalette.deckB, active = false)
        PrepJob("Neon Horizon", "Waiting", 0f, DjPalette.textMuted, active = false)
        Spacer(Modifier.weight(1f))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.GraphicEq, contentDescription = null, tint = DjPalette.textSecondary, modifier = Modifier.size(17.dp))
            Spacer(Modifier.width(7.dp))
            Text("Playback priority is protected", color = DjPalette.textSecondary, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun PrepJob(title: String, subtitle: String, progress: Float, accent: Color, active: Boolean) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.size(34.dp).background(accent.copy(alpha = 0.16f), CircleShape), contentAlignment = Alignment.Center) {
            Icon(if (progress >= 1f) Icons.Filled.Check else if (active) Icons.Filled.Pause else Icons.Filled.PlayArrow, contentDescription = null, tint = accent, modifier = Modifier.size(17.dp))
        }
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            Text(subtitle, color = DjPalette.textSecondary, style = MaterialTheme.typography.labelSmall)
            Spacer(Modifier.height(6.dp))
            androidx.compose.material3.LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth(), color = accent, trackColor = DjPalette.surfaceStrong)
        }
        Spacer(Modifier.width(10.dp))
        Text(if (progress >= 1f) "READY" else "${(progress * 100).toInt()}%", color = accent, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun PrepOverview(modifier: Modifier) {
    DjPanel(modifier = modifier, borderColor = DjPalette.divider) {
        Text("SET STATUS", style = MaterialTheme.typography.labelLarge)
        Spacer(Modifier.height(16.dp))
        StatusLine("Source frames", "2 / 3 ready", DjPalette.success)
        StatusLine("Beatgrid", "2 analyzed", DjPalette.deckA)
        StatusLine("Stems", "1 ready · 1 running", DjPalette.deckB)
        StatusLine("Storage", "4.2 GB available", DjPalette.textSecondary)
        Spacer(Modifier.weight(1f))
        OutlinedButton(onClick = { }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.outlinedButtonColors(contentColor = DjPalette.textSecondary)) {
            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("RECOVER CHECKPOINT", style = MaterialTheme.typography.labelSmall)
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.LibraryMusic, contentDescription = null, tint = DjPalette.textSecondary, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("No imported files are required for this preview", color = DjPalette.textMuted, style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun StatusLine(label: String, value: String, color: Color) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).background(color, CircleShape))
        Spacer(Modifier.width(9.dp))
        Text(label, color = DjPalette.textSecondary, style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.weight(1f))
        Text(value, color = color, style = MaterialTheme.typography.labelSmall)
    }
}
