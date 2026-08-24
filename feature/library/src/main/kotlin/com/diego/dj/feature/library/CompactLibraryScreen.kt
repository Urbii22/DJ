package com.diego.dj.feature.library

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.diego.dj.designsystem.DjDimens
import com.diego.dj.designsystem.DjPalette
import com.diego.dj.designsystem.R
import com.diego.dj.model.DeckId
import com.diego.dj.model.LibraryTrack
import com.diego.dj.model.TrackAvailability

private data class CompactLibraryTrack(
    val title: String,
    val artist: String,
    val bpm: String,
    val key: String,
    val duration: String,
    val cover: Int,
    val status: String,
    val accent: Color,
    val persisted: LibraryTrack? = null,
)

private val CompactTracks = listOf(
    CompactLibraryTrack("Midnight Pulse", "Luna Martinez", "128.0", "9A", "03:47", R.drawable.cover_midnight_pulse, "STEMS", DjPalette.deckA),
    CompactLibraryTrack("Electric Dreams", "Vektor Echo", "124.0", "8A", "04:21", R.drawable.cover_electric_dreams, "ANALYZED", DjPalette.deckB),
    CompactLibraryTrack("Neon Horizon", "Rift Sequence", "126.0", "10A", "05:02", R.drawable.cover_midnight_pulse, "STEMS", DjPalette.deckA),
    CompactLibraryTrack("Cyber Sonar", "Delta Funktion", "130.0", "11A", "06:18", R.drawable.cover_electric_dreams, "ANALYZED", DjPalette.deckB),
    CompactLibraryTrack("Phantom Drive", "Audio Zodiac", "127.0", "7A", "03:56", R.drawable.cover_electric_dreams, "STEMS", DjPalette.deckA),
)

