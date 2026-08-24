package com.diego.dj.feature.mixer

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.diego.dj.designsystem.DjDimens
import com.diego.dj.designsystem.DjPalette
import com.diego.dj.model.DeckId
import com.diego.dj.model.Stem
import com.diego.dj.model.StemPreset

private data class CompactStemControl(
    val label: String,
    val stem: Stem,
    val icon: ImageVector,
    val soloPreset: StemPreset,
)

private val CompactStemControls = listOf(
    CompactStemControl("VOCAL", Stem.VOCALS, Icons.Filled.Mic, StemPreset.ACAPELLA),
    CompactStemControl("DRUMS", Stem.DRUMS, Icons.Filled.Tune, StemPreset.DRUMS),
    CompactStemControl("BASS", Stem.BASS, Icons.Filled.GraphicEq, StemPreset.RHYTHM),
    CompactStemControl("MUSIC", Stem.OTHER, Icons.Filled.MusicNote, StemPreset.INSTRUMENTAL),
)

private val CompactStemPresets = listOf(
    StemPreset.ALL to "ALL",
    StemPreset.INSTRUMENTAL to "INSTR",
    StemPreset.ACAPELLA to "ACAP",
    StemPreset.RHYTHM to "RHYTHM",
    StemPreset.DRUMS to "DRUMS",
)

@Composable
fun CompactStemsScreen(viewModel: MixerViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var selectedDeck by remember { mutableStateOf(DeckId.A) }

    BoxWithConstraints(modifier = Modifier.fillMaxSize().padding(DjDimens.pagePadding)) {
        val compact = maxHeight < 500.dp || maxWidth < 900.dp
        if (compact) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                CompactDeckSelector(selectedDeck = selectedDeck, onSelected = { selectedDeck = it })
                CompactStemDeck(
                    deck = selectedDeck,
                    state = state,
                    viewModel = viewModel,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                )
                OtherDeckSummary(
                    deck = if (selectedDeck == DeckId.A) DeckId.B else DeckId.A,
                    state = state,
                    onSelect = { selectedDeck = it },
                )
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CompactStemDeck(DeckId.A, state, viewModel, Modifier.weight(1f).fillMaxHeight())
                CompactStemDeck(DeckId.B, state, viewModel, Modifier.weight(1f).fillMaxHeight())
            }
        }
    }
}

@Composable
private fun CompactDeckSelector(selectedDeck: DeckId, onSelected: (DeckId) -> Unit) {
    Row(modifier = Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("STEMS", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.weight(1f))
        DeckId.entries.forEach { deck ->
            val accent = compactAccentFor(deck)
            FilterChip(
                selected = selectedDeck == deck,
                onClick = { onSelected(deck) },
                modifier = Modifier.height(48.dp),
                label = { Text("DECK ${deck.name}", style = MaterialTheme.typography.labelLarge) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = accent.copy(alpha = 0.2f),
                    selectedLabelColor = accent,
                ),
            )
        }
    }
}

@Composable
private fun CompactStemDeck(
    deck: DeckId,
    state: MixerUiState,
    viewModel: MixerViewModel,
    modifier: Modifier,
) {
    val accent = compactAccentFor(deck)
    val snapshot = state.snapshot.deck(deck)
    val track = if (deck == DeckId.A) "Midnight Pulse · 128.0 BPM" else "Electric Dreams · 124.0 BPM"

    Surface(
        modifier = modifier,
        color = DjPalette.surface,
        shape = RoundedCornerShape(DjDimens.panelRadius),
        border = androidx.compose.foundation.BorderStroke(1.dp, accent.copy(alpha = 0.36f)),
    ) {
        Column(modifier = Modifier.fillMaxSize().padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("DECK ${deck.name}", color = accent, style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.weight(1f))
                Text(track, style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.weight(1f))
                Text(
                    if (snapshot.isPlaying) "PLAYING" else "READY",
                    color = if (snapshot.isPlaying) DjPalette.success else DjPalette.textSecondary,
                    style = MaterialTheme.typography.labelSmall,
                )
            }
            Row(modifier = Modifier.fillMaxWidth().height(48.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                CompactStemPresets.forEach { (preset, label) ->
                    FilterChip(
                        selected = snapshot.preset == preset,
                        onClick = { viewModel.applyPreset(deck, preset) },
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        label = { Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = accent.copy(alpha = 0.2f),
                            selectedLabelColor = accent,
                        ),
                    )
                }
            }
            Row(modifier = Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                CompactStemControls.forEach { control ->
                    val active = (snapshot.preset.gains[control.stem] ?: 0f) > 0f
                    StemLayerButton(
                        control = control,
                        active = active,
                        accent = accent,
                        onClick = { viewModel.applyPreset(deck, control.soloPreset) },
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    )
                }
            }
        }
    }
}

@Composable
private fun StemLayerButton(
    control: CompactStemControl,
    active: Boolean,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    Surface(
        modifier = modifier
            .clickable(onClick = onClick)
            .semantics { contentDescription = "${control.label}, ${if (active) "activo" else "silenciado"}" },
        color = if (active) accent.copy(alpha = 0.15f) else DjPalette.background,
        shape = RoundedCornerShape(DjDimens.controlRadius),
        border = androidx.compose.foundation.BorderStroke(1.dp, if (active) accent.copy(alpha = 0.72f) else DjPalette.divider),
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Icon(control.icon, contentDescription = null, tint = if (active) accent else DjPalette.textMuted, modifier = Modifier.size(24.dp))
            Spacer(Modifier.height(5.dp))
            Text(control.label, color = if (active) accent else DjPalette.textSecondary, style = MaterialTheme.typography.labelLarge)
            Text(if (active) "ON" else "MUTED", color = DjPalette.textMuted, style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun OtherDeckSummary(deck: DeckId, state: MixerUiState, onSelect: (DeckId) -> Unit) {
    val accent = compactAccentFor(deck)
    val snapshot = state.snapshot.deck(deck)
    Surface(
        modifier = Modifier.fillMaxWidth().height(48.dp).clickable { onSelect(deck) },
        color = DjPalette.surface,
        shape = RoundedCornerShape(DjDimens.controlRadius),
        border = androidx.compose.foundation.BorderStroke(1.dp, DjPalette.divider),
    ) {
        Row(modifier = Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("DECK ${deck.name}", color = accent, style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.weight(1f))
            Text("${snapshot.preset.name} · tocar para editar", color = DjPalette.textSecondary, style = MaterialTheme.typography.labelSmall)
        }
    }
}

private fun compactAccentFor(deck: DeckId): Color = if (deck == DeckId.A) DjPalette.deckA else DjPalette.deckB
