package com.diego.dj

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.diego.dj.database.DatabaseModule
import com.diego.dj.media.MediaIdentity
import com.diego.dj.media.MediaIdentitySource
import com.diego.dj.model.DeckId
import com.diego.dj.model.TrackAvailability
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppContainerLibraryInstrumentedTest {
    private lateinit var context: Context
    private lateinit var databaseName: String

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        databaseName = "dj-app-test-${System.nanoTime()}.db"
    }

    @After
    fun tearDown() {
        context.deleteDatabase(databaseName)
    }

    @Test
    fun importIsPersistedAcrossContainerRecreation() = runBlocking {
        val first = AppContainer(
            context = context,
            nowMs = { 100L },
            trackStoreOverride = DatabaseModule.createTrackStore(context, databaseName),
            audioEngineOverride = FakeAudioEngine(hasOutput = true),
            mediaIdentitySourceOverride = FixtureIdentitySource,
        )

        val imported = first.loadToDeck(Uri.parse(FixtureIdentitySource.URI), DeckId.A)
        assertEquals(true, imported.isSuccess)
        first.close()

        val reopened = DatabaseModule.createTrackStore(context, databaseName)
        val stored = reopened.findBySourceHash(FixtureIdentitySource.HASH).getOrThrow()

        assertNotNull(stored)
        assertEquals("Fixture track", stored?.title)
        assertEquals(TrackAvailability.AVAILABLE, stored?.availability)
        reopened.close()
    }

    @Test
    fun sameContentFromDifferentUrisKeepsOneCanonicalTrack() = runBlocking {
        val store = DatabaseModule.createTrackStore(context, databaseName)
        val source = MutableFixtureIdentitySource()
        val first = AppContainer(
            context = context,
            nowMs = { 100L },
            trackStoreOverride = store,
            audioEngineOverride = FakeAudioEngine(hasOutput = true),
            mediaIdentitySourceOverride = source,
        )

        assertEquals(true, first.loadToDeck(Uri.parse(source.firstUri), DeckId.A).isSuccess)
        assertEquals(true, first.loadToDeck(Uri.parse(source.secondUri), DeckId.B).isSuccess)

        val tracks = store.observeAll().first().getOrThrow()
        assertEquals(1, tracks.size)
        assertEquals(source.firstUri, tracks.single().uri)
        first.close()
    }

    @Test
    fun sameContentFromNewUriRecoversMissingCanonicalTrack() = runBlocking {
        val store = DatabaseModule.createTrackStore(context, databaseName)
        val source = MutableFixtureIdentitySource()
        val container = AppContainer(
            context = context,
            nowMs = { 100L },
            trackStoreOverride = store,
            audioEngineOverride = FakeAudioEngine(hasOutput = true),
            mediaIdentitySourceOverride = source,
        )

        assertEquals(true, container.loadToDeck(Uri.parse(source.firstUri), DeckId.A).isSuccess)
        source.missingUris += source.firstUri
        container.refreshTrackAvailability()
        assertEquals(
            TrackAvailability.MISSING,
            store.findBySourceHash(source.HASH).getOrThrow()?.availability,
        )

        assertEquals(true, container.loadToDeck(Uri.parse(source.secondUri), DeckId.B).isSuccess)

        val tracks = store.observeAll().first().getOrThrow()
        assertEquals(1, tracks.size)
        assertEquals(source.secondUri, tracks.single().uri)
        assertEquals(TrackAvailability.AVAILABLE, tracks.single().availability)
        container.close()
    }

    @Test
    fun revalidationMarksMissingAndOutdatedWithoutDeletingTrack() = runBlocking {
        val store = DatabaseModule.createTrackStore(context, databaseName)
        val source = MutableFixtureIdentitySource()
        val container = AppContainer(
            context = context,
            nowMs = { 100L },
            trackStoreOverride = store,
            audioEngineOverride = FakeAudioEngine(hasOutput = true),
            mediaIdentitySourceOverride = source,
        )

        assertEquals(true, container.loadToDeck(Uri.parse(source.firstUri), DeckId.A).isSuccess)
        val imported = store.findBySourceHash(source.HASH).getOrThrow()!!

        source.result = Result.failure(IllegalStateException("provider unavailable"))
        assertFalse(container.loadTrackToDeck(imported, DeckId.A).isSuccess)
        assertEquals(TrackAvailability.MISSING, store.findById(imported.id.value).getOrThrow()?.availability)

        source.result = Result.success(source.identity.copy(sourceHash = source.CHANGED_HASH))
        assertFalse(container.loadTrackToDeck(imported, DeckId.A).isSuccess)
        assertEquals(TrackAvailability.OUTDATED, store.findById(imported.id.value).getOrThrow()?.availability)
        container.close()
    }

    private object FixtureIdentitySource : MediaIdentitySource {
        const val URI = "content://com.example/fixture.ogg"
        const val HASH = "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"

        override suspend fun read(mediaToken: String): Result<MediaIdentity> =
            if (mediaToken == URI) {
                Result.success(
                    MediaIdentity(
                        displayName = "Fixture track.ogg",
                        mimeType = "audio/ogg",
                        sizeBytes = 256L,
                        lastModifiedMs = 10L,
                        sourceHash = HASH,
                        quickFingerprint = "quick-fixture",
                    ),
                )
            } else {
                Result.failure(IllegalArgumentException("unexpected fixture URI"))
            }
    }

    private class MutableFixtureIdentitySource : MediaIdentitySource {
        val firstUri = "content://com.example/fixture.ogg"
        val secondUri = "content://com.example/duplicate.ogg"
        val HASH = "bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb"
        val CHANGED_HASH = "cccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccc"
        val identity = MediaIdentity(
            displayName = "Fixture duplicate.ogg",
            mimeType = "audio/ogg",
            sizeBytes = 256L,
            lastModifiedMs = 10L,
            sourceHash = HASH,
            quickFingerprint = "quick-duplicate",
        )
        var result: Result<MediaIdentity> = Result.success(identity)
        val missingUris = mutableSetOf<String>()

        override suspend fun read(mediaToken: String): Result<MediaIdentity> =
            if (mediaToken in missingUris) {
                Result.failure(IllegalStateException("provider unavailable"))
            } else {
                result
            }
    }
}