@Composable
fun CompactLibraryScreen(
    persistedTracks: List<LibraryTrack> = emptyList(),
    databaseError: Boolean = false,
    onImport: () -> Unit = {},
    onLoad: (LibraryTrack, DeckId) -> Unit = { _, _ -> },
) {
    var query by remember { mutableStateOf("") }
    var selectedPlaylist by remember { mutableStateOf("Techno") }
    val sourceTracks = if (persistedTracks.isEmpty()) {
        CompactTracks
    } else {
        persistedTracks.map(LibraryTrack::toCompactLibraryTrack)
    }
    val visibleTracks = sourceTracks.filter {
        query.isBlank() || it.title.contains(query, ignoreCase = true) || it.artist.contains(query, ignoreCase = true) || it.bpm.contains(query) || it.key.contains(query, ignoreCase = true)
    }

    Row(
        modifier = Modifier.fillMaxSize().padding(DjDimens.pagePadding),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        CompactPlaylistRail(
            selected = selectedPlaylist,
            onSelected = { selectedPlaylist = it },
            modifier = Modifier.width(156.dp).fillMaxHeight(),
        )
        Column(modifier = Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth().height(48.dp),
                singleLine = true,
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                placeholder = { Text("Buscar título, artista, BPM o clave", style = MaterialTheme.typography.bodyMedium) },
            )
            Surface(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                color = DjPalette.surface,
                shape = RoundedCornerShape(DjDimens.panelRadius),
                border = androidx.compose.foundation.BorderStroke(1.dp, DjPalette.divider),
            ) {
                Column(modifier = Modifier.fillMaxSize().padding(horizontal = 6.dp, vertical = 4.dp)) {
                    LibraryHeader(selectedPlaylist = selectedPlaylist, count = visibleTracks.size, onImport = onImport)
                    if (databaseError) {
                        Column(modifier = Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                            Text("Biblioteca no disponible", style = MaterialTheme.typography.titleMedium)
                            Text("Puedes volver a importar el audio", color = DjPalette.textSecondary, style = MaterialTheme.typography.bodyMedium)
                        }
                    } else if (visibleTracks.isEmpty()) {
                        Column(modifier = Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                            Text("Sin resultados", style = MaterialTheme.typography.titleMedium)
                            Text("Prueba otra búsqueda", color = DjPalette.textSecondary, style = MaterialTheme.typography.bodyMedium)
                        }
                    } else {
                        visibleTracks.take(5).forEach { track -> CompactTrackRow(track, onLoad) }
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactPlaylistRail(selected: String, onSelected: (String) -> Unit, modifier: Modifier) {
    Surface(
        modifier = modifier,
        color = DjPalette.surface,
        shape = RoundedCornerShape(DjDimens.panelRadius),
        border = androidx.compose.foundation.BorderStroke(1.dp, DjPalette.divider),
    ) {
        Column(modifier = Modifier.padding(6.dp)) {
            Text("PLAYLISTS", color = DjPalette.textSecondary, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
            PlaylistItem("All Tracks", "1240", Icons.Filled.LibraryMusic, selected == "All Tracks") { onSelected("All Tracks") }
            PlaylistItem("Techno", "312", Icons.Filled.Folder, selected == "Techno") { onSelected("Techno") }
            PlaylistItem("House", "278", Icons.Filled.Folder, selected == "House") { onSelected("House") }
            PlaylistItem("Favorites", "86", Icons.Filled.Star, selected == "Favorites") { onSelected("Favorites") }
            PlaylistItem("Recent", "50", Icons.Filled.History, selected == "Recent") { onSelected("Recent") }
        }
    }
}

@Composable
private fun PlaylistItem(label: String, count: String, icon: ImageVector, selected: Boolean, onClick: () -> Unit) {
    TextButton(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().height(52.dp),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 6.dp),
    ) {
        Icon(icon, contentDescription = null, tint = if (selected) DjPalette.deckA else DjPalette.textSecondary, modifier = Modifier.size(17.dp))
        Spacer(Modifier.width(6.dp))
        Text(label, color = if (selected) DjPalette.deckA else DjPalette.textPrimary, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f), maxLines = 1)
        Text(count, color = DjPalette.textMuted, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun LibraryHeader(selectedPlaylist: String, count: Int, onImport: () -> Unit) {
    Row(modifier = Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("$selectedPlaylist · $count visibles", color = DjPalette.textSecondary, style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f))
        TextButton(onClick = onImport, modifier = Modifier.height(48.dp)) {
            Text("IMPORTAR AUDIO", color = DjPalette.deckA, style = MaterialTheme.typography.labelSmall)
        }
        Text("BPM", color = DjPalette.textMuted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(48.dp))
        Text("KEY", color = DjPalette.textMuted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(38.dp))
        Text("TIME", color = DjPalette.textMuted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(52.dp))
        Text("STATE", color = DjPalette.textMuted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(66.dp))
        Text("LOAD", color = DjPalette.textMuted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(96.dp))
    }
}

@Composable
private fun CompactTrackRow(
    track: CompactLibraryTrack,
    onLoad: (LibraryTrack, DeckId) -> Unit,
) {
    Column {
        Row(modifier = Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Image(
                painter = painterResource(track.cover),
                contentDescription = "Portada de ${track.title}",
                modifier = Modifier.size(36.dp).clip(RoundedCornerShape(4.dp)),
                contentScale = ContentScale.Crop,
            )
            Spacer(Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(track.title, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                Text(track.artist, color = DjPalette.textSecondary, style = MaterialTheme.typography.labelSmall, maxLines = 1)
            }
            Text(track.bpm, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(48.dp))
            Text(track.key, color = track.accent, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(38.dp))
            Text(track.duration, color = DjPalette.textSecondary, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(52.dp))
            Text(track.status, color = track.accent, style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(66.dp), maxLines = 1)
            track.persisted?.let { persisted ->
                val enabled = persisted.availability == TrackAvailability.AVAILABLE
                TextButton(
                    onClick = { onLoad(persisted, DeckId.A) },
                    enabled = enabled,
                    modifier = Modifier.size(width = 48.dp, height = 48.dp),
                    contentPadding = PaddingValues(0.dp),
                ) {
                    Text("A", color = if (enabled) DjPalette.deckA else DjPalette.textMuted)
                }
                TextButton(
                    onClick = { onLoad(persisted, DeckId.B) },
                    enabled = enabled,
                    modifier = Modifier.size(width = 48.dp, height = 48.dp),
                    contentPadding = PaddingValues(0.dp),
                ) {
                    Text("B", color = if (enabled) DjPalette.deckB else DjPalette.textMuted)
                }
            } ?: Spacer(Modifier.width(96.dp))
        }
        HorizontalDivider(color = DjPalette.divider.copy(alpha = 0.7f))
    }
}

private fun LibraryTrack.toCompactLibraryTrack(): CompactLibraryTrack {
    val totalSeconds = durationMs / 1000L
    val duration = if (totalSeconds > 0L) {
        "%02d:%02d".format(totalSeconds / 60L, totalSeconds % 60L)
    } else {
        "--:--"
    }
    val (status, accent) = when (availability) {
        TrackAvailability.AVAILABLE -> "AVAILABLE" to DjPalette.success
        TrackAvailability.MISSING -> "MISSING" to DjPalette.warning
        TrackAvailability.OUTDATED -> "OUTDATED" to DjPalette.warning
    }
    return CompactLibraryTrack(
        title = title,
        artist = artist ?: "Audio SAF",
        bpm = "—",
        key = "—",
        duration = duration,
        cover = R.drawable.cover_midnight_pulse,
        status = status,
        accent = accent,
        persisted = this,
    )
}
