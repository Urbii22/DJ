package com.diego.dj.feature.library

import androidx.compose.foundation.Image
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.diego.dj.designsystem.DjDimens
import com.diego.dj.designsystem.DjPalette
import com.diego.dj.designsystem.DjPanel
import com.diego.dj.designsystem.R

private data class LibraryTrack(
    val title: String,
    val artist: String,
    val bpm: String,
    val key: String,
    val duration: String,
    val cover: Int,
    val status: String,
    val accent: Color,
)

private val Tracks = listOf(
    LibraryTrack("Midnight Pulse", "Luna Martinez", "128.0", "9A", "03:47", R.drawable.cover_midnight_pulse, "STEM READY", DjPalette.deckA),
    LibraryTrack("Electric Dreams", "Vektor Echo", "124.0", "8A", "04:21", R.drawable.cover_electric_dreams, "ANALYZED", DjPalette.deckB),
    LibraryTrack("Neon Horizon", "Rift Sequence", "126.0", "10A", "05:02", R.drawable.cover_midnight_pulse, "STEM READY", DjPalette.deckA),
    LibraryTrack("Cyber Sonar", "Delta Funktion", "130.0", "11A", "06:18", R.drawable.cover_electric_dreams, "ANALYZED", DjPalette.deckB),
    LibraryTrack("Phantom Drive", "Audio Zodiac", "127.0", "7A", "03:56", R.drawable.cover_electric_dreams, "STEM READY", DjPalette.deckA),
)

@Composable
fun LibraryScreen() {
    var query by remember { mutableStateOf("") }
    var selectedPlaylist by remember { mutableStateOf("Techno") }

    Row(modifier = Modifier.fillMaxSize().padding(DjDimens.pagePadding), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        androidx.compose.foundation.layout.BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            if (maxWidth >= 720.dp) {
                PlaylistRail(selectedPlaylist, onSelected = { selectedPlaylist = it }, Modifier.width(205.dp).fillMaxHeight())
            }
            Column(
                modifier = if (maxWidth >= 720.dp) Modifier.fillMaxSize().padding(start = 215.dp) else Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text("LIBRARY", style = MaterialTheme.typography.headlineSmall)
                        Text("${Tracks.size} tracks · $selectedPlaylist", color = DjPalette.textSecondary, style = MaterialTheme.typography.bodyMedium)
                    }
                    Spacer(Modifier.weight(1f))
                    Button(
                        onClick = { },
                        colors = ButtonDefaults.buttonColors(containerColor = DjPalette.deckA.copy(alpha = 0.18f), contentColor = DjPalette.deckA),
                    ) { Text("IMPORT", style = MaterialTheme.typography.labelSmall) }
                }
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        placeholder = { Text("Search tracks, artists, BPM, key…") },
                    )
                    OutlinedButton(onClick = { }, modifier = Modifier.height(56.dp)) {
                        Icon(Icons.Filled.FilterList, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("FILTER", style = MaterialTheme.typography.labelSmall)
                    }
                }
                DjPanel(modifier = Modifier.weight(1f).fillMaxWidth(), color = DjPalette.surface, borderColor = DjPalette.divider) {
                    Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("TITLE", color = DjPalette.textMuted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1.8f))
                        Text("BPM", color = DjPalette.textMuted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(52.dp))
                        Text("KEY", color = DjPalette.textMuted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(44.dp))
                        Text("DURATION", color = DjPalette.textMuted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(70.dp))
                        Text("STATUS", color = DjPalette.textMuted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(88.dp))
                        Spacer(Modifier.width(110.dp))
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Tracks.filter { query.isBlank() || it.title.contains(query, true) || it.artist.contains(query, true) }
                            .forEach { track -> TrackRow(track) }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlaylistRail(selected: String, onSelected: (String) -> Unit, modifier: Modifier) {
    DjPanel(modifier = modifier, color = DjPalette.surface, borderColor = DjPalette.divider) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("PLAYLISTS", color = DjPalette.textSecondary, style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.weight(1f))
            Text("+", color = DjPalette.textPrimary, style = MaterialTheme.typography.headlineSmall)
        }
        Spacer(Modifier.height(16.dp))
        PlaylistItem("All Tracks", "1,240", Icons.Filled.LibraryMusic, selected == "All Tracks") { onSelected("All Tracks") }
        PlaylistItem("Techno", "312", Icons.Filled.Folder, selected == "Techno") { onSelected("Techno") }
        PlaylistItem("House", "278", Icons.Filled.Folder, selected == "House") { onSelected("House") }
        PlaylistItem("Favorites", "86", Icons.Filled.Star, selected == "Favorites") { onSelected("Favorites") }
        PlaylistItem("Recent", "50", Icons.Filled.History, selected == "Recent") { onSelected("Recent") }
    }
}

@Composable
private fun PlaylistItem(label: String, count: String, icon: androidx.compose.ui.graphics.vector.ImageVector, selected: Boolean, onClick: () -> Unit) {
    androidx.compose.material3.TextButton(onClick = onClick, modifier = Modifier.fillMaxWidth(), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 8.dp)) {
        Icon(icon, contentDescription = null, tint = if (selected) DjPalette.deckA else DjPalette.textSecondary, modifier = Modifier.size(19.dp))
        Spacer(Modifier.width(9.dp))
        Text(label, color = if (selected) DjPalette.deckA else DjPalette.textPrimary, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Text(count, color = DjPalette.textSecondary, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun TrackRow(track: LibraryTrack) {
    Row(
        modifier = Modifier.fillMaxWidth().border(1.dp, track.accent.copy(alpha = 0.12f), RoundedCornerShape(6.dp)).padding(6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(modifier = Modifier.weight(1.8f), verticalAlignment = Alignment.CenterVertically) {
            Image(
                painter = painterResource(track.cover),
                contentDescription = "Portada de ${track.title}",
                modifier = Modifier.size(46.dp).clip(RoundedCornerShape(5.dp)),
                contentScale = ContentScale.Crop,
            )
            Spacer(Modifier.width(10.dp))
            Column {
                Text(track.title, style = MaterialTheme.typography.bodyMedium)
                Text(track.artist, color = DjPalette.textSecondary, style = MaterialTheme.typography.labelSmall)
            }
        }
        Text(track.bpm, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(52.dp))
        Text(track.key, color = track.accent, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(44.dp))
        Text(track.duration, color = DjPalette.textSecondary, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(70.dp))
        Text(track.status, color = track.accent, style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(88.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.width(110.dp)) {
            Button(onClick = { }, modifier = Modifier.weight(1f).height(32.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp), colors = ButtonDefaults.buttonColors(containerColor = DjPalette.deckA.copy(alpha = 0.18f), contentColor = DjPalette.deckA)) { Text("A", style = MaterialTheme.typography.labelSmall) }
            Button(onClick = { }, modifier = Modifier.weight(1f).height(32.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp), colors = ButtonDefaults.buttonColors(containerColor = DjPalette.deckB.copy(alpha = 0.18f), contentColor = DjPalette.deckB)) { Text("B", style = MaterialTheme.typography.labelSmall) }
        }
    }
}
