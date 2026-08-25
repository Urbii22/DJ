package com.diego.dj.feature.mixer

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.diego.dj.audio.api.EngineSnapshot
import com.diego.dj.designsystem.DjDimens
import com.diego.dj.designsystem.DjPalette
import com.diego.dj.designsystem.DjPanel
import com.diego.dj.designsystem.LocalDjLayout
import com.diego.dj.designsystem.R
import com.diego.dj.model.DeckId
import com.diego.dj.model.SourceFrame
import com.diego.dj.model.StemPreset
import com.diego.dj.model.TrackId
import com.diego.dj.model.WaveformData
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow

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
    trackOptions: List<MixerTrackOption> = emptyList(),
    onLoadTrack: (DeckId, MixerTrackOption) -> Unit = { _, _ -> },
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var expandedControl by remember { mutableStateOf<ExpandedMixerControl?>(null) }

    Surface(modifier = Modifier.fillMaxSize(), color = DjPalette.background) {
        Box(modifier = Modifier.fillMaxSize()) {
            androidx.compose.foundation.layout.BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val fontScale = LocalDensity.current.fontScale
                val pagePadding = LocalDjLayout.current.pagePadding
                val windowMode = resolveMixerWindowMode(maxWidth.value, maxHeight.value)
                val innerWidth = (maxWidth - pagePadding * 2).coerceAtLeast(0.dp)
                val innerHeight = (maxHeight - pagePadding * 2).coerceAtLeast(0.dp)
                when (windowMode) {
                    MixerWindowMode.COMPACT_SINGLE -> {
                        var selectedDeck by remember { mutableStateOf(DeckId.A) }
                        val deckHeight = innerHeight - SELECTOR_HEIGHT - CROSSFADER_HEIGHT - SECTION_SPACING * 2
                        val metrics = resolveMixerDeckMetrics(deckHeight.value, innerWidth.value, fontScale)
                        Column(
                            modifier = Modifier.fillMaxSize().padding(pagePadding),
                            verticalArrangement = Arrangement.spacedBy(SECTION_SPACING),
                        ) {
                            SingleDeckSelector(selectedDeck = selectedDeck, onSelected = { selectedDeck = it })
                            CompactDeckPanel(
                                deck = selectedDeck,
                                state = uiState,
                                viewModel = viewModel,
                                metadataByTrackId = metadataByTrackId,
                                modifier = Modifier.weight(1f).fillMaxWidth(),
                                metrics = metrics,
                                trackOptions = trackOptions,
                                onLoadTrack = onLoadTrack,
                            ) { control ->
                                expandedControl = ExpandedMixerControl(selectedDeck, control)
                            }
                            Crossfader(
                                value = uiState.snapshot.crossfader,
                                onValueChange = viewModel::setCrossfader,
                                modifier = Modifier.fillMaxWidth().height(CROSSFADER_HEIGHT),
                            )
                        }
                    }
                    MixerWindowMode.COMPACT_DUAL -> {
                        val deckHeight = innerHeight - CROSSFADER_HEIGHT - SECTION_SPACING
                        val deckWidth = (innerWidth - SECTION_SPACING) / 2
                        val metrics = resolveMixerDeckMetrics(deckHeight.value, deckWidth.value, fontScale)
                        Column(
                            modifier = Modifier.fillMaxSize().padding(pagePadding),
                            verticalArrangement = Arrangement.spacedBy(SECTION_SPACING),
                        ) {
                            Row(
                                modifier = Modifier.weight(1f).fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(SECTION_SPACING),
                            ) {
                                CompactDeckPanel(
                                    deck = DeckId.A,
                                    state = uiState,
                                    viewModel = viewModel,
                                    metadataByTrackId = metadataByTrackId,
                                    modifier = Modifier.weight(1f),
                                    metrics = metrics,
                                    trackOptions = trackOptions,
                                    onLoadTrack = onLoadTrack,
                                ) { control ->
                                    expandedControl = ExpandedMixerControl(DeckId.A, control)
                                }
                                CompactDeckPanel(
                                    deck = DeckId.B,
                                    state = uiState,
                                    viewModel = viewModel,
                                    metadataByTrackId = metadataByTrackId,
                                    modifier = Modifier.weight(1f),
                                    metrics = metrics,
                                    trackOptions = trackOptions,
                                    onLoadTrack = onLoadTrack,
                                ) { control ->
                                    expandedControl = ExpandedMixerControl(DeckId.B, control)
                                }
                            }
                            Crossfader(
                                value = uiState.snapshot.crossfader,
                                onValueChange = viewModel::setCrossfader,
                                modifier = Modifier.fillMaxWidth().height(CROSSFADER_HEIGHT),
                            )
                        }
                    }
                    MixerWindowMode.MEDIUM,
                    MixerWindowMode.EXPANDED,
                    -> {
                        val showEqualizer = windowMode == MixerWindowMode.EXPANDED
                        Column(
                            modifier = Modifier.fillMaxSize().padding(pagePadding),
                            verticalArrangement = Arrangement.spacedBy(SECTION_SPACING),
                        ) {
                            Row(
                                modifier = Modifier.weight(1f).fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                DeckPanel(DeckId.A, uiState, viewModel, metadataByTrackId, Modifier.weight(1f), trackOptions, onLoadTrack) { control ->
                                    expandedControl = ExpandedMixerControl(DeckId.A, control)
                                }
                                DeckPanel(DeckId.B, uiState, viewModel, metadataByTrackId, Modifier.weight(1f), trackOptions, onLoadTrack) { control ->
                                    expandedControl = ExpandedMixerControl(DeckId.B, control)
                                }
                                if (showEqualizer) {
                                    EqualizerPreview(
                                        Modifier
                                            .widthIn(min = 220.dp, max = 330.dp)
                                            .weight(EQUALIZER_WEIGHT)
                                            .fillMaxHeight(),
                                        onResetDecks = viewModel::resetDeckControls,
                                    )
                                }
                            }
                            Crossfader(
                                value = uiState.snapshot.crossfader,
                                onValueChange = viewModel::setCrossfader,
                                modifier = Modifier.fillMaxWidth().height(CROSSFADER_HEIGHT),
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
    trackOptions: List<MixerTrackOption> = emptyList(),
    onLoadTrack: (DeckId, MixerTrackOption) -> Unit = { _, _ -> },
    onExpandControl: (MixerControl) -> Unit = {},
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
                    // Sync queda deshabilitado hasta el hito de beatgrid/sync (M10-M11): sin
                    // tiempo musical verificable no se activa sync (regla del proyecto).
                    onClick = { },
                    enabled = false,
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
                DeckTrackHeadline(
                    deck = deck,
                    title = title,
                    artist = artist ?: "Audio importado",
                    statusText = "$key · ${if (snapshot.isPlaying) "PLAYING" else "READY"}",
                    accent = design.accent,
                    options = trackOptions,
                    titleStyle = MaterialTheme.typography.titleMedium,
                    detailStyle = MaterialTheme.typography.bodyMedium,
                    onSelectTrack = { option -> onLoadTrack(deck, option) },
                    modifier = Modifier.weight(1f),
                )
                Column(horizontalAlignment = Alignment.End) {
                    Text(bpm, style = MaterialTheme.typography.headlineSmall)
                    Text("BPM", color = DjPalette.textSecondary, style = MaterialTheme.typography.labelSmall)
                }
            }

            Waveform(
                modifier = Modifier.fillMaxWidth().height(72.dp),
                accent = design.accent,
                phase = design.phase,
                deck = deck,
                positions = viewModel.positions,
                isPlaying = snapshot.isPlaying,
                sourceFrameCount = snapshot.sourceFrameCount,
                waveform = snapshot.waveform,
                onSeek = { viewModel.seek(deck, it) },
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                DeckPositionText(viewModel.positions, deck, design.elapsed, remaining = false)
                DeckPositionText(viewModel.positions, deck, design.remaining, remaining = true)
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
                // Los loops por beats requieren beatgrid y soporte sample-accurate del engine
                // (hito M14): hasta entonces se muestran deshabilitados, sin selección fingida.
                listOf("4", "8", "16").forEach { beats ->
                    FilterChip(
                        selected = false,
                        enabled = false,
                        onClick = { },
                        label = { Text(beats, style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier.semantics {
                            contentDescription = "Loop de $beats beats, disponible tras el análisis de beatgrid"
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = design.accent.copy(alpha = 0.22f),
                            selectedLabelColor = design.accent,
                        ),
                    )
                }
            }

            androidx.compose.material3.HorizontalDivider(color = DjPalette.divider)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                MixerControl.entries.forEach { control ->
                    InteractiveMiniKnob(
                        deck = deck,
                        control = control,
                        value = state.controls.deck(deck).value(control),
                        accent = design.accent,
                        modifier = Modifier.weight(1f),
                        height = DECK_PANEL_KNOB_HEIGHT,
                        onValueChange = { value -> viewModel.setDeckControl(deck, control, value) },
                        onExpand = { onExpandControl(control) },
                    )
                }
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

/**
 * Identidad de la pista cargada y, al tocarla, el selector de biblioteca del deck. La misma accion
 * sigue existiendo en LIBRARY con botones A/B: aqui es un atajo visible, nunca la unica via.
 */
@Composable
private fun DeckTrackHeadline(
    deck: DeckId,
    title: String,
    artist: String,
    statusText: String?,
    accent: Color,
    options: List<MixerTrackOption>,
    titleStyle: TextStyle,
    detailStyle: TextStyle,
    onSelectTrack: (MixerTrackOption) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }

    Box(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = true }
                .semantics {
                    contentDescription = "Pista del deck ${deck.name}: $title. Tocar para elegir otra pista"
                    role = Role.Button
                },
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    title,
                    style = titleStyle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Icon(
                    Icons.Filled.ArrowDropDown,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(TRACK_MENU_ICON_SIZE),
                )
            }
            Text(artist, color = DjPalette.textSecondary, style = detailStyle, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (statusText != null) {
                Text(statusText, color = accent, style = MaterialTheme.typography.labelSmall, maxLines = 1)
            }
        }

        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            if (options.isEmpty()) {
                DropdownMenuItem(
                    enabled = false,
                    text = {
                        Column {
                            Text("Sin pistas importadas", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                "Importa audio desde LIBRARY",
                                color = DjPalette.textSecondary,
                                style = MaterialTheme.typography.labelSmall,
                            )
                        }
                    },
                    onClick = { },
                )
            } else {
                options.forEach { option ->
                    val detail = listOfNotNull(option.artist?.takeIf(String::isNotBlank), option.stateLabel)
                        .joinToString(" · ")
                        .ifBlank { "Audio importado" }
                    DropdownMenuItem(
                        enabled = option.available,
                        text = {
                            Column {
                                Text(
                                    option.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    detail,
                                    color = if (option.available) DjPalette.textSecondary else DjPalette.warning,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        },
                        modifier = Modifier
                            .widthIn(max = TRACK_MENU_MAX_WIDTH)
                            .semantics {
                                contentDescription = "${option.title}. $detail. Cargar en deck ${deck.name}"
                            },
                        onClick = {
                            expanded = false
                            onSelectTrack(option)
                        },
                    )
                }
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
    metrics: MixerDeckMetrics,
    trackOptions: List<MixerTrackOption> = emptyList(),
    onLoadTrack: (DeckId, MixerTrackOption) -> Unit = { _, _ -> },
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

    // La tercera línea sólo cabe si la fila crece al mismo ritmo que el texto del sistema.
    val showStatusLine = metrics.trackRowHeight.value >=
        TRACK_STATUS_LINE_MIN_HEIGHT.value * LocalDensity.current.fontScale.coerceAtLeast(1f)
    val syncHeight = metrics.headerHeight.coerceAtMost(SYNC_BUTTON_MAX_HEIGHT)
    val scrollModifier = if (metrics.requiresScroll) {
        Modifier.verticalScroll(rememberScrollState())
    } else {
        Modifier
    }

    Surface(
        modifier = modifier.fillMaxHeight(),
        color = DjPalette.surface,
        shape = RoundedCornerShape(DjDimens.panelRadius),
        border = androidx.compose.foundation.BorderStroke(1.dp, design.accent.copy(alpha = 0.32f)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .then(scrollModifier)
                .padding(horizontal = metrics.horizontalPadding, vertical = metrics.verticalPadding),
            verticalArrangement = Arrangement.spacedBy(metrics.itemSpacing),
        ) {
            Row(modifier = Modifier.fillMaxWidth().height(metrics.headerHeight), verticalAlignment = Alignment.CenterVertically) {
                Text("DECK ${deck.name}", color = design.accent, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                Spacer(Modifier.weight(1f))
                OutlinedButton(
                    onClick = { },
                    enabled = false,
                    modifier = Modifier.height(syncHeight),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = design.accent),
                    border = androidx.compose.foundation.BorderStroke(1.dp, design.accent.copy(alpha = 0.7f)),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 6.dp),
                ) {
                    Icon(Icons.Filled.Sync, contentDescription = null, modifier = Modifier.size(11.dp))
                    Spacer(Modifier.width(3.dp))
                    Text("SYNC", style = MaterialTheme.typography.labelSmall, maxLines = 1)
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().height(metrics.trackRowHeight),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (loadedTrack == null) {
                    Image(
                        painter = painterResource(design.cover),
                        contentDescription = "Portada de $title",
                        modifier = Modifier.size(metrics.coverSize).clip(RoundedCornerShape(4.dp)),
                        contentScale = ContentScale.Crop,
                    )
                } else {
                    Surface(
                        modifier = Modifier.size(metrics.coverSize),
                        color = design.accent.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(4.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Filled.MusicNote,
                                contentDescription = "Audio importado: $title",
                                tint = design.accent,
                                modifier = Modifier.size(metrics.coverSize * COVER_ICON_RATIO),
                            )
                        }
                    }
                }
                DeckTrackHeadline(
                    deck = deck,
                    title = title,
                    artist = artist ?: "Audio importado",
                    statusText = if (showStatusLine) {
                        "$key · ${if (snapshot.isPlaying) "PLAYING" else "READY"}"
                    } else {
                        null
                    },
                    accent = design.accent,
                    options = trackOptions,
                    titleStyle = MaterialTheme.typography.labelLarge,
                    detailStyle = MaterialTheme.typography.labelSmall,
                    onSelectTrack = { option -> onLoadTrack(deck, option) },
                    modifier = Modifier.weight(1f),
                )
                Column(horizontalAlignment = Alignment.End) {
                    Text(bpm, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                    Text(
                        "BPM · $pitch",
                        color = design.accent,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                    )
                }
            }
            Waveform(
                modifier = if (metrics.waveformFlexible) {
                    Modifier.fillMaxWidth().weight(1f)
                } else {
                    Modifier.fillMaxWidth().height(metrics.waveformHeight)
                },
                accent = design.accent,
                phase = design.phase,
                deck = deck,
                positions = viewModel.positions,
                isPlaying = snapshot.isPlaying,
                sourceFrameCount = snapshot.sourceFrameCount,
                waveform = snapshot.waveform,
                onSeek = { viewModel.seek(deck, it) },
            )
            if (metrics.showTimeRow) {
                Row(
                    modifier = Modifier.fillMaxWidth().height(metrics.timeRowHeight),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    DeckPositionText(viewModel.positions, deck, design.elapsed, remaining = false)
                    DeckPositionText(
                        viewModel.positions,
                        deck,
                        design.remaining,
                        remaining = true,
                        prefix = "$key  •  ",
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().height(metrics.controlRowHeight),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CompactTransportButton(
                    label = if (snapshot.isPlaying) "PAUSE" else "PLAY",
                    icon = if (snapshot.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    accent = design.accent,
                    contentDescription = if (snapshot.isPlaying) "Pausar deck ${deck.name}" else "Reproducir deck ${deck.name}",
                    modifier = Modifier.weight(1f),
                    onClick = { viewModel.playPause(deck) },
                )
                CompactTransportButton(
                    label = "CUE",
                    icon = null,
                    accent = design.accent,
                    contentDescription = "Cue deck ${deck.name}, volver al inicio",
                    modifier = Modifier.weight(1f),
                    onClick = { viewModel.cue(deck) },
                )
                if (metrics.showLoopChips) {
                    Row(
                        modifier = Modifier.weight(1.2f),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "LOOP",
                            color = DjPalette.textMuted,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                        )
                        Spacer(Modifier.width(3.dp))
                        listOf("4", "8", "16").forEach { beats ->
                            Surface(
                                modifier = Modifier.size(LOOP_CHIP_SIZE),
                                color = DjPalette.background,
                                shape = RoundedCornerShape(4.dp),
                                border = androidx.compose.foundation.BorderStroke(1.dp, DjPalette.divider),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        beats,
                                        color = DjPalette.textMuted,
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().height(metrics.controlRowHeight),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MixerControl.entries.forEach { control ->
                    InteractiveMiniKnob(
                        deck = deck,
                        control = control,
                        value = controls.value(control),
                        accent = design.accent,
                        modifier = Modifier.weight(1f),
                        height = metrics.controlRowHeight,
                        onValueChange = { value -> viewModel.setDeckControl(deck, control, value) },
                        onExpand = { onExpandControl(control) },
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().height(metrics.controlRowHeight),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CompactStemButton("VOC", Icons.Filled.Mic, selectedPreset == StemPreset.ACAPELLA, design.accent, Modifier.weight(1f)) { viewModel.applyPreset(deck, StemPreset.ACAPELLA) }
                CompactStemButton("DRM", Icons.Filled.Tune, selectedPreset == StemPreset.DRUMS, design.accent, Modifier.weight(1f)) { viewModel.applyPreset(deck, StemPreset.DRUMS) }
                CompactStemButton("BAS", Icons.Filled.GraphicEq, selectedPreset == StemPreset.RHYTHM, design.accent, Modifier.weight(1f)) { viewModel.applyPreset(deck, StemPreset.RHYTHM) }
                CompactStemButton("MUS", Icons.Filled.MusicNote, selectedPreset == StemPreset.INSTRUMENTAL, design.accent, Modifier.weight(1f)) { viewModel.applyPreset(deck, StemPreset.INSTRUMENTAL) }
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
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Box(
        modifier = modifier
            .height(48.dp)
            .widthIn(min = 48.dp)
            .clickable(enabled = enabled, onClick = onClick)
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth().height(30.dp),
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
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun InteractiveMiniKnob(
    deck: DeckId,
    control: MixerControl,
    value: Float,
    accent: Color,
    modifier: Modifier = Modifier,
    height: androidx.compose.ui.unit.Dp = 48.dp,
    onValueChange: (Float) -> Unit,
    onExpand: () -> Unit,
) {
    val label = control.name
    val latestValue by rememberUpdatedState(value)
    val latestOnValueChange by rememberUpdatedState(onValueChange)
    val formattedValue = control.formatControlValue(value)
    // El alto del texto crece con el ajuste de fuente del sistema, así que el círculo cede espacio
    // primero y el valor impreso desaparece antes de que la fila se desborde. TalkBack lo sigue
    // anunciando y el editor ampliado lo muestra siempre.
    val textLineHeight = MINI_KNOB_LABEL_DP * LocalDensity.current.fontScale
    val indicatorSize = (height.value - textLineHeight * 2f - 2f).coerceIn(MINI_KNOB_MIN_DP, MINI_KNOB_MAX_DP).dp
    val showValueText = height.value - textLineHeight * 2f - 2f >= MINI_KNOB_MIN_DP

    Box(
        modifier = modifier
            .height(height)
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
                contentDescription = "$label del deck ${deck.name}. Arrastrar en vertical para ajustar, tocar para ampliar"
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
            Text(
                label,
                color = DjPalette.textSecondary,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
            )
            CircularProgressIndicator(
                progress = { value },
                modifier = Modifier.size(indicatorSize),
                color = accent,
                trackColor = DjPalette.surfaceStrong,
                strokeWidth = 2.dp,
            )
            if (showValueText) {
                Text(
                    formattedValue,
                    color = accent,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                )
            }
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
    val formattedValue = control.formatControlValue(value)

    androidx.compose.foundation.layout.BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.72f))
            .clickable(onClick = onDismiss)
            .semantics { contentDescription = "Cerrar control ampliado" },
        contentAlignment = Alignment.Center,
    ) {
        // El editor se adapta a la ventana: nunca excede el área disponible ni crece sin límite.
        val editorWidth = (maxWidth * EDITOR_WIDTH_FRACTION).coerceAtMost(EDITOR_MAX_WIDTH)
        val editorHeight = (maxHeight * EDITOR_HEIGHT_FRACTION).coerceAtMost(EDITOR_MAX_HEIGHT)
        val knobSize = (minOf(editorWidth, editorHeight) * EDITOR_KNOB_FRACTION)
            .coerceIn(EDITOR_KNOB_MIN, EDITOR_KNOB_MAX)
        Surface(
            modifier = Modifier
                .width(editorWidth)
                .height(editorHeight)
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
                        .size(knobSize)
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

private val SECTION_SPACING = 4.dp
private val CROSSFADER_HEIGHT = 48.dp
private val SELECTOR_HEIGHT = 48.dp
private val LOOP_CHIP_SIZE = 28.dp
private val SYNC_BUTTON_MAX_HEIGHT = 24.dp
private val TRACK_STATUS_LINE_MIN_HEIGHT = 38.dp
private const val COVER_ICON_RATIO = 0.55f
private const val EQUALIZER_WEIGHT = 0.9f
private const val MINI_KNOB_LABEL_DP = 12f
private const val MINI_KNOB_MIN_DP = 14f
private const val MINI_KNOB_MAX_DP = 24f
private const val EDITOR_WIDTH_FRACTION = 0.92f
private const val EDITOR_HEIGHT_FRACTION = 0.94f
private val EDITOR_MAX_WIDTH = 340.dp
private val EDITOR_MAX_HEIGHT = 300.dp
private const val EDITOR_KNOB_FRACTION = 0.46f
private val TRACK_MENU_ICON_SIZE = 18.dp
private val TRACK_MENU_MAX_WIDTH = 260.dp
private val EDITOR_KNOB_MIN = 64.dp
private val EDITOR_KNOB_MAX = 140.dp

@Composable
private fun CompactStemButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier = modifier
            .height(48.dp)
            .widthIn(min = 48.dp)
            .clickable(onClick = onClick)
            .semantics { contentDescription = "$label, ${if (selected) "seleccionado" else "disponible"}" },
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth().height(34.dp),
            color = if (selected) accent.copy(alpha = 0.2f) else DjPalette.surfaceStrong,
            shape = RoundedCornerShape(5.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, if (selected) accent else DjPalette.divider),
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Icon(icon, contentDescription = null, tint = if (selected) accent else DjPalette.textSecondary, modifier = Modifier.size(11.dp))
                Text(
                    label,
                    color = if (selected) accent else DjPalette.textSecondary,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                )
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

private class PendingSeek(val frame: Long, val atNanos: Long)

@Composable
private fun Waveform(
    modifier: Modifier,
    accent: Color,
    phase: Int,
    deck: DeckId,
    positions: StateFlow<EngineSnapshot>,
    isPlaying: Boolean,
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

    // Posición mostrada. Se escribe por frame de pantalla leyendo el StateFlow directamente
    // (sin collect), y el Canvas la lee solo en fase de draw: cada tick invalida el dibujo,
    // nunca la composición. Entre snapshots (~30 Hz) se extrapola con el reloj de frames para
    // que el cursor avance a la cadencia del display.
    val displayedFraction = remember { mutableFloatStateOf(0f) }
    // Fracción bajo el dedo mientras se arrastra (preview del scrubbing).
    val dragFraction = remember { mutableStateOf<Float?>(null) }
    // Tras soltar, mantiene la posición pedida hasta que el engine converge, evitando que la
    // barra salte hacia atrás mientras el seek viaja por el decodificador y la latencia BT.
    val pendingSeek = remember { mutableStateOf<PendingSeek?>(null) }
    // Copia gruesa (0..100) para accesibilidad: recompone como mucho una vez por 1 % de pista.
    val coarsePercent = remember { mutableIntStateOf(0) }

    if (hasCanonicalPosition) {
        LaunchedEffect(deck, sourceFrameCount) {
            var lastFrame = -1L
            var lastChangeNanos = 0L
            while (true) {
                withFrameNanos { now ->
                    val snapshot = positions.value.deck(deck)
                    val count = snapshot.sourceFrameCount
                    if (count <= 0L) return@withFrameNanos
                    val rate = snapshot.sourceSampleRate
                    var frame = snapshot.sourceFrame.value
                    if (frame != lastFrame) {
                        lastFrame = frame
                        lastChangeNanos = now
                    } else if (snapshot.isPlaying && rate > 0) {
                        val extrapolated = ((now - lastChangeNanos) / 1_000_000_000.0 * rate).toLong()
                        frame += extrapolated.coerceAtMost(rate / 5L)
                    }
                    val pending = pendingSeek.value
                    if (pending != null) {
                        val caughtUp = frame >= pending.frame && frame <= pending.frame + rate
                        if (caughtUp || now - pending.atNanos > SEEK_HOLD_TIMEOUT_NANOS) {
                            pendingSeek.value = null
                        } else {
                            frame = pending.frame
                        }
                    }
                    val fraction = (frame.toDouble() / count.toDouble()).toFloat().coerceIn(0f, 1f)
                    displayedFraction.floatValue = fraction
                    coarsePercent.intValue = (fraction * 100f).toInt()
                }
            }
        }
    }

    val a11yFraction = coarsePercent.intValue / 100f
    val waveformModifier = modifier
        .pointerInput(sourceFrameCount) {
            awaitPointerEventScope {
                while (true) {
                    val down = awaitPointerEvent().changes.firstOrNull { it.pressed && !it.previousPressed }
                        ?: continue
                    down.consume()
                    if (sourceFrameCount <= 0L) continue
                    // Arrastre relativo e invertido: se mueve la waveform bajo el cursor, no el
                    // cursor. Dedo a la derecha = rebobinar; el ancho completo equivale a la
                    // pista entera.
                    val startX = down.position.x
                    val startFraction = dragFraction.value ?: displayedFraction.floatValue
                    var lastFraction = startFraction
                    dragFraction.value = lastFraction
                    while (true) {
                        val change = awaitPointerEvent().changes.firstOrNull() ?: break
                        val delta = (change.position.x - startX) / size.width
                        lastFraction = (startFraction - delta).coerceIn(0f, 1f)
                        if (change.pressed) {
                            change.consume()
                            dragFraction.value = lastFraction
                        } else {
                            val frame = (lastFraction * sourceFrameCount).toLong()
                            pendingSeek.value = PendingSeek(frame, System.nanoTime())
                            displayedFraction.floatValue = lastFraction
                            onSeek(SourceFrame(frame))
                            break
                        }
                    }
                    dragFraction.value = null
                }
            }
        }
        .semantics {
            contentDescription = "Waveform, arrastra para buscar"
            stateDescription = formatTime(
                (a11yFraction * sourceFrameCount).toLong(),
                sourceFrameCount,
                waveform?.sampleRate ?: 0,
            )
            progressBarRangeInfo = ProgressBarRangeInfo(a11yFraction, 0f..1f, 100)
            setProgress { requestedValue ->
                if (sourceFrameCount <= 0L) return@setProgress false
                val frame = (requestedValue.coerceIn(0f, 1f) * sourceFrameCount).toLong()
                pendingSeek.value = PendingSeek(frame, System.nanoTime())
                onSeek(SourceFrame(frame))
                true
            }
        }

    Canvas(modifier = waveformModifier) {
        val positionFraction = dragFraction.value ?: if (hasCanonicalPosition) {
            displayedFraction.floatValue
        } else {
            scrollFraction.value / WAVEFORM_SCROLL_BARS * bars.size
        }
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
private const val SEEK_HOLD_TIMEOUT_NANOS = 1_500_000_000L
private const val POSITION_TEXT_PERIOD_MS = 250L
private val DECK_PANEL_KNOB_HEIGHT = 64.dp

/**
 * Texto de tiempo transcurrido/restante de un deck. Lee la posición fuera del uiState y se
 * refresca por sondeo ligero, de modo que solo recompone este Text (como mucho una vez por
 * segundo, cuando cambia el texto) y no el panel completo.
 */
@Composable
private fun DeckPositionText(
    positions: StateFlow<EngineSnapshot>,
    deck: DeckId,
    fallback: String,
    remaining: Boolean,
    modifier: Modifier = Modifier,
    prefix: String = "",
) {
    val text by produceState(initialValue = prefix + fallback, positions, deck, remaining, fallback, prefix) {
        while (true) {
            val snapshot = positions.value.deck(deck)
            val formatted = if (remaining) formatRemaining(snapshot, fallback) else formatElapsed(snapshot, fallback)
            val next = prefix + formatted
            if (value != next) value = next
            delay(POSITION_TEXT_PERIOD_MS)
        }
    }
    Text(
        text,
        color = DjPalette.textSecondary,
        style = MaterialTheme.typography.labelSmall,
        maxLines = 1,
        modifier = modifier,
    )
}

@Composable
private fun EqualizerPreview(modifier: Modifier, onResetDecks: () -> Unit = {}) {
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
            onClick = onResetDecks,
            modifier = Modifier
                .fillMaxWidth()
                .height(38.dp)
                .semantics { contentDescription = "Reiniciar EQ y ganancia de ambos decks a neutro" },
            colors = ButtonDefaults.outlinedButtonColors(contentColor = DjPalette.deckA),
        ) { Text("RESET EQ DECKS", style = MaterialTheme.typography.labelSmall) }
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
