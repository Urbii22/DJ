package com.diego.dj.feature.library

/**
 * Columnas visibles de la lista de pistas para un ancho util dado. La identidad de la pista
 * (portada, titulo y artista) y las acciones de carga nunca se retiran; los metadatos se ocultan de
 * menos a mas relevante conforme el ancho baja, en vez de comprimirse hasta quedar ilegibles.
 */
internal data class LibraryColumns(
    val showBpm: Boolean,
    val showKey: Boolean,
    val showDuration: Boolean,
    val showStatus: Boolean,
)

internal fun resolveLibraryColumns(listWidthDp: Float): LibraryColumns = LibraryColumns(
    showBpm = listWidthDp >= BPM_MIN_WIDTH_DP,
    showKey = listWidthDp >= KEY_MIN_WIDTH_DP,
    showDuration = listWidthDp >= DURATION_MIN_WIDTH_DP,
    showStatus = listWidthDp >= STATUS_MIN_WIDTH_DP,
)

/** El carril de playlists solo aparece cuando deja al listado un ancho utilizable. */
internal fun showsPlaylistRail(widthDp: Float): Boolean = widthDp >= PLAYLIST_RAIL_MIN_WIDTH_DP

internal fun playlistRailWidthDp(widthDp: Float): Float =
    (widthDp * PLAYLIST_RAIL_FRACTION).coerceIn(PLAYLIST_RAIL_MIN_DP, PLAYLIST_RAIL_MAX_DP)

private const val BPM_MIN_WIDTH_DP = 330f
private const val KEY_MIN_WIDTH_DP = 390f
private const val DURATION_MIN_WIDTH_DP = 450f
private const val STATUS_MIN_WIDTH_DP = 540f
private const val PLAYLIST_RAIL_MIN_WIDTH_DP = 620f
private const val PLAYLIST_RAIL_FRACTION = 0.26f
private const val PLAYLIST_RAIL_MIN_DP = 132f
private const val PLAYLIST_RAIL_MAX_DP = 200f
