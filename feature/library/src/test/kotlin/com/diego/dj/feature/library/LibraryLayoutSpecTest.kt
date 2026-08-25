package com.diego.dj.feature.library

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryLayoutSpecTest {

    @Test
    fun wideWindowShowsEveryColumn() {
        val columns = resolveLibraryColumns(760f)
        assertTrue(columns.showBpm && columns.showKey && columns.showDuration && columns.showStatus)
    }

    @Test
    fun columnsAreDroppedFromLeastToMostRelevantAsWidthShrinks() {
        assertFalse(resolveLibraryColumns(500f).showStatus)
        assertFalse(resolveLibraryColumns(420f).showDuration)
        assertFalse(resolveLibraryColumns(360f).showKey)
        assertFalse(resolveLibraryColumns(300f).showBpm)
    }

    @Test
    fun narrowestPhoneStillKeepsIdentityAndLoadActions() {
        // Ninguna columna de metadatos sobrevive, pero la fila sigue siendo utilizable porque
        // portada, titulo, artista y los botones A/B nunca dependen de estas banderas.
        val columns = resolveLibraryColumns(280f)
        assertFalse(columns.showBpm)
        assertFalse(columns.showStatus)
    }

    @Test
    fun playlistRailOnlyAppearsWhenItLeavesRoomForTheList() {
        assertTrue(showsPlaylistRail(914f))
        assertFalse(showsPlaylistRail(560f))
        assertFalse(showsPlaylistRail(411f))
    }

    @Test
    fun playlistRailWidthStaysWithinReadableBounds() {
        listOf(620f, 800f, 914f, 1280f, 2000f).forEach { width ->
            val railWidth = playlistRailWidthDp(width)
            assertTrue(railWidth in 132f..200f)
            assertTrue(railWidth < width / 2f)
        }
    }
}
