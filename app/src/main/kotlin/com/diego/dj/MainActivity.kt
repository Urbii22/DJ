package com.diego.dj

import android.content.pm.ActivityInfo
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.HourglassEmpty
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.diego.dj.audio.api.AudioCapabilities
import com.diego.dj.audio.api.AudioCommand
import com.diego.dj.audio.api.AudioEngine
import com.diego.dj.audio.api.CommandReceipt
import com.diego.dj.audio.api.ContinuousParameter
import com.diego.dj.audio.api.EngineEvent
import com.diego.dj.audio.api.EngineSnapshot
import com.diego.dj.audio.api.EngineSource
import com.diego.dj.audio.api.PreparedLoad
import com.diego.dj.audio.engine.NativeAudioEngine
import com.diego.dj.audio.engine.NativeMediaDescriptor
import com.diego.dj.common.DjError
import com.diego.dj.common.DjErrorException
import com.diego.dj.database.DatabaseModule
import com.diego.dj.database.TrackStore
import com.diego.dj.media.ContentResolverMediaSourceResolver
import com.diego.dj.media.MediaIdentityReader
import com.diego.dj.media.MediaIdentitySource
import com.diego.dj.designsystem.DjDimens
import com.diego.dj.designsystem.DjPalette
import com.diego.dj.designsystem.DjTheme
import com.diego.dj.domain.TrackRepository
import com.diego.dj.feature.library.CompactLibraryScreen
import com.diego.dj.feature.mixer.MixerScreen
import com.diego.dj.feature.mixer.MixerViewModel
import com.diego.dj.feature.mixer.MixerTrackMetadata
import com.diego.dj.feature.mixer.CompactStemsScreen
import com.diego.dj.feature.settings.SettingsScreen
import com.diego.dj.model.DeckId
import com.diego.dj.model.LibraryTrack
import com.diego.dj.model.StemPreset
import com.diego.dj.model.TrackId
import com.diego.dj.model.TrackAvailability
import com.diego.dj.model.TrackSourceType
import com.diego.dj.model.SourceFrame
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    private val container by lazy { AppContainer(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!isInMultiWindowMode && resources.configuration.smallestScreenWidthDp < 600) {
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        }
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
        setContent { DjApp(container) }
    }

    override fun onDestroy() {
        lifecycleScope.launch(Dispatchers.Default) {
            container.audioEngine.close()
            container.close()
        }
        super.onDestroy()
    }
}

