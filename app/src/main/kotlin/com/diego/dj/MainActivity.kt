package com.diego.dj

import android.content.pm.ActivityInfo
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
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
import com.diego.dj.designsystem.DjAdaptiveShell
import com.diego.dj.designsystem.DjDimens
import com.diego.dj.designsystem.DjLayout
import com.diego.dj.designsystem.DjPalette
import com.diego.dj.designsystem.DjTheme
import com.diego.dj.domain.TrackRepository
import com.diego.dj.feature.library.CompactLibraryScreen
import com.diego.dj.feature.mixer.MixerScreen
import com.diego.dj.feature.mixer.MixerViewModel
import com.diego.dj.feature.mixer.MixerTrackMetadata
import com.diego.dj.feature.mixer.toMixerTrackOptions
import com.diego.dj.feature.mixer.CompactStemsScreen
import com.diego.dj.feature.settings.SettingsScreen
import com.diego.dj.model.DeckId
import com.diego.dj.model.ImportedStemSet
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
import kotlinx.coroutines.flow.map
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
        // Edge-to-edge real: la ventana ocupa toda la pantalla, incluido el recorte de cámara, y la
        // UI se separa después con `safeDrawing`. Sin esto la barra de gestos o el notch se comen
        // controles en los móviles cuyo recorte cae en el lado largo.
        WindowCompat.setDecorFitsSystemWindows(window, false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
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
    private val stemSetStore: StemSetStore? = context?.let { appContext ->
        StemSetStore(
            roots = listOfNotNull(
                java.io.File(appContext.filesDir, "stems"),
                appContext.getExternalFilesDir("stems"),
            ),
            contentResolver = appContext.contentResolver,
        )
    }
    private val stemSetsState = MutableStateFlow<List<StemSetFiles>>(emptyList())
    private val trackStore: TrackStore? = trackStoreOverride ?: context?.let { appContext ->
        runCatching { DatabaseModule.createTrackStore(appContext) }.getOrNull()
    }
    private val databaseUnavailable = context != null && trackStore == null
    val trackRepository: TrackRepository? = trackStore?.let(::TrackRepositoryAdapter)

    /** Persistence for imported/generated stem sets (M08); shares the Room database with tracks. */
    val preparedStemStore: com.diego.dj.database.PreparedStemStore? =
        trackStore as? com.diego.dj.database.PreparedStemStore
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

    /** Sets de stems visibles para la UI; identidad y nombre, sin rutas. */
    val stemSets: Flow<List<ImportedStemSet>> =
        stemSetsState.map { sets -> sets.map(StemSetFiles::set) }

    fun refreshStemSets() {
        val store = stemSetStore ?: return
        stemSetsState.value = runCatching(store::scan).getOrDefault(emptyList())
    }

    /** Copia sets desde un árbol SAF al almacenamiento privado y reescanea. */
    fun importStemSets(tree: Uri): Result<Int> {
        val store = stemSetStore
            ?: return Result.failure(DjErrorException(DjError.EngineUnavailable))
        val imported = store.importFromTree(tree)
        refreshStemSets()
        return imported
    }

    suspend fun loadStemSetToDeck(set: ImportedStemSet, deck: DeckId): Result<Unit> {
        val store = stemSetStore
            ?: return Result.failure(DjErrorException(DjError.EngineUnavailable))
        if (!audioEngine.capabilities.value.hasOutput) {
            return Result.failure(DjErrorException(DjError.EngineUnavailable))
        }
        // Reescaneo previo: el usuario puede haber borrado la carpeta desde fuera de la app.
        val files = store.findByTrackId(set.trackId)?.files
            ?: return Result.failure(DjErrorException(DjError.InvalidSource))
        val prepared = audioEngine.prepare(
            deck = deck,
            source = EngineSource.Stems(
                trackId = set.trackId,
                mediaTokens = files.mapValues { (_, file) -> Uri.fromFile(file).toString() },
                sourceSampleRate = null,
            ),
        ).getOrElse { return Result.failure(it) }
        val receipt = audioEngine.commit(prepared)
        return if (receipt.accepted) {
            Result.success(Unit)
        } else {
            Result.failure(DjErrorException(receipt.error ?: DjError.DecoderFailure))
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

private val TOP_BAR_STATUS_MIN_WIDTH = 460.dp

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
    val stemSets by container.stemSets.collectAsStateWithLifecycle(initialValue = emptyList())
    val importScope = rememberCoroutineScope()
    LaunchedEffect(Unit) {
        withContext(Dispatchers.Default) {
            container.refreshTrackAvailability()
            container.refreshStemSets()
        }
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
    val importStemsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { tree: Uri? ->
        if (tree == null) return@rememberLauncherForActivityResult
        importScope.launch {
            val result = withContext(Dispatchers.Default) { container.importStemSets(tree) }
            importStatus = result.fold(
                onSuccess = { imported ->
                    if (imported > 0) null else "La carpeta no contiene sets de stems (vocals/drums/bass/other)"
                },
                onFailure = { "No se pudieron importar los stems" },
            )
        }
    }
    val onLoadStemSet: (ImportedStemSet, DeckId) -> Unit = { set, deck ->
        importScope.launch {
            val result = withContext(Dispatchers.Default) { container.loadStemSetToDeck(set, deck) }
            if (result.isSuccess) {
                importStatus = null
                destination = Destination.STEMS
            } else {
                importStatus = "No se pudo cargar el set de stems"
            }
        }
    }
    val stemTitlesByTrackId = stemSets.associate { set -> set.trackId to set.name }

    DjTheme {
        // El shell mide el área realmente utilizable —ya descontados notch, barra de gestos y
        // multi-window— y publica desde ahí las medidas adaptativas para toda la app.
        DjAdaptiveShell(
            modifier = Modifier
                .fillMaxSize()
                .background(DjPalette.background)
                .windowInsetsPadding(WindowInsets.safeDrawing),
        ) { layout ->
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = DjPalette.background,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                StudioTopBar(
                    destination = destination,
                    audioActive = audioCapabilities.hasOutput,
                    layout = layout,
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
                            trackOptions = toMixerTrackOptions(persistedTracks),
                            onLoadTrack = { deck, option ->
                                val track = persistedTracks.firstOrNull { it.id == option.trackId }
                                if (track == null) {
                                    importStatus = "La pista ya no está en la biblioteca"
                                } else {
                                    importScope.launch {
                                        val result = withContext(Dispatchers.Default) {
                                            container.loadTrackToDeck(track, deck)
                                        }
                                        importStatus = if (result.isSuccess) {
                                            null
                                        } else {
                                            "La pista ya no está disponible o cambió"
                                        }
                                    }
                                }
                            },
                        )
                        Destination.STEMS -> CompactStemsScreen(
                            viewModel = mixerViewModel,
                            titlesByTrackId = persistedTracks.associate { track -> track.id to track.title } +
                                stemTitlesByTrackId,
                            onOpenLibrary = { destination = Destination.LIBRARY },
                        )
                        Destination.FX -> UnavailableSurface(
                            title = "FX",
                            message = "Se habilitará cuando el motor confirme asignación y dry/wet.",
                            icon = Icons.Filled.GraphicEq,
                        )
                        Destination.LIBRARY -> CompactLibraryScreen(
                            persistedTracks = persistedTracks,
                            stemSets = stemSets,
                            databaseError = persistedTracksResult.isFailure,
                            onImport = {
                                importStatus = null
                                importLauncher.launch(arrayOf("audio/*"))
                            },
                            onImportStems = {
                                importStatus = null
                                importStemsLauncher.launch(null)
                            },
                            onLoadStems = onLoadStemSet,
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
                SideNavigationRail(
                    destination = destination,
                    layout = layout,
                    onDestinationSelected = { destination = it },
                )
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
}

@Composable
private fun SideNavigationRail(
    destination: Destination,
    layout: DjLayout,
    onDestinationSelected: (Destination) -> Unit,
) {
    // Rail propio en lugar de NavigationRail para poder fijar el ancho, ocultar etiquetas y
    // permitir scroll cuando la ventana no da para seis destinos de 48 dp.
    Column(
        modifier = Modifier
            .fillMaxHeight()
            .width(layout.railWidth)
            .background(DjPalette.surface)
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        NavigationDestinations.forEach { item ->
            val selected = destination == item
            NavigationRailItem(
                selected = selected,
                onClick = { onDestinationSelected(item) },
                modifier = Modifier.height(layout.railItemHeight),
                icon = {
                    Icon(
                        item.icon,
                        contentDescription = item.label,
                        modifier = Modifier.size(layout.scaled(18.dp, minDp = 15.dp)),
                    )
                },
                label = if (layout.showRailLabels) {
                    { Text(item.label, style = MaterialTheme.typography.labelSmall, maxLines = 1) }
                } else {
                    null
                },
                alwaysShowLabel = layout.showRailLabels,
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
    layout: DjLayout,
    onOpenSettings: () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val showStatusText = layout.width >= TOP_BAR_STATUS_MIN_WIDTH
    Box(
        modifier = Modifier.fillMaxWidth().height(layout.topBarHeight).background(DjPalette.surface).padding(horizontal = 6.dp),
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
            Text(
                "DJ",
                color = DjPalette.textPrimary,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
            )
            Text(
                " / ${destination.label}",
                color = DjPalette.textSecondary,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            Spacer(Modifier.weight(1f))
            val audioStatus = if (audioActive) "AUDIO ACTIVO" else "MODO DEMO"
            Surface(
                modifier = Modifier.size(6.dp).semantics { contentDescription = audioStatus },
                shape = CircleShape,
                color = if (audioActive) DjPalette.success else DjPalette.warning,
            ) {}
            if (showStatusText) {
                Spacer(Modifier.width(6.dp))
                Text(
                    audioStatus,
                    color = DjPalette.textMuted,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                )
            }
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
            // En modo demo ambos decks se comportan como sets de stems para que la superficie
            // STEMS sea explorable sin motor nativo.
            deckA = com.diego.dj.audio.api.DeckSnapshot(DeckId.A, TrackId(1), hasStems = true),
            deckB = com.diego.dj.audio.api.DeckSnapshot(DeckId.B, TrackId(2), hasStems = true),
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
            is AudioCommand.ApplyStemPreset -> deckSnapshot.copy(
                preset = command.preset,
                stemGains = command.preset.gains,
            )
        }
        snapshot.value = current.updateDeck(updated)
        return CommandReceipt(command.commandId, accepted = true)
    }

    override fun setParameter(parameter: ContinuousParameter, value: Float, sequence: Long): Boolean {
        if (sequence <= lastParameterSequence) return false
        lastParameterSequence = sequence
        if (parameter == ContinuousParameter.CROSS_FADER) {
            snapshot.value = snapshot.value.copy(crossfader = value.coerceIn(0f, 1f))
            return true
        }
        stemTargetFor(parameter)?.let { (deck, stem) ->
            val deckSnapshot = snapshot.value.deck(deck)
            snapshot.value = snapshot.value.updateDeck(
                deckSnapshot.copy(
                    stemGains = deckSnapshot.stemGains + (stem to value.coerceIn(0f, 1f)),
                ),
            )
        }
        return true
    }

    private fun stemTargetFor(parameter: ContinuousParameter): Pair<DeckId, com.diego.dj.model.Stem>? =
        when (parameter) {
            ContinuousParameter.DECK_A_STEM_VOCALS -> DeckId.A to com.diego.dj.model.Stem.VOCALS
            ContinuousParameter.DECK_A_STEM_DRUMS -> DeckId.A to com.diego.dj.model.Stem.DRUMS
            ContinuousParameter.DECK_A_STEM_BASS -> DeckId.A to com.diego.dj.model.Stem.BASS
            ContinuousParameter.DECK_A_STEM_OTHER -> DeckId.A to com.diego.dj.model.Stem.OTHER
            ContinuousParameter.DECK_B_STEM_VOCALS -> DeckId.B to com.diego.dj.model.Stem.VOCALS
            ContinuousParameter.DECK_B_STEM_DRUMS -> DeckId.B to com.diego.dj.model.Stem.DRUMS
            ContinuousParameter.DECK_B_STEM_BASS -> DeckId.B to com.diego.dj.model.Stem.BASS
            ContinuousParameter.DECK_B_STEM_OTHER -> DeckId.B to com.diego.dj.model.Stem.OTHER
            else -> null
        }

    override suspend fun close() = Unit

    private fun SourceFrame.coerceTo(frameCount: Long): SourceFrame =
        SourceFrame(if (frameCount > 0L) value.coerceIn(0L, frameCount) else value)
}
