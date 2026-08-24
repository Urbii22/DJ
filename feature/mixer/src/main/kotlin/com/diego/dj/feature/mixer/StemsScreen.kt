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
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.diego.dj.designsystem.DjDimens
import com.diego.dj.designsystem.DjPalette
import com.diego.dj.designsystem.DjPanel
import com.diego.dj.designsystem.R
import com.diego.dj.model.DeckId
import com.diego.dj.model.StemPreset

@Composable
fun StemsScreen(viewModel: MixerViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val channels = listOf(
        "VOCAL" to Icons.Filled.Mic,
        "DRUMS" to Icons.Filled.Tune,
        "BASS" to Icons.Filled.GraphicEq,
        "MUSIC" to Icons.Filled.MusicNote,
    )

    Column(
        modifier = Modifier.fillMaxSize().padding(DjDimens.pagePadding),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column {
                Text("STEMS", style = MaterialTheme.typography.headlineSmall)
                Text("Control por capas · confirmación en tiempo real", color = DjPalette.textSecondary, style = MaterialTheme.typography.bodyMedium)
            }
            Spacer(Modifier.weight(1f))
            FilterChip(
                selected = true,
                onClick = { },
                label = { Text("A / B LINK", style = MaterialTheme.typography.labelSmall) },
                leadingIcon = { Icon(Icons.Filled.GraphicEq, contentDescription = null, modifier = Modifier.size(16.dp)) },
                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = DjPalette.deckA.copy(alpha = 0.18f), selectedLabelColor = DjPalette.deckA),
            )
        }
        androidx.compose.foundation.layout.BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (maxWidth >= 760.dp) {
                Row(modifier = Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StemDeck(DeckId.A, state, viewModel, channels, Modifier.weight(1f))
                    StemDeck(DeckId.B, state, viewModel, channels, Modifier.weight(1f))
                }
            } else {
                Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    StemDeck(DeckId.A, state, viewModel, channels, Modifier.weight(1f))
                    StemDeck(DeckId.B, state, viewModel, channels, Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun StemDeck(
    deck: DeckId,
    state: MixerUiState,
    viewModel: MixerViewModel,
    channels: List<Pair<String, androidx.compose.ui.graphics.vector.ImageVector>>,
    modifier: Modifier,
) {
    val accent = if (deck == DeckId.A) DjPalette.deckA else DjPalette.deckB
    val snapshot = state.snapshot.deck(deck)
    val selected = snapshot.preset
    val values = remember(deck) { listOf(0.32f, 0.64f, 0.28f, 0.48f) }
    val presets = listOf(StemPreset.ACAPELLA, StemPreset.DRUMS, StemPreset.RHYTHM, StemPreset.INSTRUMENTAL)

    DjPanel(modifier = modifier.fillMaxHeight(), borderColor = accent.copy(alpha = 0.32f)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("DECK ${deck.name}", color = accent, style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.weight(1f))
            Text(if (snapshot.isPlaying) "PLAYING" else "READY", color = if (snapshot.isPlaying) DjPalette.success else DjPalette.textSecondary, style = MaterialTheme.typography.labelSmall)
        }
        Spacer(Modifier.height(6.dp))
        Text(if (deck == DeckId.A) "Midnight Pulse · 128.0 BPM" else "Electric Dreams · 124.0 BPM", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth().weight(1f),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            channels.forEachIndexed { index, (label, icon) ->
                StemChannel(
                    label = label,
                    icon = icon,
                    value = values[index],
                    selected = presetForChannel(index) == selected,
                    accent = accent,
                    onValueChange = { },
                    modifier = Modifier.width(78.dp).fillMaxHeight(),
                )
            }
        }
        Spacer(Modifier.height(7.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            channels.forEachIndexed { index, (label, icon) ->
                FilterChip(
                    selected = presetForChannel(index) == selected,
                    onClick = { viewModel.applyPreset(deck, presetForChannel(index)) },
                    modifier = Modifier.weight(1f),
                    label = { Text(label.take(3), style = MaterialTheme.typography.labelSmall) },
                    leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(13.dp)) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = accent.copy(alpha = 0.2f),
                        selectedLabelColor = accent,
                        selectedLeadingIconColor = accent,
                    ),
                )
            }
        }
    }
}

@Composable
private fun StemChannel(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    value: Float,
    selected: Boolean,
    accent: Color,
    onValueChange: (Float) -> Unit,
    modifier: Modifier,
) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = label,
            color = if (selected) accent else DjPalette.textSecondary,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            softWrap = false,
        )
        Icon(icon, contentDescription = label, tint = if (selected) accent else DjPalette.textSecondary, modifier = Modifier.size(23.dp))
        Spacer(Modifier.height(6.dp))
        Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            Slider(
                value = value,
                onValueChange = onValueChange,
                modifier = Modifier.width(125.dp).rotate(-90f),
                colors = SliderDefaults.colors(
                    thumbColor = if (selected) accent else DjPalette.textPrimary,
                    activeTrackColor = accent,
                    inactiveTrackColor = DjPalette.divider,
                ),
            )
        }
        Text(
            text = if (selected) "+1.5 dB" else "-3.0 dB",
            color = DjPalette.textSecondary,
            style = MaterialTheme.typography.labelSmall,
            fontSize = 8.sp,
            maxLines = 1,
            softWrap = false,
        )
    }
}

private fun presetForChannel(index: Int): StemPreset = when (index) {
    0 -> StemPreset.ACAPELLA
    1 -> StemPreset.DRUMS
    2 -> StemPreset.RHYTHM
    else -> StemPreset.INSTRUMENTAL
}
