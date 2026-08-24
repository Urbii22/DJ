package com.diego.dj.feature.mixer

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Loop
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.diego.dj.designsystem.DjDimens
import com.diego.dj.designsystem.DjPalette
import com.diego.dj.designsystem.DjPanel
import com.diego.dj.designsystem.R
import com.diego.dj.model.DeckId
import com.diego.dj.model.SourceFrame
import com.diego.dj.model.StemPreset
import com.diego.dj.model.TrackId
import com.diego.dj.model.WaveformData

data class MixerTrackMetadata(
    val title: String,
    val artist: String?,
) {
    init {
        require(title.isNotBlank()) { "Mixer track title must not be blank" }
    }
}

internal fun resolveMixerTrackMetadata(
    trackId: TrackId?,
    metadataByTrackId: Map<TrackId, MixerTrackMetadata>,
): MixerTrackMetadata? = trackId?.let(metadataByTrackId::get)

private data class DeckDesign(
    val title: String,
    val artist: String,
    val bpm: String,
    val key: String,
    val pitch: String,
    val elapsed: String,
    val remaining: String,
    val cover: Int,
    val accent: Color,
    val phase: Int,
)

private val DeckA = DeckDesign(
    title = "Midnight Pulse",
    artist = "Luna Martinez",
    bpm = "128.0",
    key = "9A",
    pitch = "+1.2%",
    elapsed = "02:35",
    remaining = "-03:47",
    cover = R.drawable.cover_midnight_pulse,
    accent = DjPalette.deckA,
    phase = 3,
)

private val DeckB = DeckDesign(
    title = "Electric Dreams",
    artist = "Vektor Echo",
    bpm = "124.0",
    key = "8A",
    pitch = "-0.6%",
    elapsed = "01:48",
    remaining = "-04:21",
    cover = R.drawable.cover_electric_dreams,
    accent = DjPalette.deckB,
    phase = 11,
)

private data class ExpandedMixerControl(
    val deck: DeckId,
    val control: MixerControl,
)

@Composable
fun MixerScreen(
    viewModel: MixerViewModel,
    metadataByTrackId: Map<TrackId, MixerTrackMetadata> = emptyMap(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var expandedControl by remember { mutableStateOf<ExpandedMixerControl?>(null) }

    Surface(modifier = Modifier.fillMaxSize(), color = DjPalette.background) {
        Box(modifier = Modifier.fillMaxSize()) {
            androidx.compose.foundation.layout.BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val windowMode = resolveMixerWindowMode(maxWidth.value, maxHeight.value)
                val ultraCompact = maxHeight < 380.dp
                when (windowMode) {
                    MixerWindowMode.COMPACT_SINGLE -> {
                        var selectedDeck by remember { mutableStateOf(DeckId.A) }
                        Column(
                            modifier = Modifier.fillMaxSize().padding(DjDimens.pagePadding),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            SingleDeckSelector(selectedDeck = selectedDeck, onSelected = { selectedDeck = it })
                                CompactDeckPanel(
                                    deck = selectedDeck,
                                    state = uiState,
                                    viewModel = viewModel,
                                    metadataByTrackId = metadataByTrackId,
                                    modifier = Modifier.weight(1f).fillMaxWidth(),
                                ultraCompact = ultraCompact,
                            ) { control ->
                                expandedControl = ExpandedMixerControl(selectedDeck, control)
                            }
                            Crossfader(
                                value = uiState.snapshot.crossfader,
                                onValueChange = viewModel::setCrossfader,
                                modifier = Modifier.fillMaxWidth().height(48.dp),
                            )
                        }
                    }
                    MixerWindowMode.COMPACT_DUAL -> {
                        Column(modifier = Modifier.fillMaxSize().padding(DjDimens.pagePadding)) {
                            Row(
                                modifier = Modifier.weight(1f).fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                CompactDeckPanel(
                                    deck = DeckId.A,
                                    state = uiState,
                                    viewModel = viewModel,
                                    metadataByTrackId = metadataByTrackId,
                                    modifier = Modifier.weight(1f),
                                    ultraCompact = ultraCompact,
                                ) { control ->
                                    expandedControl = ExpandedMixerControl(DeckId.A, control)
                                }
                                CompactDeckPanel(
                                    deck = DeckId.B,
                                    state = uiState,
                                    viewModel = viewModel,
                                    metadataByTrackId = metadataByTrackId,
                                    modifier = Modifier.weight(1f),
                                    ultraCompact = ultraCompact,
                                ) { control ->
                                    expandedControl = ExpandedMixerControl(DeckId.B, control)
                                }
                            }
                            Crossfader(
                                value = uiState.snapshot.crossfader,
                                onValueChange = viewModel::setCrossfader,
                                modifier = Modifier.fillMaxWidth().height(48.dp),
                            )
                        }
                    }
                    MixerWindowMode.MEDIUM,
                    MixerWindowMode.EXPANDED,
                    -> {
                        val showEqualizer = windowMode == MixerWindowMode.EXPANDED
                        Column(modifier = Modifier.fillMaxSize().padding(DjDimens.pagePadding)) {
                            Row(
                                modifier = Modifier.weight(1f).fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                DeckPanel(DeckId.A, uiState, viewModel, metadataByTrackId, Modifier.weight(1f))
                                DeckPanel(DeckId.B, uiState, viewModel, metadataByTrackId, Modifier.weight(1f))
                                if (showEqualizer) {
                                    EqualizerPreview(Modifier.widthIn(min = 260.dp, max = 330.dp).fillMaxHeight())
                                }
                            }
                            Crossfader(
                                value = uiState.snapshot.crossfader,
                                onValueChange = viewModel::setCrossfader,
                                modifier = Modifier.fillMaxWidth().height(48.dp),
                            )
                        }
                    }
                }
            }

            expandedControl?.let { selection ->
                ExpandedControlOverlay(
                    deck = selection.deck,
                    control = selection.control,
                    value = uiState.controls.deck(selection.deck).value(selection.control),
                    accent = if (selection.deck == DeckId.A) DeckA.accent else DeckB.accent,
                    onValueChange = { value -> viewModel.setDeckControl(selection.deck, selection.control, value) },
                    onDismiss = { expandedControl = null },
                )
            }
        }
    }
}

