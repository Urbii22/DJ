package com.diego.dj.feature.mixer

import com.diego.dj.model.LibraryTrack
import com.diego.dj.model.TrackAvailability
import com.diego.dj.model.TrackId

/**
 * Pista ofrecida por el desplegable del deck. Es un modelo de UI: la biblioteca sigue siendo la
 * duena de la identidad y de la disponibilidad, aqui solo se refleja lo ya confirmado.
 */
data class MixerTrackOption(
    val trackId: TrackId,
    val title: String,
    val artist: String?,
    val available: Boolean,
    val stateLabel: String?,
) {
    init {
        require(title.isNotBlank()) { "Mixer track option title must not be blank" }
    }
}

/**
 * Ordena la biblioteca para el selector del mixer: primero lo que se puede cargar ahora mismo y
 * dentro de cada grupo por titulo, de forma estable e insensible a mayusculas. Las pistas que ya no
 * estan o que cambiaron siguen visibles pero deshabilitadas, para que el DJ entienda por que no
 * puede cargarlas en lugar de verlas desaparecer.
 */
fun toMixerTrackOptions(tracks: List<LibraryTrack>): List<MixerTrackOption> = tracks
    .map { track ->
        MixerTrackOption(
            trackId = track.id,
            title = track.title,
            artist = track.artist,
            available = track.availability == TrackAvailability.AVAILABLE,
            stateLabel = when (track.availability) {
                TrackAvailability.AVAILABLE -> null
                TrackAvailability.MISSING -> "NO DISPONIBLE"
                TrackAvailability.OUTDATED -> "CAMBIÓ EN ORIGEN"
            },
        )
    }
    .sortedWith(compareBy({ !it.available }, { it.title.lowercase() }))
