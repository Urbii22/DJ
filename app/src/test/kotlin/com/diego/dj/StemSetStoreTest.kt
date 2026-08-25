package com.diego.dj

import com.diego.dj.model.Stem
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class StemSetStoreTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private fun writeStem(directory: File, name: String, bytes: Int = 4) {
        File(directory, name).writeBytes(ByteArray(bytes) { 1 })
    }

    private fun createSet(root: File, name: String): File {
        val directory = File(root, name).apply { mkdirs() }
        writeStem(directory, "vocals.flac")
        writeStem(directory, "drums.flac")
        writeStem(directory, "bass.flac")
        writeStem(directory, "other.flac")
        return directory
    }

    @Test
    fun `scan finds complete sets and maps every stem`() {
        val root = temporaryFolder.newFolder("stems")
        createSet(root, "Married Life")

        val sets = StemSetStore(roots = listOf(root)).scan()

        assertEquals(1, sets.size)
        assertEquals("Married Life", sets[0].set.name)
        assertEquals(Stem.entries.toSet(), sets[0].files.keys)
        assertTrue(sets[0].files.getValue(Stem.VOCALS).name.startsWith("vocals"))
    }

    @Test
    fun `scan skips incomplete sets and empty files`() {
        val root = temporaryFolder.newFolder("stems")
        val incomplete = File(root, "Sin bajo").apply { mkdirs() }
        writeStem(incomplete, "vocals.flac")
        writeStem(incomplete, "drums.flac")
        writeStem(incomplete, "other.flac")
        val empty = File(root, "Vacio").apply { mkdirs() }
        writeStem(empty, "vocals.flac")
        writeStem(empty, "drums.flac")
        writeStem(empty, "bass.flac", bytes = 0)
        writeStem(empty, "other.flac")

        assertTrue(StemSetStore(roots = listOf(root)).scan().isEmpty())
    }

    @Test
    fun `scan merges roots and deduplicates by name ignoring case`() {
        val primary = temporaryFolder.newFolder("primary")
        val secondary = temporaryFolder.newFolder("secondary")
        createSet(primary, "Atlantis")
        createSet(secondary, "atlantis")
        createSet(secondary, "Techno Uno")

        val sets = StemSetStore(roots = listOf(primary, secondary)).scan()

        assertEquals(listOf("Atlantis", "Techno Uno"), sets.map { it.set.name })
    }

    @Test
    fun `stem ids are stable and namespaced away from library ids`() {
        val first = StemSetStore.stableStemTrackId("Married Life")
        val second = StemSetStore.stableStemTrackId("Married Life")
        val other = StemSetStore.stableStemTrackId("Atlantis")

        assertEquals(first, second)
        assertNotEquals(first, other)
        assertTrue(first.value > 0L)
        assertTrue((first.value shr 40) and 1L == 1L)
    }

    @Test
    fun `file names map to stems only with audio extensions`() {
        assertEquals(Stem.VOCALS, StemSetStore.stemForFileName("vocals.flac"))
        assertEquals(Stem.DRUMS, StemSetStore.stemForFileName("Drums.WAV"))
        assertEquals(Stem.BASS, StemSetStore.stemForFileName("bass.mp3"))
        assertEquals(Stem.OTHER, StemSetStore.stemForFileName("other.flac"))
        assertEquals(Stem.OTHER, StemSetStore.stemForFileName("music.flac"))
        assertNull(StemSetStore.stemForFileName("vocals.txt"))
        assertNull(StemSetStore.stemForFileName("melodia.flac"))
    }

    @Test
    fun `set names are sanitized for the filesystem`() {
        assertEquals("a_b_c", StemSetStore.sanitizeSetName("a/b:c"))
        assertEquals("stems", StemSetStore.sanitizeSetName("   "))
    }
}