internal class AppContainer(
    context: Context? = null,
    private val nowMs: () -> Long = System::currentTimeMillis,
    trackStoreOverride: TrackStore? = null,
    audioEngineOverride: AudioEngine? = null,
    mediaIdentitySourceOverride: MediaIdentitySource? = null,
) {
    private val appContext: Context? = context?.applicationContext
    private val trackStore: TrackStore? = trackStoreOverride ?: context?.let { appContext ->
        runCatching { DatabaseModule.createTrackStore(appContext) }.getOrNull()
    }
    private val databaseUnavailable = context != null && trackStore == null
    val trackRepository: TrackRepository? = trackStore?.let(::TrackRepositoryAdapter)
    private val mediaIdentitySource: MediaIdentitySource? = mediaIdentitySourceOverride ?: context?.let {
        MediaIdentityReader(it.contentResolver)
    }
    val audioEngine: AudioEngine = audioEngineOverride ?: if (context == null) {
        FakeAudioEngine()
    } else {
        val mediaResolver = ContentResolverMediaSourceResolver(
            contentResolver = context.contentResolver,
            stagingDirectory = java.io.File(context.cacheDir, "staged-media"),
        )
        runCatching {
            NativeAudioEngine { token ->
                mediaResolver.resolve(token).map { resolved ->
                    NativeMediaDescriptor(
                        fileDescriptor = resolved.fileDescriptor,
                        offset = resolved.offset,
                        length = resolved.length,
                        seekable = resolved.seekable,
                    )
                }
            }
        }.getOrElse { FakeAudioEngine() }
    }

    suspend fun loadToDeck(uri: Uri, deck: DeckId): Result<Unit> {
        val context = appContext ?: return Result.failure(DjErrorException(DjError.EngineUnavailable))
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        }
        val identity = mediaIdentitySource?.read(uri.toString())
            ?.getOrElse { return Result.failure(it) }
            ?: return Result.failure(DjErrorException(DjError.InvalidSource))
        val repository = trackRepository
            ?: return Result.failure(DjErrorException(DjError.DatabaseFailure))
        val existingByUri = repository.findByUri(uri.toString())
            .getOrElse { return Result.failure(it) }
        val existingByHash = if (existingByUri == null) {
            repository.findBySourceHash(identity.sourceHash).getOrElse { return Result.failure(it) }
        } else {
            null
        }
        val trackId = existingByUri?.id ?: existingByHash?.id ?: stableTrackId(identity.sourceHash)
        prepareAndCommit(trackId, uri, deck).getOrElse { return Result.failure(it) }

        val now = nowMs().coerceAtLeast(0L)
        val displayName = identity.displayName
            ?.takeIf(String::isNotBlank)
            ?.substringBeforeLast('.')
            ?.ifBlank { "Audio importado" }
            ?: "Audio importado"
        val track = existingByUri?.copy(
            title = displayName,
            sourceHash = identity.sourceHash,
            quickFingerprint = identity.quickFingerprint,
            mimeType = identity.mimeType,
            sizeBytes = identity.sizeBytes,
            lastModifiedMs = identity.lastModifiedMs,
            availability = TrackAvailability.AVAILABLE,
            updatedAtMs = now,
        ) ?: existingByHash?.let { canonicalTrack ->
            if (canonicalTrack.availability == TrackAvailability.AVAILABLE) {
                canonicalTrack.copy(
                    availability = TrackAvailability.AVAILABLE,
                    updatedAtMs = now,
                )
            } else {
                canonicalTrack.copy(
                    uri = uri.toString(),
                    sourceType = TrackSourceType.SAF,
                    title = displayName,
                    sourceHash = identity.sourceHash,
                    quickFingerprint = identity.quickFingerprint,
                    mimeType = identity.mimeType,
                    sizeBytes = identity.sizeBytes,
                    lastModifiedMs = identity.lastModifiedMs,
                    availability = TrackAvailability.AVAILABLE,
                    updatedAtMs = now,
                )
            }
        } ?: LibraryTrack(
            id = trackId,
            uri = uri.toString(),
            sourceType = TrackSourceType.SAF,
            title = displayName,
            artist = null,
            album = null,
            durationMs = 0L,
            sourceHash = identity.sourceHash,
            quickFingerprint = identity.quickFingerprint,
            mimeType = identity.mimeType,
            sizeBytes = identity.sizeBytes,
            lastModifiedMs = identity.lastModifiedMs,
            availability = TrackAvailability.AVAILABLE,
            sampleRate = null,
            channels = null,
            frameCount = null,
            importedAtMs = now,
            updatedAtMs = now,
        )
        repository.upsert(track).getOrElse { return Result.failure(it) }
        return Result.success(Unit)
    }

    suspend fun loadTrackToDeck(track: LibraryTrack, deck: DeckId): Result<Unit> {
        val uri = runCatching { Uri.parse(track.uri) }
            .getOrElse { return Result.failure(DjErrorException(DjError.InvalidSource)) }
        val identity = mediaIdentitySource?.read(track.uri)
            ?: return Result.failure(DjErrorException(DjError.InvalidSource))
        val currentIdentity = identity.getOrElse {
            trackRepository?.updateAvailability(track.id.value, TrackAvailability.MISSING, nowMs())
            return Result.failure(it)
        }
        val repository = trackRepository
            ?: return Result.failure(DjErrorException(DjError.DatabaseFailure))
        if (track.sourceHash != null && track.sourceHash != currentIdentity.sourceHash) {
            repository.updateAvailability(track.id.value, TrackAvailability.OUTDATED, nowMs())
            return Result.failure(DjErrorException(DjError.InvalidSource))
        }
        prepareAndCommit(track.id, uri, deck).getOrElse { return Result.failure(it) }
        repository.updateAvailability(track.id.value, TrackAvailability.AVAILABLE, nowMs())
        return Result.success(Unit)
    }

    suspend fun refreshTrackAvailability() {
        val repository = trackRepository ?: return
        val reader = mediaIdentitySource ?: return
        val tracks = repository.observeAll().first().getOrElse { return }
        tracks.forEach { track ->
            val next = reader.read(track.uri).fold(
                onSuccess = { identity ->
                    if (track.sourceHash != null && track.sourceHash != identity.sourceHash) {
                        TrackAvailability.OUTDATED
                    } else {
                        TrackAvailability.AVAILABLE
                    }
                },
                onFailure = { TrackAvailability.MISSING },
            )
            if (next != track.availability) {
                repository.updateAvailability(track.id.value, next, nowMs())
            }
        }
    }

    fun observeTracks(): Flow<Result<List<LibraryTrack>>> =
        when {
            trackRepository != null -> trackRepository.observeAll()
            databaseUnavailable -> flowOf(Result.failure(DjErrorException(DjError.DatabaseFailure)))
            else -> flowOf(Result.success(emptyList()))
        }

    fun close() {
        trackStore?.close()
    }

    private suspend fun prepareAndCommit(trackId: TrackId, uri: Uri, deck: DeckId): Result<Unit> {
        if (!audioEngine.capabilities.value.hasOutput) {
            return Result.failure(DjErrorException(DjError.EngineUnavailable))
        }
        val prepared = audioEngine.prepare(
            deck = deck,
            source = EngineSource.Original(trackId, uri.toString(), sourceSampleRate = null),
        ).getOrElse { return Result.failure(it) }
        val receipt = audioEngine.commit(prepared)
        return if (receipt.accepted) {
            Result.success(Unit)
        } else {
            Result.failure(DjErrorException(receipt.error ?: DjError.DecoderFailure))
        }
    }

    private fun stableTrackId(sourceHash: String): TrackId {
        val value = sourceHash.take(15).toLongOrNull(radix = 16)?.coerceAtLeast(1L) ?: 1L
        return TrackId(value)
    }
}