@Composable
private fun DeckPanel(
    deck: DeckId,
    state: MixerUiState,
    viewModel: MixerViewModel,
    metadataByTrackId: Map<TrackId, MixerTrackMetadata>,
    modifier: Modifier = Modifier,
) {
    val design = if (deck == DeckId.A) DeckA else DeckB
    val snapshot = state.snapshot.deck(deck)
    val loadedTrack = resolveMixerTrackMetadata(snapshot.trackId, metadataByTrackId)
    val title = loadedTrack?.title ?: design.title
    val artist = loadedTrack?.artist ?: if (loadedTrack == null) design.artist else "Audio importado"
    val key = if (loadedTrack == null) design.key else "—"
    val bpm = if (loadedTrack == null) design.bpm else "—"
    val selectedPreset = snapshot.preset

    DjPanel(
        modifier = modifier,
        color = DjPalette.surface,
        borderColor = design.accent.copy(alpha = 0.32f),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "DECK ${deck.name}",
                    color = design.accent,
                    style = MaterialTheme.typography.labelLarge,
                )
                Spacer(Modifier.weight(1f))
                OutlinedButton(
                    onClick = { /* Sync is capability-gated until the engine milestone. */ },
                    modifier = Modifier.height(34.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = design.accent),
                    border = androidx.compose.foundation.BorderStroke(1.dp, design.accent.copy(alpha = 0.7f)),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp),
                ) {
                    Icon(Icons.Filled.Sync, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("SYNC", style = MaterialTheme.typography.labelSmall)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (loadedTrack == null) {
                    Image(
                        painter = painterResource(design.cover),
                        contentDescription = "Portada de $title",
                        modifier = Modifier.size(70.dp).clip(RoundedCornerShape(6.dp)),
                        contentScale = ContentScale.Crop,
                    )
                } else {
                    Surface(
                        modifier = Modifier.size(70.dp),
                        color = design.accent.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(6.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Filled.MusicNote, contentDescription = "Audio importado: $title", tint = design.accent, modifier = Modifier.size(32.dp))
                        }
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                    Text(artist ?: "Audio importado", color = DjPalette.textSecondary, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                    Spacer(Modifier.height(5.dp))
                    Text("$key · ${if (snapshot.isPlaying) "PLAYING" else "READY"}", color = design.accent, style = MaterialTheme.typography.labelSmall)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(bpm, style = MaterialTheme.typography.headlineSmall)
                    Text("BPM", color = DjPalette.textSecondary, style = MaterialTheme.typography.labelSmall)
                }
            }

            Waveform(
                modifier = Modifier.fillMaxWidth().height(72.dp),
                accent = design.accent,
                phase = design.phase,
                isPlaying = snapshot.isPlaying,
                sourceFrame = snapshot.sourceFrame,
                sourceFrameCount = snapshot.sourceFrameCount,
                waveform = snapshot.waveform,
                onSeek = { viewModel.seek(deck, it) },
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(formatElapsed(snapshot, design.elapsed), color = DjPalette.textSecondary, style = MaterialTheme.typography.labelSmall)
                Text(formatRemaining(snapshot, design.remaining), color = DjPalette.textSecondary, style = MaterialTheme.typography.labelSmall)
            }

            Row(horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically) {
                Button(
                    onClick = { viewModel.playPause(deck) },
                    modifier = Modifier.height(44.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = design.accent.copy(alpha = 0.2f),
                        contentColor = design.accent,
                    ),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 15.dp),
                ) {
                    Icon(
                        imageVector = if (snapshot.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = if (snapshot.isPlaying) "Pausar deck ${deck.name}" else "Reproducir deck ${deck.name}",
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(if (snapshot.isPlaying) "PAUSE" else "PLAY", style = MaterialTheme.typography.labelSmall)
                }
                OutlinedButton(
                    onClick = { viewModel.cue(deck) },
                    modifier = Modifier.height(44.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = DjPalette.textPrimary),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 18.dp),
                ) { Text("CUE", style = MaterialTheme.typography.labelSmall) }
                Spacer(Modifier.weight(1f))
                Text("LOOP", color = DjPalette.textMuted, style = MaterialTheme.typography.labelSmall)
                listOf("4", "8", "16").forEachIndexed { index, beats ->
                    FilterChip(
                        selected = index == 0,
                        onClick = { },
                        label = { Text(beats, style = MaterialTheme.typography.labelSmall) },
                        leadingIcon = if (index == 0) {
                            { Icon(Icons.Filled.Loop, contentDescription = null, modifier = Modifier.size(13.dp)) }
                        } else null,
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = design.accent.copy(alpha = 0.22f),
                            selectedLabelColor = design.accent,
                        ),
                    )
                }
            }

            androidx.compose.material3.HorizontalDivider(color = DjPalette.divider)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                Knob("LOW", 0.58f, design.accent)
                Knob("MID", 0.47f, design.accent)
                Knob("HIGH", 0.67f, design.accent)
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                StemButton("VOCAL", Icons.Filled.Mic, selectedPreset == StemPreset.ACAPELLA, design.accent) { viewModel.applyPreset(deck, StemPreset.ACAPELLA) }
                StemButton("BASS", Icons.Filled.GraphicEq, selectedPreset == StemPreset.RHYTHM, design.accent) { viewModel.applyPreset(deck, StemPreset.RHYTHM) }
                StemButton("DRUMS", Icons.Filled.Tune, selectedPreset == StemPreset.DRUMS, design.accent) { viewModel.applyPreset(deck, StemPreset.DRUMS) }
                StemButton("MUSIC", Icons.Filled.MusicNote, selectedPreset == StemPreset.INSTRUMENTAL, design.accent) { viewModel.applyPreset(deck, StemPreset.INSTRUMENTAL) }
            }
        }
    }
}

