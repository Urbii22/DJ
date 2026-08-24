package com.diego.dj.media

import java.io.ByteArrayInputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaContentHasherTest {
    @Test
    fun `hash is deterministic and quick fingerprint changes with content`() {
        val original = ByteArrayInputStream("dj-fixture".toByteArray())
        val changed = ByteArrayInputStream("dj-fixture!".toByteArray())

        val first = MediaContentHasher.read(original).getOrThrow()
        val second = MediaContentHasher.read(ByteArrayInputStream("dj-fixture".toByteArray())).getOrThrow()
        val other = MediaContentHasher.read(changed).getOrThrow()

        assertEquals(10L, first.sizeBytes)
        assertEquals(first.sourceHash, second.sourceHash)
        assertEquals(first.quickFingerprint, second.quickFingerprint)
        assertNotEquals(first.sourceHash, other.sourceHash)
        assertNotEquals(first.quickFingerprint, other.quickFingerprint)
    }

    @Test
    fun `empty content is rejected`() {
        val result = MediaContentHasher.read(ByteArrayInputStream(ByteArray(0)))

        assertTrue(result.isFailure)
    }
}