private enum class Destination(val label: String, val icon: ImageVector) {
    MIXER("MIXER", Icons.Filled.Tune),
    STEMS("STEMS", Icons.Filled.Layers),
    FX("FX", Icons.Filled.GraphicEq),
    LIBRARY("LIBRARY", Icons.Filled.MusicNote),
    PREP("PREP", Icons.Filled.Equalizer),
    EQ("EQ", Icons.Filled.GraphicEq),
    SETTINGS("SETTINGS", Icons.Filled.Settings),
}

private val NavigationDestinations = listOf(
    Destination.MIXER,
    Destination.STEMS,
    Destination.FX,
    Destination.LIBRARY,
    Destination.PREP,
    Destination.EQ,
)

@Composable
private fun DjApp(container: AppContainer) {
    var destination by remember { mutableStateOf(Destination.MIXER) }
    var importStatus by remember { mutableStateOf<String?>(null) }
    val mixerViewModel = remember { MixerViewModel(container.audioEngine) }
    val audioCapabilities by container.audioEngine.capabilities.collectAsStateWithLifecycle()
    val persistedTracksResult by container.observeTracks().collectAsStateWithLifecycle(
        initialValue = Result.success(emptyList()),
    )
    val persistedTracks = persistedTracksResult.getOrElse { emptyList() }
    val importScope = rememberCoroutineScope()
    LaunchedEffect(Unit) {
        withContext(Dispatchers.Default) { container.refreshTrackAvailability() }
    }
    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        importScope.launch {
            val result = withContext(Dispatchers.Default) {
                container.loadToDeck(uri, DeckId.A)
            }
            if (result.isSuccess) {
                importStatus = null
                destination = Destination.MIXER
            } else {
                importStatus = "No se pudo cargar el audio"
            }
        }
    }

    DjTheme {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = DjPalette.background,
            topBar = {
                StudioTopBar(
                    destination = destination,
                    audioActive = audioCapabilities.hasOutput,
                    onOpenSettings = { destination = Destination.SETTINGS },
                )
            },
        ) { paddingValues ->
            Box(modifier = Modifier.fillMaxSize().padding(paddingValues)) {
                Row(modifier = Modifier.fillMaxSize()) {
                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    when (destination) {
                        Destination.MIXER -> MixerScreen(
                            viewModel = mixerViewModel,
                            metadataByTrackId = persistedTracks.associate { track ->
                                track.id to MixerTrackMetadata(track.title, track.artist)
                            },
                        )
                        Destination.STEMS -> CompactStemsScreen(mixerViewModel)
                        Destination.FX -> UnavailableSurface(
                            title = "FX",
                            message = "Se habilitará cuando el motor confirme asignación y dry/wet.",
                            icon = Icons.Filled.GraphicEq,
                        )
                        Destination.LIBRARY -> CompactLibraryScreen(
                            persistedTracks = persistedTracks,
                            databaseError = persistedTracksResult.isFailure,
                            onImport = {
                                importStatus = null
                                importLauncher.launch(arrayOf("audio/*"))
                            },
                            onLoad = { track, deck ->
                                importScope.launch {
                                    val result = withContext(Dispatchers.Default) {
                                        container.loadTrackToDeck(track, deck)
                                    }
                                    if (result.isSuccess) {
                                        importStatus = null
                                        destination = Destination.MIXER
                                    } else {
                                        importStatus = "La pista ya no está disponible o cambió"
                                    }
                                }
                            },
                        )
                        Destination.PREP -> UnavailableSurface(
                            title = "PREP",
                            message = "Sin trabajos reales todavía. La cola aparecerá cuando exista el pipeline de preparación.",
                            icon = Icons.Filled.Equalizer,
                        )
                        Destination.EQ -> UnavailableSurface(
                            title = "EQ",
                            message = "Se habilitará cuando los seis parámetros procedan del snapshot del motor.",
                            icon = Icons.Filled.GraphicEq,
                        )
                        Destination.SETTINGS -> SettingsScreen()
                    }
                }
                SideNavigationRail(destination = destination, onDestinationSelected = { destination = it })
                }
            }
            importStatus?.let { message ->
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.BottomStart) {
                    Surface(
                        modifier = Modifier.padding(12.dp),
                        color = DjPalette.surfaceStrong,
                        shape = RoundedCornerShape(6.dp),
                    ) {
                        Text(
                            message,
                            color = DjPalette.warning,
                            modifier = Modifier.padding(10.dp),
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SideNavigationRail(
    destination: Destination,
    onDestinationSelected: (Destination) -> Unit,
) {
    NavigationRail(
        modifier = Modifier.fillMaxHeight().width(DjDimens.navigationRailWidth),
        containerColor = DjPalette.surface,
        header = { Spacer(Modifier.height(0.dp)) },
    ) {
        NavigationDestinations.forEach { item ->
            val selected = destination == item
            NavigationRailItem(
                selected = selected,
                onClick = { onDestinationSelected(item) },
                modifier = Modifier.height(52.dp),
                icon = { Icon(item.icon, contentDescription = item.label, modifier = Modifier.size(18.dp)) },
                label = { Text(item.label, style = MaterialTheme.typography.labelSmall, fontSize = 8.sp, maxLines = 1) },
                alwaysShowLabel = true,
                colors = NavigationRailItemDefaults.colors(
                    selectedIconColor = if (item == Destination.STEMS || item == Destination.FX) DjPalette.deckB else DjPalette.deckA,
                    selectedTextColor = if (item == Destination.STEMS || item == Destination.FX) DjPalette.deckB else DjPalette.deckA,
                    indicatorColor = if (item == Destination.STEMS || item == Destination.FX) DjPalette.deckB.copy(alpha = 0.16f) else DjPalette.deckA.copy(alpha = 0.16f),
                    unselectedIconColor = DjPalette.textMuted,
                    unselectedTextColor = DjPalette.textMuted,
                ),
            )
        }
    }
}

@Composable
private fun StudioTopBar(
    destination: Destination,
    audioActive: Boolean,
    onOpenSettings: () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    Box(
        modifier = Modifier.fillMaxWidth().height(DjDimens.topBarHeight).background(DjPalette.surface).padding(horizontal = 6.dp),
    ) {
        Row(modifier = Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            Box {
                IconButton(onClick = { menuExpanded = true }) {
                    Icon(Icons.Filled.Menu, contentDescription = "Abrir menú", tint = DjPalette.textSecondary)
                }
                DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                    DropdownMenuItem(
                        text = { Text("Settings") },
                        leadingIcon = { Icon(Icons.Filled.Settings, contentDescription = null) },
                        onClick = { menuExpanded = false; onOpenSettings() },
                    )
                }
            }
            Text("DJ", color = DjPalette.textPrimary, style = MaterialTheme.typography.titleMedium)
            Text(" / ${destination.label}", color = DjPalette.textSecondary, style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.weight(1f))
            Surface(Modifier.size(6.dp), CircleShape, color = if (audioActive) DjPalette.success else DjPalette.warning) {}
            Spacer(Modifier.width(6.dp))
            Text(
                if (audioActive) "AUDIO ACTIVO" else "MODO DEMO",
                color = DjPalette.textMuted,
                style = MaterialTheme.typography.labelSmall,
            )
        }
    }
    androidx.compose.material3.HorizontalDivider(color = DjPalette.divider)
}

@Composable
private fun UnavailableSurface(title: String, message: String, icon: ImageVector) {
    Box(modifier = Modifier.fillMaxSize().padding(DjDimens.pagePadding), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, contentDescription = null, tint = DjPalette.textMuted, modifier = Modifier.size(28.dp))
            Spacer(Modifier.height(8.dp))
            Text(title, color = DjPalette.textPrimary, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(4.dp))
            Text(message, color = DjPalette.textSecondary, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

internal class FakeAudioEngine(private val hasOutput: Boolean = false) : AudioEngine {
    private val snapshot = MutableStateFlow(
        EngineSnapshot(
            deckA = com.diego.dj.audio.api.DeckSnapshot(DeckId.A, TrackId(1)),
            deckB = com.diego.dj.audio.api.DeckSnapshot(DeckId.B, TrackId(2)),
        ),
    )
    private val event = MutableSharedFlow<EngineEvent>(extraBufferCapacity = 16)
    private val capability = MutableStateFlow(AudioCapabilities(hasOutput = hasOutput))
    private var lastParameterSequence = Long.MIN_VALUE

    override val snapshots = snapshot
    override val events: Flow<EngineEvent> = event
    override val capabilities = capability

    override suspend fun prepare(deck: DeckId, source: EngineSource): Result<PreparedLoad> =
        Result.success(PreparedLoad(requestId = 1, deck = deck, source = source))

    override fun commit(prepared: PreparedLoad): CommandReceipt =
        CommandReceipt(commandId = prepared.requestId, accepted = true)

    override fun submit(command: AudioCommand): CommandReceipt {
        val current = snapshot.value
        val deck = when (command) {
            is AudioCommand.Play -> command.deck
            is AudioCommand.Pause -> command.deck
            is AudioCommand.Seek -> command.deck
            is AudioCommand.SetCue -> command.deck
            is AudioCommand.ApplyStemPreset -> command.deck
        }
        val deckSnapshot = current.deck(deck)
        val updated = when (command) {
            is AudioCommand.Play -> deckSnapshot.copy(isPlaying = true)
            is AudioCommand.Pause -> deckSnapshot.copy(isPlaying = false)
            is AudioCommand.Seek -> deckSnapshot.copy(
                sourceFrame = command.sourceFrame.coerceTo(deckSnapshot.sourceFrameCount),
            )
            is AudioCommand.SetCue -> deckSnapshot.copy(
                sourceFrame = command.sourceFrame.coerceTo(deckSnapshot.sourceFrameCount),
                isPlaying = false,
            )
            is AudioCommand.ApplyStemPreset -> deckSnapshot.copy(preset = command.preset)
        }
        snapshot.value = current.updateDeck(updated)
        return CommandReceipt(command.commandId, accepted = true)
    }

    override fun setParameter(parameter: ContinuousParameter, value: Float, sequence: Long): Boolean {
        if (sequence <= lastParameterSequence) return false
        lastParameterSequence = sequence
        if (parameter == ContinuousParameter.CROSS_FADER) {
            snapshot.value = snapshot.value.copy(crossfader = value.coerceIn(0f, 1f))
        }
        return true
    }

    override suspend fun close() = Unit

    private fun SourceFrame.coerceTo(frameCount: Long): SourceFrame =
        SourceFrame(if (frameCount > 0L) value.coerceIn(0L, frameCount) else value)
}
