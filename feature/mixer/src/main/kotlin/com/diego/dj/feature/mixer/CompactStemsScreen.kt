package com.diego.dj.feature.mixer

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.diego.dj.audio.api.DeckLoadState
import com.diego.dj.audio.api.DeckSnapshot
import com.diego.dj.designsystem.DjDimens
import com.diego.dj.designsystem.DjPalette
import com.diego.dj.designsystem.LocalDjLayout
import com.diego.dj.model.DeckId
import com.diego.dj.model.Stem
import com.diego.dj.model.StemPreset
import com.diego.dj.model.TrackId

private data class CompactStemControl(
    val label: String,
    val stem: Stem,
    val icon: ImageVector,
)

private val CompactStemControls = listOf(
    CompactStemControl("VOCAL", Stem.VOCALS, Icons.Filled.Mic),
    CompactStemControl("DRUMS", Stem.DRUMS, Icons.Filled.Tune),
    CompactStemControl("BASS", Stem.BASS, Icons.Filled.GraphicEq),
    CompactStemControl("MUSIC", Stem.OTHER, Icons.Filled.MusicNote),
)

private val CompactStemPresets = listOf(
    StemPreset.ALL to "ALL",
    StemPreset.INSTRUMENTAL to "INSTR",
    StemPreset.ACAPELLA to "ACAP",
    StemPreset.RHYTHM to "RHYTHM",
    StemPreset.DRUMS to "DRUMS",
)

