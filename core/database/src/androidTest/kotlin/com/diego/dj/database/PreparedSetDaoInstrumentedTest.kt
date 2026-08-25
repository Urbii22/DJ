package com.diego.dj.database

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.diego.dj.model.PreparedSetId
import com.diego.dj.model.PreparedSetState
import com.diego.dj.model.PreparedStemAsset
import com.diego.dj.model.PreparedStemSet
import com.diego.dj.model.Stem
import com.diego.dj.model.TrackId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PreparedSetDaoInstrumentedTest {
    private lateinit var database: DjDatabase

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, DjDatabase::class.java).build()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun upsertMapsRoundTripWithoutExposingEntities() = runBlocking {
        val set = sampleSet()

        val setId = database.preparedSetDao().upsertWithAssets(set.toEntity(), set::toAssetEntities)
        val stored = database.preparedSetDao().findById(setId)?.toModel()

        requireNotNull(stored)
        assertEquals(set.sourceHash, stored.sourceHash)
        assertEquals(set.pipelineId, stored.pipelineId)
        assertEquals(PreparedSetState.READY, stored.state)
        assertEquals(Stem.entries.toSet(), stored.assets.keys)
        assertEquals("vocals.flac", stored.assets.getValue(Stem.VOCALS).relativePath)
    }

    @Test
    fun sourceHashAndPipelineIdIsTheCanonicalIdentity() = runBlocking {
        val set = sampleSet()
        database.preparedSetDao().upsertWithAssets(set.toEntity(), set::toAssetEntities)

        val replacement = set.copy(directory = "sets/replaced", updatedAtMs = 99L)
        database.preparedSetDao()
            .upsertWithAssets(replacement.toEntity(), replacement::toAssetEntities)

        val observed = database.preparedSetDao().observeForTrack(set.trackId.value).first()
        assertEquals(1, observed.size)
        assertEquals("sets/replaced", observed.single().set.directory)

        val found = database.preparedSetDao()
            .findBySourceHashAndPipeline(set.sourceHash, set.pipelineId)
            ?.toModel()
        assertEquals("sets/replaced", found?.directory)
    }

    @Test
    fun deleteCascadesToAssetsAndStateUpdateSticks() = runBlocking {
        val set = sampleSet()
        val setId = database.preparedSetDao().upsertWithAssets(set.toEntity(), set::toAssetEntities)

        assertTrue(database.preparedSetDao().updateState(setId, PreparedSetState.INVALID.name, 50L) > 0)
        assertEquals(
            PreparedSetState.INVALID,
            database.preparedSetDao().findById(setId)?.toModel()?.state,
        )

        assertTrue(database.preparedSetDao().delete(setId) > 0)
        assertNull(database.preparedSetDao().findById(setId))
        assertFalse(database.preparedSetDao().updateState(setId, PreparedSetState.READY.name, 60L) > 0)
    }

    private fun sampleSet(): PreparedStemSet = PreparedStemSet(
        id = PreparedSetId(0L),
        trackId = TrackId(5L),
        sourceHash = "prepared-hash",
        pipelineId = "external-v1",
        state = PreparedSetState.READY,
        sampleRate = 44100,
        channels = 2,
        frameCount = 132_300L,
        directory = "sets/prepared-hash/external-v1",
        assets = mapOf(
            Stem.VOCALS to PreparedStemAsset("vocals.flac", 10L, "c1"),
            Stem.DRUMS to PreparedStemAsset("drums.flac", 11L, "c2"),
            Stem.BASS to PreparedStemAsset("bass.flac", 12L, "c3"),
            Stem.OTHER to PreparedStemAsset("other.flac", 13L, "c4"),
        ),
        createdAtMs = 40L,
        updatedAtMs = 40L,
    )
}