@Composable
private fun SingleDeckSelector(selectedDeck: DeckId, onSelected: (DeckId) -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        listOf(DeckId.A, DeckId.B).forEach { deck ->
            FilterChip(
                selected = selectedDeck == deck,
                onClick = { onSelected(deck) },
                modifier = Modifier.weight(1f).height(48.dp).semantics {
                    contentDescription = "Seleccionar deck ${deck.name}"
                },
                label = { Text("DECK ${deck.name}", style = MaterialTheme.typography.labelSmall) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = if (deck == DeckId.A) DjPalette.deckA.copy(alpha = 0.18f) else DjPalette.deckB.copy(alpha = 0.18f),
                    selectedLabelColor = if (deck == DeckId.A) DjPalette.deckA else DjPalette.deckB,
                ),
            )
        }
    }
}

@Composable
private fun CompactDeckPanel(
    deck: DeckId,
    state: MixerUiState,
    viewModel: MixerViewModel,
    metadataByTrackId: Map<TrackId, MixerTrackMetadata>,
    modifier: Modifier = Modifier,
    ultraCompact: Boolean = false,
    onExpandControl: (MixerControl) -> Unit,
) {
    val design = if (deck == DeckId.A) DeckA else DeckB
    val snapshot = state.snapshot.deck(deck)
    val loadedTrack = resolveMixerTrackMetadata(snapshot.trackId, metadataByTrackId)
    val title = loadedTrack?.title ?: design.title
    val artist = loadedTrack?.artist ?: if (loadedTrack == null) design.artist else "Audio importado"
    val key = if (loadedTrack == null) design.key else "—"
    val bpm = if (loadedTrack == null) design.bpm else "—"
    val pitch = if (loadedTrack == null) design.pitch else "—"
    val selectedPreset = snapshot.preset
    val controls = state.controls.deck(deck)

    Surface(
        modifier = modifier.fillMaxHeight(),
        color = DjPalette.surface,
        shape = RoundedCornerShape(DjDimens.panelRadius),
        border = androidx.compose.foundation.BorderStroke(1.dp, design.accent.copy(alpha = 0.32f)),
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = if (ultraCompact) 4.dp else 6.dp, vertical = if (ultraCompact) 2.dp else 4.dp),
            verticalArrangement = Arrangement.spacedBy(if (ultraCompact) 0.dp else 3.dp),
        ) {
            Row(modifier = Modifier.fillMaxWidth().height(if (ultraCompact) 20.dp else 24.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("DECK ${deck.name}", color = design.accent, style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.weight(1f))
                OutlinedButton(
                    onClick = { },
                    enabled = false,
                    modifier = Modifier.height(if (ultraCompact) 20.dp else 24.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = design.accent),
                    border = androidx.compose.foundation.BorderStroke(1.dp, design.accent.copy(alpha = 0.7f)),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 6.dp),
                ) {
                    Icon(Icons.Filled.Sync, contentDescription = null, modifier = Modifier.size(11.dp))
                    Spacer(Modifier.width(3.dp))
                    Text("SYNC", style = MaterialTheme.typography.labelSmall)
                }
            }
            Row(modifier = Modifier.fillMaxWidth().height(if (ultraCompact) 32.dp else 40.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (loadedTrack == null) {
                    Image(
                        painter = painterResource(design.cover),
                        contentDescription = "Portada de $title",
                        modifier = Modifier.size(if (ultraCompact) 32.dp else 40.dp).clip(RoundedCornerShape(4.dp)),
                        contentScale = ContentScale.Crop,
                    )
                } else {
                    Surface(
                        modifier = Modifier.size(if (ultraCompact) 32.dp else 40.dp),
                        color = design.accent.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(4.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Filled.MusicNote, contentDescription = "Audio importado: $title", tint = design.accent, modifier = Modifier.size(if (ultraCompact) 17.dp else 22.dp))
                        }
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                    Text(artist ?: "Audio importado", color = DjPalette.textSecondary, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                    Text("$key · ${if (snapshot.isPlaying) "PLAYING" else "READY"}", color = design.accent, style = MaterialTheme.typography.labelSmall)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(bpm, style = MaterialTheme.typography.labelLarge)
                    Text("BPM · $pitch", color = design.accent, style = MaterialTheme.typography.labelSmall, fontSize = 7.sp)
                }
            }
            Waveform(
                modifier = Modifier.fillMaxWidth().height(if (ultraCompact) 30.dp else 42.dp),
                accent = design.accent,
                phase = design.phase,
                isPlaying = snapshot.isPlaying,
                sourceFrame = snapshot.sourceFrame,
                sourceFrameCount = snapshot.sourceFrameCount,
                waveform = snapshot.waveform,
                onSeek = { viewModel.seek(deck, it) },
            )
            Row(modifier = Modifier.fillMaxWidth().height(if (ultraCompact) 10.dp else 12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(formatElapsed(snapshot, design.elapsed), color = DjPalette.textSecondary, style = MaterialTheme.typography.labelSmall)
                Text("$key  •  ${formatRemaining(snapshot, design.remaining)}", color = DjPalette.textSecondary, style = MaterialTheme.typography.labelSmall)
            }
            Row(modifier = Modifier.fillMaxWidth().height(48.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                CompactTransportButton(
                    label = if (snapshot.isPlaying) "PAUSE" else "PLAY",
                    icon = if (snapshot.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    accent = design.accent,
                    contentDescription = if (snapshot.isPlaying) "Pausar deck ${deck.name}" else "Reproducir deck ${deck.name}",
                    onClick = { viewModel.playPause(deck) },
                )
                CompactTransportButton(
                    label = "CUE",
                    icon = null,
                    accent = design.accent,
                    contentDescription = "Cue deck ${deck.name}, volver al inicio",
                    onClick = { viewModel.cue(deck) },
                )
                Spacer(Modifier.weight(1f))
                Text("LOOP", color = DjPalette.textMuted, style = MaterialTheme.typography.labelSmall, fontSize = 7.sp)
                listOf("4", "8", "16").forEach { beats ->
                    Surface(
                        modifier = Modifier.size(width = 28.dp, height = 28.dp),
                        color = DjPalette.background,
                        shape = RoundedCornerShape(4.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, DjPalette.divider),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(beats, color = DjPalette.textMuted, style = MaterialTheme.typography.labelSmall, fontSize = 8.sp)
                        }
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().height(48.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MixerControl.entries.forEach { control ->
                    InteractiveMiniKnob(
                        label = control.name,
                        value = controls.value(control),
                        accent = design.accent,
                        modifier = Modifier.weight(1f),
                        onValueChange = { value -> viewModel.setDeckControl(deck, control, value) },
                        onExpand = { onExpandControl(control) },
                    )
                }
            }
            Row(modifier = Modifier.fillMaxWidth().height(48.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                CompactStemButton("VOC", Icons.Filled.Mic, selectedPreset == StemPreset.ACAPELLA, design.accent) { viewModel.applyPreset(deck, StemPreset.ACAPELLA) }
                CompactStemButton("DRM", Icons.Filled.Tune, selectedPreset == StemPreset.DRUMS, design.accent) { viewModel.applyPreset(deck, StemPreset.DRUMS) }
                CompactStemButton("BAS", Icons.Filled.GraphicEq, selectedPreset == StemPreset.RHYTHM, design.accent) { viewModel.applyPreset(deck, StemPreset.RHYTHM) }
                CompactStemButton("MUS", Icons.Filled.MusicNote, selectedPreset == StemPreset.INSTRUMENTAL, design.accent) { viewModel.applyPreset(deck, StemPreset.INSTRUMENTAL) }
            }
        }
    }
}

@Composable
private fun CompactTransportButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector?,
    accent: Color,
    contentDescription: String,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .height(48.dp)
            .width(70.dp)
            .clickable(enabled = enabled, onClick = onClick)
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier.width(64.dp).height(30.dp),
            color = if (enabled) accent.copy(alpha = 0.18f) else DjPalette.background,
            shape = RoundedCornerShape(5.dp),
            border = androidx.compose.foundation.BorderStroke(
                1.dp,
                if (enabled) accent.copy(alpha = 0.7f) else DjPalette.divider,
            ),
        ) {
            Row(
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (icon != null) {
                    Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(13.dp))
                    Spacer(Modifier.width(3.dp))
                }
                Text(
                    label,
                    color = if (enabled) accent else DjPalette.textMuted,
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 8.sp,
                )
            }
        }
    }
}

@Composable
private fun InteractiveMiniKnob(
    label: String,
    value: Float,
    accent: Color,
    modifier: Modifier = Modifier,
    onValueChange: (Float) -> Unit,
    onExpand: () -> Unit,
) {
    val latestValue by rememberUpdatedState(value)
    val latestOnValueChange by rememberUpdatedState(onValueChange)
    val dbValue = normalizedControlToDb(value)
    val formattedValue = if (dbValue >= 0f) "+%.1f dB".format(dbValue) else "%.1f dB".format(dbValue)

    Box(
        modifier = modifier
            .height(48.dp)
            .clickable(onClick = onExpand)
            .pointerInput(Unit) {
                var dragValue = latestValue
                detectVerticalDragGestures(
                    onDragStart = { dragValue = latestValue },
                    onVerticalDrag = { change, dragAmount ->
                        change.consume()
                        dragValue = (dragValue - dragAmount / CONTROL_DRAG_DISTANCE).coerceIn(0f, 1f)
                        latestOnValueChange(dragValue)
                    },
                )
            }
            .semantics {
                contentDescription = "$label deck, control de prototipo"
                stateDescription = formattedValue
                progressBarRangeInfo = ProgressBarRangeInfo(value, 0f..1f, 23)
                setProgress { requestedValue ->
                    latestOnValueChange(requestedValue.coerceIn(0f, 1f))
                    true
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Text(label, color = DjPalette.textSecondary, style = MaterialTheme.typography.labelSmall, fontSize = 7.sp, lineHeight = 8.sp)
            CircularProgressIndicator(
                progress = { value },
                modifier = Modifier.size(20.dp),
                color = accent,
                trackColor = DjPalette.surfaceStrong,
                strokeWidth = 2.dp,
            )
            Text(formattedValue, color = accent, style = MaterialTheme.typography.labelSmall, fontSize = 6.sp, lineHeight = 7.sp)
        }
    }
}

@Composable
private fun ExpandedControlOverlay(
    deck: DeckId,
    control: MixerControl,
    value: Float,
    accent: Color,
    onValueChange: (Float) -> Unit,
    onDismiss: () -> Unit,
) {
    val latestValue by rememberUpdatedState(value)
    val latestOnValueChange by rememberUpdatedState(onValueChange)
    val dbValue = normalizedControlToDb(value)
    val formattedValue = if (dbValue >= 0f) "+%.1f dB".format(dbValue) else "%.1f dB".format(dbValue)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.72f))
            .clickable(onClick = onDismiss)
            .semantics { contentDescription = "Cerrar control ampliado" },
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier
                .width(300.dp)
                .height(270.dp)
                .clickable(onClick = { }),
            color = DjPalette.surface,
            shape = RoundedCornerShape(10.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, accent.copy(alpha = 0.72f)),
        ) {
            Column(
                modifier = Modifier.fillMaxSize().padding(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text("DECK ${deck.name} · ${control.name}", color = accent, style = MaterialTheme.typography.titleMedium)
                        Text("ARRASTRA ARRIBA / ABAJO", color = DjPalette.textSecondary, style = MaterialTheme.typography.labelSmall)
                    }
                    Spacer(Modifier.weight(1f))
                    IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Filled.Close, contentDescription = "Cerrar", tint = DjPalette.textSecondary)
                    }
                }
                Box(
                    modifier = Modifier
                        .size(132.dp)
                        .pointerInput(Unit) {
                            var dragValue = latestValue
                            detectVerticalDragGestures(
                                onDragStart = { dragValue = latestValue },
                                onVerticalDrag = { change, dragAmount ->
                                    change.consume()
                                    dragValue = (dragValue - dragAmount / EXPANDED_CONTROL_DRAG_DISTANCE).coerceIn(0f, 1f)
                                    latestOnValueChange(dragValue)
                                },
                            )
                        }
                        .semantics {
                            contentDescription = "${control.name} deck ${deck.name}"
                            stateDescription = formattedValue
                            progressBarRangeInfo = ProgressBarRangeInfo(value, 0f..1f, 23)
                            setProgress { requestedValue ->
                                latestOnValueChange(requestedValue.coerceIn(0f, 1f))
                                true
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(
                        progress = { value },
                        modifier = Modifier.fillMaxSize(),
                        color = accent,
                        trackColor = DjPalette.surfaceStrong,
                        strokeWidth = 10.dp,
                    )
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(control.name, color = DjPalette.textSecondary, style = MaterialTheme.typography.labelLarge)
                        Text(formattedValue, color = accent, style = MaterialTheme.typography.headlineSmall)
                    }
                }
                Spacer(Modifier.weight(1f))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = { onValueChange((value - CONTROL_TAP_STEP).coerceAtLeast(0f)) },
                        modifier = Modifier.weight(1f).height(48.dp),
                    ) { Text("−1 dB", style = MaterialTheme.typography.labelSmall) }
                    OutlinedButton(
                        onClick = { onValueChange(0.5f) },
                        modifier = Modifier.weight(1f).height(48.dp),
                    ) { Text("0 dB", style = MaterialTheme.typography.labelSmall) }
                    OutlinedButton(
                        onClick = { onValueChange((value + CONTROL_TAP_STEP).coerceAtMost(1f)) },
                        modifier = Modifier.weight(1f).height(48.dp),
                    ) { Text("+1 dB", style = MaterialTheme.typography.labelSmall) }
                }
            }
        }
    }
}