@Composable
fun CompactStemsScreen(
    viewModel: MixerViewModel,
    titlesByTrackId: Map<TrackId, String> = emptyMap(),
    onOpenLibrary: () -> Unit = {},
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var selectedDeck by remember { mutableStateOf(DeckId.A) }

    BoxWithConstraints(modifier = Modifier.fillMaxSize().padding(LocalDjLayout.current.pagePadding)) {
        // Dos decks solo cuando cada uno conserva ancho utilizable; si no, un deck y resumen del otro.
        val compact = maxWidth < DUAL_STEM_DECK_MIN_WIDTH
        if (compact) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                CompactDeckSelector(selectedDeck = selectedDeck, onSelected = { selectedDeck = it })
                CompactStemDeck(
                    deck = selectedDeck,
                    state = state,
                    titlesByTrackId = titlesByTrackId,
                    viewModel = viewModel,
                    onOpenLibrary = onOpenLibrary,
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
                CompactStemDeck(DeckId.A, state, titlesByTrackId, viewModel, onOpenLibrary, Modifier.weight(1f).fillMaxHeight())
                CompactStemDeck(DeckId.B, state, titlesByTrackId, viewModel, onOpenLibrary, Modifier.weight(1f).fillMaxHeight())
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
    titlesByTrackId: Map<TrackId, String>,
    viewModel: MixerViewModel,
    onOpenLibrary: () -> Unit,
    modifier: Modifier,
) {
    val accent = compactAccentFor(deck)
    val snapshot = state.snapshot.deck(deck)

    Surface(
        modifier = modifier,
        color = DjPalette.surface,
        shape = RoundedCornerShape(DjDimens.panelRadius),
        border = androidx.compose.foundation.BorderStroke(1.dp, accent.copy(alpha = 0.36f)),
    ) {
        Column(modifier = Modifier.fillMaxSize().padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            DeckHeader(deck = deck, snapshot = snapshot, titlesByTrackId = titlesByTrackId, accent = accent)
            when {
                snapshot.trackId == null || snapshot.loadState == DeckLoadState.EMPTY ->
                    DeckNotice(
                        message = "Deck vacío",
                        detail = "Carga una pista o un set de stems desde LIBRARY",
                        actionLabel = "IR A LIBRARY",
                        onAction = onOpenLibrary,
                    )
                snapshot.loadState == DeckLoadState.LOADING ->
                    DeckNotice(message = "Cargando…", detail = "Preparando los decodificadores del deck")
                snapshot.loadState == DeckLoadState.ERROR ->
                    DeckNotice(
                        message = "No se pudo cargar la fuente",
                        detail = "Revisa que los cuatro stems compartan formato y duración",
                        actionLabel = "IR A LIBRARY",
                        onAction = onOpenLibrary,
                    )
                !snapshot.hasStems ->
                    DeckNotice(
                        message = "Pista sin stems",
                        detail = "Este deck reproduce el original. Importa y carga su set de stems desde LIBRARY para controlar capas.",
                        actionLabel = "IR A LIBRARY",
                        onAction = onOpenLibrary,
                    )
                else -> StemLayerControls(deck = deck, snapshot = snapshot, accent = accent, viewModel = viewModel)
            }
        }
    }
}

@Composable
private fun DeckHeader(
    deck: DeckId,
    snapshot: DeckSnapshot,
    titlesByTrackId: Map<TrackId, String>,
    accent: Color,
) {
    val title = snapshot.trackId?.let { trackId -> titlesByTrackId[trackId] }
        ?: snapshot.trackId?.let { "Track ${it.value}" }
        ?: "Sin pista"
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("DECK ${deck.name}", color = accent, style = MaterialTheme.typography.labelLarge)
        Spacer(Modifier.weight(1f))
        Text(title, style = MaterialTheme.typography.bodyMedium, maxLines = 1, modifier = Modifier.weight(2f, fill = false))
        Spacer(Modifier.weight(1f))
        Text(
            if (snapshot.isPlaying) "PLAYING" else "READY",
            color = if (snapshot.isPlaying) DjPalette.success else DjPalette.textSecondary,
            style = MaterialTheme.typography.labelSmall,
        )
    }
}

@Composable
private fun ColumnScope.DeckNotice(
    message: String,
    detail: String,
    actionLabel: String? = null,
    onAction: () -> Unit = {},
) {
    Column(
        modifier = Modifier.weight(1f).fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(Icons.Filled.LibraryMusic, contentDescription = null, tint = DjPalette.textMuted, modifier = Modifier.size(26.dp))
        Spacer(Modifier.height(6.dp))
        Text(message, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(4.dp))
        Text(
            detail,
            color = DjPalette.textSecondary,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(horizontal = 12.dp),
        )
        if (actionLabel != null) {
            Spacer(Modifier.height(6.dp))
            TextButton(onClick = onAction, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(actionLabel, color = DjPalette.deckA, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun ColumnScope.StemLayerControls(
    deck: DeckId,
    snapshot: DeckSnapshot,
    accent: Color,
    viewModel: MixerViewModel,
) {
    Row(modifier = Modifier.fillMaxWidth().height(48.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        CompactStemPresets.forEach { (preset, label) ->
            FilterChip(
                selected = snapshot.preset == preset && snapshot.stemGains.matchesPreset(preset),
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
            val gain = snapshot.stemGains[control.stem] ?: 1f
            StemLayerColumn(
                control = control,
                gain = gain,
                accent = accent,
                onToggle = { viewModel.toggleStem(deck, control.stem) },
                onGainChange = { value -> viewModel.setStemGain(deck, control.stem, value) },
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )
        }
    }
}

@Composable
private fun StemLayerColumn(
    control: CompactStemControl,
    gain: Float,
    accent: Color,
    onToggle: () -> Unit,
    onGainChange: (Float) -> Unit,
    modifier: Modifier,
) {
    val active = gain > 0f
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Surface(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clickable(onClick = onToggle)
                .semantics { contentDescription = "${control.label}, ${if (active) "activo" else "silenciado"}" },
            color = if (active) accent.copy(alpha = 0.15f) else DjPalette.background,
            shape = RoundedCornerShape(DjDimens.controlRadius),
            border = androidx.compose.foundation.BorderStroke(1.dp, if (active) accent.copy(alpha = 0.72f) else DjPalette.divider),
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Icon(control.icon, contentDescription = null, tint = if (active) accent else DjPalette.textMuted, modifier = Modifier.size(22.dp))
                Spacer(Modifier.height(4.dp))
                Text(control.label, color = if (active) accent else DjPalette.textSecondary, style = MaterialTheme.typography.labelLarge)
                Text(
                    if (active) "${(gain * 100).toInt()}%" else "MUTED",
                    color = DjPalette.textMuted,
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        }
        Slider(
            value = gain,
            onValueChange = onGainChange,
            modifier = Modifier
                .fillMaxWidth()
                .height(32.dp)
                .semantics { contentDescription = "Ganancia de ${control.label}" },
            colors = SliderDefaults.colors(
                thumbColor = if (active) accent else DjPalette.textPrimary,
                activeTrackColor = accent,
                inactiveTrackColor = DjPalette.divider,
            ),
        )
    }
}

@Composable
private fun OtherDeckSummary(deck: DeckId, state: MixerUiState, onSelect: (DeckId) -> Unit) {
    val accent = compactAccentFor(deck)
    val snapshot = state.snapshot.deck(deck)
    val summary = when {
        snapshot.trackId == null -> "Vacío · tocar para editar"
        !snapshot.hasStems -> "Original · tocar para editar"
        else -> "${snapshot.preset.name} · tocar para editar"
    }
    Surface(
        modifier = Modifier.fillMaxWidth().height(48.dp).clickable { onSelect(deck) },
        color = DjPalette.surface,
        shape = RoundedCornerShape(DjDimens.controlRadius),
        border = androidx.compose.foundation.BorderStroke(1.dp, DjPalette.divider),
    ) {
        Row(modifier = Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("DECK ${deck.name}", color = accent, style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.weight(1f))
            Text(summary, color = DjPalette.textSecondary, style = MaterialTheme.typography.labelSmall)
        }
    }
}

/** Un preset solo se marca activo si las ganancias confirmadas por el engine siguen su patrón. */
private fun Map<Stem, Float>.matchesPreset(preset: StemPreset): Boolean =
    Stem.entries.all { stem ->
        val target = preset.gains[stem] ?: 1f
        val actual = this[stem] ?: 1f
        if (target > 0f) actual > 0f else actual == 0f
    }

private val DUAL_STEM_DECK_MIN_WIDTH = 720.dp

private fun compactAccentFor(deck: DeckId): Color = if (deck == DeckId.A) DjPalette.deckA else DjPalette.deckB