private const val CONTROL_TAP_STEP = 1f / 24f
private const val CONTROL_DRAG_DISTANCE = 140f
private const val EXPANDED_CONTROL_DRAG_DISTANCE = 280f

@Composable
private fun CompactStemButton(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, selected: Boolean, accent: Color, onClick: () -> Unit) {
    Box(
        modifier = Modifier.size(48.dp).clickable(onClick = onClick).semantics { contentDescription = "$label, ${if (selected) "seleccionado" else "disponible"}" },
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier.height(30.dp).width(38.dp),
            color = if (selected) accent.copy(alpha = 0.2f) else DjPalette.surfaceStrong,
            shape = RoundedCornerShape(5.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, if (selected) accent else DjPalette.divider),
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Icon(icon, contentDescription = null, tint = if (selected) accent else DjPalette.textSecondary, modifier = Modifier.size(11.dp))
                Text(label, color = if (selected) accent else DjPalette.textSecondary, style = MaterialTheme.typography.labelSmall, fontSize = 7.sp)
            }
        }
    }
}

@Composable
private fun Crossfader(value: Float, onValueChange: (Float) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier = modifier.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("A", color = DjPalette.deckA, style = MaterialTheme.typography.titleMedium)
        Slider(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier
                .weight(1f)
                .graphicsLayer { scaleY = 0.46f }
                .semantics { contentDescription = "Crossfader, valor ${(value * 100).toInt()} por ciento" },
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = DjPalette.deckB,
                inactiveTrackColor = DjPalette.deckA,
            ),
        )
        Text("B", color = DjPalette.deckB, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun RowScope.StemButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        modifier = Modifier.weight(1f).semantics { contentDescription = "$label, ${if (selected) "seleccionado" else "disponible"}" },
        label = { Text(label, style = MaterialTheme.typography.labelSmall) },
        leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(15.dp)) },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = accent.copy(alpha = 0.18f),
            selectedLabelColor = accent,
            selectedLeadingIconColor = accent,
        ),
    )
}

@Composable
private fun Knob(label: String, progress: Float, accent: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(48.dp)) {
            CircularProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxSize(),
                color = accent,
                trackColor = DjPalette.surfaceStrong,
                strokeWidth = 3.dp,
            )
            Surface(
                modifier = Modifier.size(37.dp),
                shape = CircleShape,
                color = DjPalette.background,
                border = androidx.compose.foundation.BorderStroke(1.dp, DjPalette.divider),
            ) { Box(Modifier.fillMaxSize()) }
        }
        Text(label, color = DjPalette.textSecondary, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun Waveform(
    modifier: Modifier,
    accent: Color,
    phase: Int,
    isPlaying: Boolean,
    sourceFrame: SourceFrame,
    sourceFrameCount: Long,
    waveform: WaveformData?,
    onSeek: (SourceFrame) -> Unit,
) {
    val actualLevels = waveform?.levels?.takeIf { it.isNotEmpty() && sourceFrameCount > 0L }
    val bars = remember(phase, actualLevels) {
        actualLevels ?: List(112) { index ->
            val coarse = ((index * 29 + phase * 13) % 100) / 100f
            val fine = ((index * 17 + phase * 31) % 60) / 100f
            0.12f + ((coarse * 0.62f + fine * 0.38f) * 0.82f)
        }
    }
    val hasCanonicalPosition = actualLevels != null && sourceFrameCount > 0L
    val scrollFraction = remember(phase) { Animatable(0f) }

    LaunchedEffect(isPlaying, hasCanonicalPosition) {
        if (isPlaying && !hasCanonicalPosition) {
            while (true) {
                scrollFraction.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(WAVEFORM_SCROLL_DURATION_MS, easing = LinearEasing),
                )
                scrollFraction.snapTo(0f)
            }
        } else {
            scrollFraction.snapTo(0f)
        }
    }

    val positionFraction = if (hasCanonicalPosition) {
        (sourceFrame.value.toDouble() / sourceFrameCount.toDouble()).toFloat().coerceIn(0f, 1f)
    } else {
        scrollFraction.value / WAVEFORM_SCROLL_BARS * bars.size
    }
    val waveformModifier = modifier
        .pointerInput(sourceFrameCount, actualLevels) {
            awaitPointerEventScope {
                while (true) {
                    val down = awaitPointerEvent().changes.firstOrNull { it.pressed && !it.previousPressed }
                        ?: continue
                    down.consume()
                    var lastPosition = down.position
                    while (true) {
                        val change = awaitPointerEvent().changes.firstOrNull() ?: break
                        lastPosition = change.position
                        if (change.pressed) {
                            change.consume()
                        } else {
                            if (sourceFrameCount > 0L) {
                                val fraction = (lastPosition.x / size.width).coerceIn(0f, 1f)
                                onSeek(SourceFrame((fraction * sourceFrameCount).toLong()))
                            }
                            break
                        }
                    }
                }
            }
        }
        .semantics {
            val progress = if (sourceFrameCount > 0L) positionFraction else 0f
            contentDescription = "Waveform, arrastra para buscar"
            stateDescription = "${formatTime(sourceFrame.value, sourceFrameCount, waveform?.sampleRate ?: 0)}"
            progressBarRangeInfo = ProgressBarRangeInfo(progress, 0f..1f, 100)
            setProgress { requestedValue ->
                if (sourceFrameCount <= 0L) return@setProgress false
                onSeek(SourceFrame((requestedValue.coerceIn(0f, 1f) * sourceFrameCount).toLong()))
                true
            }
        }

    Canvas(modifier = waveformModifier) {
        val center = size.height / 2f
        val step = size.width / bars.size
        val cursorX = size.width * WAVEFORM_CURSOR_FRACTION
        val scrollDistance = if (hasCanonicalPosition) size.width else step * WAVEFORM_SCROLL_BARS
        drawLine(
            color = accent.copy(alpha = 0.18f),
            start = androidx.compose.ui.geometry.Offset(0f, center),
            end = androidx.compose.ui.geometry.Offset(size.width, center),
            strokeWidth = 1f,
        )
        bars.forEachIndexed { index, height ->
            val rawX = step * index + step / 2f - positionFraction * scrollDistance + if (hasCanonicalPosition) cursorX else 0f
            val x = ((rawX % size.width) + size.width) % size.width
            val half = (size.height - 6f) * height / 2f
            drawLine(
                color = accent.copy(alpha = if (x <= cursorX) 0.95f else 0.25f),
                start = androidx.compose.ui.geometry.Offset(x, center - half),
                end = androidx.compose.ui.geometry.Offset(x, center + half),
                strokeWidth = 1.6f,
                cap = StrokeCap.Round,
            )
        }
        drawLine(
            color = Color.White,
            start = androidx.compose.ui.geometry.Offset(cursorX, 4f),
            end = androidx.compose.ui.geometry.Offset(cursorX, size.height - 4f),
            strokeWidth = 1.5f,
        )
    }
}

private fun formatElapsed(snapshot: com.diego.dj.audio.api.DeckSnapshot, fallback: String): String =
    if (snapshot.sourceFrameCount > 0L && snapshot.sourceSampleRate > 0) {
        formatTime(snapshot.sourceFrame.value, snapshot.sourceFrameCount, snapshot.sourceSampleRate)
    } else fallback

private fun formatRemaining(snapshot: com.diego.dj.audio.api.DeckSnapshot, fallback: String): String =
    if (snapshot.sourceFrameCount > 0L && snapshot.sourceSampleRate > 0) {
        "-${formatTime((snapshot.sourceFrameCount - snapshot.sourceFrame.value).coerceAtLeast(0L), snapshot.sourceFrameCount, snapshot.sourceSampleRate)}"
    } else fallback

private fun formatTime(frame: Long, frameCount: Long, sampleRate: Int): String {
    if (sampleRate <= 0) return "00:00"
    val seconds = (frame / sampleRate).coerceAtLeast(0L)
    return "%02d:%02d".format(seconds / 60L, seconds % 60L)
}

private const val WAVEFORM_SCROLL_DURATION_MS = 1_800
private const val WAVEFORM_SCROLL_BARS = 24f
private const val WAVEFORM_CURSOR_FRACTION = 0.5f

@Composable
private fun EqualizerPreview(modifier: Modifier) {
    val bands = listOf("SUB", "BASS", "LOW\nMID", "MID", "HIGH\nMID", "TREBLE")
    val values = listOf(0.78f, 0.36f, 0.42f, 0.62f, 0.4f, 0.65f)
    DjPanel(modifier = modifier, color = DjPalette.surface, borderColor = DjPalette.deckA.copy(alpha = 0.25f)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("EQUALIZER", color = DjPalette.deckA, style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.width(5.dp))
            Surface(Modifier.size(6.dp), CircleShape, color = DjPalette.deckA) {}
            Spacer(Modifier.weight(1f))
            Icon(Icons.Filled.GraphicEq, contentDescription = "Ecualizador", tint = DjPalette.textSecondary)
        }
        Spacer(Modifier.height(15.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            bands.forEachIndexed { index, band ->
                EqPreviewBand(band, values[index], if (index == 0) DjPalette.deckA else DjPalette.deckA.copy(alpha = 0.86f))
            }
        }
        Spacer(Modifier.height(12.dp))
        androidx.compose.material3.HorizontalDivider(color = DjPalette.divider)
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("PRESET", color = DjPalette.textSecondary, style = MaterialTheme.typography.labelSmall)
            Spacer(Modifier.weight(1f))
            Text("CUSTOM", color = DjPalette.textPrimary, style = MaterialTheme.typography.labelLarge)
        }
        Spacer(Modifier.height(9.dp))
        OutlinedButton(
            onClick = { },
            modifier = Modifier.fillMaxWidth().height(38.dp),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = DjPalette.deckA),
        ) { Text("ON", style = MaterialTheme.typography.labelSmall) }
    }
}

@Composable
private fun EqPreviewBand(label: String, value: Float, accent: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(31.dp)) {
        Text(label, color = DjPalette.textSecondary, style = MaterialTheme.typography.labelSmall, lineHeight = 11.sp)
        Spacer(Modifier.height(7.dp))
        Box(modifier = Modifier.height(180.dp).width(18.dp).background(DjPalette.background, RoundedCornerShape(4.dp)).border(1.dp, DjPalette.divider, RoundedCornerShape(4.dp)), contentAlignment = Alignment.BottomCenter) {
            Box(Modifier.fillMaxWidth().fillMaxHeight(value).background(accent.copy(alpha = 0.85f), RoundedCornerShape(4.dp)))
            Surface(Modifier.size(24.dp, 16.dp), RoundedCornerShape(4.dp), color = DjPalette.surfaceStrong, border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.7f))) {}
        }
        Spacer(Modifier.height(5.dp))
        Text("0", color = DjPalette.textMuted, style = MaterialTheme.typography.labelSmall)
    }
}
