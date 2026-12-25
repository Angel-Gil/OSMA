package com.ytma.app.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.ytma.app.R
import com.ytma.app.di.AppContainer
import com.ytma.app.domain.model.AudioQuality
import com.ytma.app.domain.model.CollectionSummary
import com.ytma.app.domain.model.CollectionType
import com.ytma.app.domain.model.DownloadFormat
import com.ytma.app.domain.model.Track
import com.ytma.app.ui.auth.WebViewLoginActivity
import com.ytma.app.ui.components.DownloadProgressBar
import com.ytma.app.ui.components.MiniPlayerBar
import com.ytma.app.ui.components.OfflineStatusBanner
import com.ytma.app.ui.state.ArtistViewModel
import com.ytma.app.ui.state.CollectionViewModel
import com.ytma.app.ui.state.HomeViewModel
import com.ytma.app.ui.state.LibraryViewModel
import com.ytma.app.ui.state.PlayerViewModel
import com.ytma.app.ui.state.SearchViewModel
import com.ytma.app.ui.theme.DisplayRefreshRateController
import com.ytma.app.ui.theme.YtmaBackground
import com.ytma.app.ui.theme.YtmaSurface
import com.ytma.app.ui.theme.YtmaTheme
import com.ytma.app.ui.theme.rememberArtworkPalette
import com.ytma.app.ui.theme.rememberYtmaWindowMetrics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val ROUTE_HOME = "home"
private const val ROUTE_SEARCH = "search"
private const val ROUTE_LIBRARY = "library"
private const val ROUTE_COLLECTION = "collection/{browseId}"
private const val ROUTE_ARTIST = "artist/{browseId}"

private data class QueuedDownloadForFolder(
    val pending: PendingDownload,
    val format: DownloadFormat,
    val quality: AudioQuality
)

@Composable
fun YtmaRootScreen(container: AppContainer) {
    val context = LocalContext.current
    val uiScope = rememberCoroutineScope()
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val metrics = rememberYtmaWindowMetrics()

    val homeViewModel: HomeViewModel = viewModel(factory = HomeViewModel.Factory(container.musicRepository))
    val searchViewModel: SearchViewModel = viewModel(
        factory = SearchViewModel.Factory(container.musicRepository, container.sessionStore)
    )
    val playerViewModel: PlayerViewModel = viewModel(factory = PlayerViewModel.Factory(container.queuePlaybackManager))
    val libraryViewModel: LibraryViewModel = viewModel(
        factory = LibraryViewModel.Factory(
            container.musicRepository, container.sessionStore,
            container.playbackExtrasCoordinator, container.audioOfflineStore
        )
    )

    val homeState by homeViewModel.uiState.collectAsState()
    val searchState by searchViewModel.uiState.collectAsState()
    val libraryState by libraryViewModel.uiState.collectAsState()
    val downloadedTracks by libraryViewModel.downloadedTracks.collectAsState()
    val activeDownloadProgress by libraryViewModel.activeDownloadProgress.collectAsState()
    val playbackState by playerViewModel.state.collectAsState()
    val extrasState by container.playbackExtrasCoordinator.extrasState.collectAsState()
    val downloadNotice by container.audioOfflineStore.completionNotice.collectAsState()
    val equalizerState by container.audioEqualizerController.state.collectAsState()
    val availableUpdate by container.appUpdateManager.availableUpdate.collectAsState()
    val updateStatusMessage by container.appUpdateManager.checkStatusMessage.collectAsState()
    val openNowPlayingEvent by container.queuePlaybackManager.openNowPlayingEvent.collectAsState()
    val palette = rememberArtworkPalette(playbackState.currentTrack?.highResArtworkUrl)

    var showNowPlaying by remember { mutableStateOf(false) }
    LaunchedEffect(openNowPlayingEvent) {
        if (openNowPlayingEvent > 0L) showNowPlaying = true
    }
    var showQueueSheet by remember { mutableStateOf(false) }
    var showAccountSheet by remember { mutableStateOf(false) }
    var showEqualizerSheet by remember { mutableStateOf(false) }
    var showAudioTuningSheet by remember { mutableStateOf(false) }
    var showRecapSheet by remember { mutableStateOf(false) }
    var showCreatePlaylistDialog by remember { mutableStateOf(false) }
    var showQualityOnlyDialog by remember { mutableStateOf(false) }
    var oledSaverActive by remember { mutableStateOf(false) }
    var lastInteractionMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var trackForPlaylist by remember { mutableStateOf<Track?>(null) }
    var pendingDownload by remember { mutableStateOf<PendingDownload?>(null) }
    var queuedDownloadForFolder by remember { mutableStateOf<QueuedDownloadForFolder?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }

    val audioPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }
    val deviceAudioPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            libraryViewModel.loadDeviceTracks(context)
        } else {
            uiScope.launch { snackbarHostState.showSnackbar("Permiso de audio denegado") }
        }
    }
    val requestDeviceAudioScan: () -> Unit = {
        val granted = ContextCompat.checkSelfPermission(context, audioPermission) == PackageManager.PERMISSION_GRANTED
        if (granted) libraryViewModel.loadDeviceTracks(context) else deviceAudioPermissionLauncher.launch(audioPermission)
    }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        uiScope.launch {
            runCatching {
                val json = libraryViewModel.exportBackupJson()
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray()) }
                }
            }.onSuccess {
                snackbarHostState.showSnackbar("Respaldo exportado correctamente")
            }.onFailure { error ->
                snackbarHostState.showSnackbar(error.message ?: "No se pudo exportar el respaldo")
            }
        }
    }
    val importBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        uiScope.launch {
            runCatching {
                val raw = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
                }
                libraryViewModel.importBackupJson(raw)
            }.onSuccess { summary ->
                snackbarHostState.showSnackbar(
                    "Importado: +${summary.likesAdded} fav, +${summary.playlistsAdded} listas, +${summary.historyAdded} historial"
                )
            }.onFailure { error ->
                snackbarHostState.showSnackbar(error.message ?: "Respaldo inválido")
            }
        }
    }

    val folderPickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { treeUri ->
        val pendingForFolder = queuedDownloadForFolder
        queuedDownloadForFolder = null
        if (treeUri != null) {
            runCatching {
                val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                context.contentResolver.takePersistableUriPermission(treeUri, flags)
            }
            if (pendingForFolder != null) {
                libraryViewModel.enqueueDownload(pendingForFolder.pending.tracks, pendingForFolder.quality, pendingForFolder.format, treeUri.toString())
                uiScope.launch { snackbarHostState.showSnackbar("Descargando en la carpeta elegida…") }
            } else {
                libraryViewModel.setDownloadTreeUri(treeUri.toString())
                uiScope.launch { snackbarHostState.showSnackbar("Carpeta de descargas actualizada") }
            }
        }
    }

    val startDownloadFlow: (PendingDownload, DownloadFormat, AudioQuality) -> Unit = { request, format, quality ->
        if (libraryState.askDownloadFolder) {
            queuedDownloadForFolder = QueuedDownloadForFolder(request, format, quality)
            folderPickerLauncher.launch(null)
        } else {
            libraryViewModel.enqueueDownload(request.tracks, quality, format)
            uiScope.launch {
                snackbarHostState.showSnackbar(
                    if (request.tracks.size == 1) "Descargando ${request.label} (${format.storageKey})…"
                    else "Descargando ${request.tracks.size} canciones (${format.storageKey})…"
                )
            }
        }
    }

    val requestDownload: (PendingDownload) -> Unit = { request ->
        if (libraryState.alwaysUseDownloadOptions) {
            startDownloadFlow(request, libraryState.preferredFormat, libraryState.preferredQuality)
        } else {
            pendingDownload = request
        }
    }

    val loginLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val cookie = result.data?.getStringExtra(WebViewLoginActivity.EXTRA_COOKIE)
            if (!cookie.isNullOrBlank()) libraryViewModel.onCookieCaptured(cookie) { homeViewModel.retry() }
        }
    }

    LaunchedEffect(libraryState.oledModeEnabled, libraryState.oledTimeoutSeconds, lastInteractionMs, oledSaverActive) {
        if (!libraryState.oledModeEnabled) { oledSaverActive = false; return@LaunchedEffect }
        if (oledSaverActive) return@LaunchedEffect
        delay(libraryState.oledTimeoutSeconds * 1_000L)
        oledSaverActive = true
    }
    LaunchedEffect(libraryState.refreshRatePreference, oledSaverActive) {
        val activity = context as? Activity ?: return@LaunchedEffect
        DisplayRefreshRateController.apply(activity, libraryState.refreshRatePreference, forceBattery60 = oledSaverActive)
    }
    LaunchedEffect(libraryState.beatPulseEnabled, libraryState.visualizerEnabled) {
        container.audioBeatMonitor.analysisEnabled = libraryState.beatPulseEnabled || libraryState.visualizerEnabled
        if (!container.audioBeatMonitor.analysisEnabled) {
            container.audioBeatMonitor.reset()
        }
    }

    BackHandler(enabled = !oledSaverActive && (showQueueSheet || showEqualizerSheet || showAudioTuningSheet || showRecapSheet || showNowPlaying)) {
        when {
            showAudioTuningSheet -> showAudioTuningSheet = false
            showEqualizerSheet -> showEqualizerSheet = false
            showQueueSheet -> showQueueSheet = false
            showRecapSheet -> showRecapSheet = false
            else -> showNowPlaying = false
        }
    }
    LaunchedEffect(playbackState.errorMessage) {
        val message = playbackState.errorMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        playerViewModel.dismissError()
    }
    LaunchedEffect(extrasState.skipNotice) {
        val notice = extrasState.skipNotice ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(notice)
        container.playbackExtrasCoordinator.clearNotice()
    }
    LaunchedEffect(downloadNotice) {
        val notice = downloadNotice ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(notice)
        container.audioOfflineStore.clearCompletionNotice()
    }
    LaunchedEffect(updateStatusMessage) {
        val notice = updateStatusMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(notice)
        container.appUpdateManager.clearStatusMessage()
    }

    val openArtist: (String) -> Unit = { browseId ->
        showNowPlaying = false
        navController.navigate("artist/${Uri.encode(browseId)}")
    }
    val openCollectionById: (String) -> Unit = { browseId ->
        showNowPlaying = false
        navController.navigate("collection/${Uri.encode(browseId)}")
    }
    val openCollectionSummary: (CollectionSummary) -> Unit = { summary ->
        if (summary.type == CollectionType.ARTIST) openArtist(summary.browseId) else openCollectionById(summary.browseId)
    }
    val openDownloadTrack: (Track) -> Unit = { track -> requestDownload(PendingDownload(track.title, listOf(track))) }
    val baseBg = if (libraryState.amoledThemeEnabled) Color.Black else YtmaBackground
    val washAlpha = 0.85f * libraryState.ambientIntensity.factor
    val ambientWash = if (libraryState.amoledThemeEnabled && washAlpha == 0f) {
        Brush.verticalGradient(listOf(Color.Black, Color.Black))
    } else {
        Brush.verticalGradient(listOf(palette.deepAmbient.copy(alpha = washAlpha), baseBg, baseBg))
    }
    val navBg = if (libraryState.amoledThemeEnabled) Color(0xF5060609) else YtmaSurface.copy(alpha = 0.96f)
    val navItemColors = NavigationBarItemDefaults.colors(
        selectedIconColor = palette.accent, selectedTextColor = palette.accent,
        indicatorColor = palette.accent.copy(alpha = 0.16f)
    )
    val railItemColors = NavigationRailItemDefaults.colors(
        selectedIconColor = palette.accent, selectedTextColor = palette.accent,
        indicatorColor = palette.accent.copy(alpha = 0.16f)
    )

    val navigateHome: () -> Unit = {
        navController.navigate(ROUTE_HOME) { popUpTo(ROUTE_HOME) { inclusive = true }; launchSingleTop = true }
    }
    val navigateSearch: () -> Unit = {
        navController.navigate(ROUTE_SEARCH) { popUpTo(ROUTE_HOME); launchSingleTop = true }
    }
    val navigateLibrary: () -> Unit = {
        libraryViewModel.refreshAll()
        navController.navigate(ROUTE_LIBRARY) { popUpTo(ROUTE_HOME); launchSingleTop = true }
    }

    val mainContent: @Composable (Modifier) -> Unit = { hostModifier ->
        Column(modifier = hostModifier) {
            OfflineStatusBanner(banner = playbackState.connectivityBanner)
            DownloadProgressBar(progress = activeDownloadProgress, accentColor = palette.accent)
            NavHost(navController = navController, startDestination = ROUTE_HOME, modifier = Modifier.weight(1f)) {
                composable(ROUTE_HOME) {
                    HomeScreen(
                        uiState = homeState, activeTrackId = playbackState.currentTrack?.id, accentColor = palette.accent,
                        downloadedTrackIds = playbackState.downloadedTrackIds, preloadedTrackIds = playbackState.preloadedTrackIds,
                        activeDownloadProgress = activeDownloadProgress,
                        onSelectChip = homeViewModel::loadHome, onRefresh = homeViewModel::retry,
                        onPlayTrack = playerViewModel::playTrackWithRadio, onPlayNext = playerViewModel::playNext,
                        onAddToQueue = playerViewModel::addToQueue, onAddToPlaylist = { trackForPlaylist = it },
                        onDownloadTrack = openDownloadTrack, onRemoveDownload = libraryViewModel::removeDownload,
                        onOpenCollection = openCollectionSummary,
                        onOpenArtist = openArtist
                    )
                }
                composable(ROUTE_SEARCH) {
                    SearchScreen(
                        uiState = searchState, activeTrackId = playbackState.currentTrack?.id, accentColor = palette.accent,
                        downloadedTrackIds = playbackState.downloadedTrackIds, preloadedTrackIds = playbackState.preloadedTrackIds,
                        activeDownloadProgress = activeDownloadProgress,
                        onQueryChange = searchViewModel::onQueryChange,
                        onSelectFilter = searchViewModel::selectFilter,
                        onApplySuggestion = searchViewModel::applySuggestion,
                        onRemoveRecent = searchViewModel::removeRecent,
                        onClearRecents = searchViewModel::clearRecents,
                        onSubmitSearch = searchViewModel::submitSearch,
                        onClearQuery = searchViewModel::clearQuery,
                        onPlayTrack = playerViewModel::playTrackWithRadio,
                        onPlayNext = playerViewModel::playNext,
                        onAddToQueue = playerViewModel::addToQueue,
                        onAddToPlaylist = { trackForPlaylist = it },
                        onDownloadTrack = openDownloadTrack,
                        onRemoveDownload = libraryViewModel::removeDownload,
                        onOpenCollection = openCollectionSummary,
                        onOpenArtist = openArtist
                    )
                }
                composable(ROUTE_LIBRARY) {
                    LibraryScreen(
                        uiState = libraryState, downloadedTracks = downloadedTracks,
                        activeDownloadProgress = activeDownloadProgress, preloadedTrackIds = playbackState.preloadedTrackIds,
                        activeTrackId = playbackState.currentTrack?.id, accentColor = palette.accent,
                        onOpenAccountSheet = { showAccountSheet = true },
                        onOpenRecapClick = { libraryViewModel.loadRecap(); showRecapSheet = true },
                        onRequestDeviceAudioScan = requestDeviceAudioScan,
                        onCreatePlaylistClick = { showCreatePlaylistDialog = true },
                        onSelectTab = libraryViewModel::selectTab, onClearHistory = libraryViewModel::clearHistory,
                        onRetry = libraryViewModel::refreshAll, onPlayTrack = playerViewModel::playTrackWithRadio,
                        onPlayCollection = { tracks, index -> playerViewModel.playCollection(tracks, index, false) },
                        onPlayNext = playerViewModel::playNext, onAddToQueue = playerViewModel::addToQueue,
                        onAddToPlaylist = { trackForPlaylist = it }, onDownloadTrack = openDownloadTrack,
                        onRemoveDownload = libraryViewModel::removeDownload,
                        onOpenCollection = openCollectionSummary,
                        onOpenArtist = openArtist
                    )
                }
                composable(ROUTE_COLLECTION, arguments = listOf(navArgument("browseId") { type = NavType.StringType })) { entry ->
                    val browseId = Uri.decode(entry.arguments?.getString("browseId").orEmpty())
                    val collectionViewModel: CollectionViewModel = viewModel(factory = CollectionViewModel.Factory(container.musicRepository))
                    val collectionState by collectionViewModel.uiState.collectAsState()
                    LaunchedEffect(browseId) { collectionViewModel.loadCollection(browseId) }
                    CollectionScreen(
                        uiState = collectionState, activeTrackId = playbackState.currentTrack?.id,
                        downloadedTrackIds = playbackState.downloadedTrackIds, preloadedTrackIds = playbackState.preloadedTrackIds,
                        activeDownloadProgress = activeDownloadProgress,
                        onBack = { navController.popBackStack() }, onRetry = { collectionViewModel.loadCollection(browseId, force = true) },
                        onPlayCollection = playerViewModel::playCollection,
                        onDownloadCollection = { title, tracks -> requestDownload(PendingDownload(title, tracks)) },
                        onDeleteLocalPlaylist = { collectionViewModel.deleteLocalPlaylist { libraryViewModel.refreshAll(); navController.popBackStack() } },
                        onRemoveFromLocalPlaylist = { videoId -> collectionViewModel.removeTrackFromLocalPlaylist(videoId); libraryViewModel.refreshAll() },
                        onPlayNext = playerViewModel::playNext, onAddToQueue = playerViewModel::addToQueue,
                        onAddToPlaylist = { trackForPlaylist = it }, onDownloadTrack = openDownloadTrack,
                        onRemoveDownload = libraryViewModel::removeDownload, onStartRadio = playerViewModel::startRadio
                    )
                }
                composable(ROUTE_ARTIST, arguments = listOf(navArgument("browseId") { type = NavType.StringType })) { entry ->
                    val browseId = Uri.decode(entry.arguments?.getString("browseId").orEmpty())
                    val artistViewModel: ArtistViewModel = viewModel(
                        key = "artist_$browseId",
                        factory = ArtistViewModel.Factory(browseId, container.musicRepository)
                    )
                    val artistState by artistViewModel.uiState.collectAsState()
                    ArtistScreen(
                        uiState = artistState,
                        activeTrackId = playbackState.currentTrack?.id,
                        downloadedIds = playbackState.downloadedTrackIds,
                        preloadedIds = playbackState.preloadedTrackIds,
                        activeDownloadProgress = activeDownloadProgress,
                        accentColor = palette.accent,
                        onBack = { navController.popBackStack() },
                        onRetry = artistViewModel::retry,
                        onPlayTracks = { tracks, idx -> playerViewModel.playCollection(tracks, idx, false) },
                        onStartRadio = playerViewModel::startRadio,
                        onPlayNext = playerViewModel::playNext,
                        onAddToQueue = playerViewModel::addToQueue,
                        onAddToPlaylist = { trackForPlaylist = it },
                        onDownloadTrack = openDownloadTrack,
                        onOpenCollection = openCollectionSummary
                    )
                }
            }
            if (metrics.useNavigationRail && playbackState.currentTrack != null && !showNowPlaying) {
                MiniPlayerBar(
                    playbackState = playbackState,
                    positionMsFlow = playerViewModel.positionMs,
                    palette = palette,
                    onOpenNowPlaying = { showNowPlaying = true },
                    onTogglePlayPause = playerViewModel::togglePlayPause,
                    onSkipNext = playerViewModel::skipNext,
                    onSkipPrevious = playerViewModel::skipPrevious
                )
            }
        }
    }

    YtmaTheme(amoledBlack = libraryState.amoledThemeEnabled) {
    Box(
        modifier = Modifier.fillMaxSize().background(ambientWash).pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    awaitPointerEvent(PointerEventPass.Initial)
                    lastInteractionMs = System.currentTimeMillis()
                }
            }
        }
    ) {
        if (metrics.useNavigationRail) {
            Scaffold(containerColor = Color.Transparent) { innerPadding ->
                Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                    NavigationRail(containerColor = navBg, modifier = Modifier.fillMaxHeight()) {
                        Spacer(modifier = Modifier.weight(1f))
                        NavigationRailItem(
                            selected = currentRoute == ROUTE_HOME,
                            onClick = navigateHome,
                            icon = { Icon(Icons.Filled.Home, contentDescription = null) },
                            label = { Text(stringResource(R.string.nav_home)) }, colors = railItemColors
                        )
                        NavigationRailItem(
                            selected = currentRoute == ROUTE_SEARCH,
                            onClick = navigateSearch,
                            icon = { Icon(Icons.Filled.Search, contentDescription = null) },
                            label = { Text(stringResource(R.string.nav_search)) }, colors = railItemColors
                        )
                        NavigationRailItem(
                            selected = currentRoute == ROUTE_LIBRARY,
                            onClick = navigateLibrary,
                            icon = { Icon(Icons.Filled.LibraryMusic, contentDescription = null) },
                            label = { Text(stringResource(R.string.nav_library)) }, colors = railItemColors
                        )
                        Spacer(modifier = Modifier.weight(1f))
                    }
                    mainContent(Modifier.weight(1f).fillMaxHeight())
                }
            }
        } else {
            Scaffold(
                containerColor = Color.Transparent,
                bottomBar = {
                    Column {
                        if (playbackState.currentTrack != null && !showNowPlaying) {
                            MiniPlayerBar(
                                playbackState = playbackState,
                                positionMsFlow = playerViewModel.positionMs,
                                palette = palette,
                                onOpenNowPlaying = { showNowPlaying = true },
                                onTogglePlayPause = playerViewModel::togglePlayPause,
                                onSkipNext = playerViewModel::skipNext,
                                onSkipPrevious = playerViewModel::skipPrevious
                            )
                        }
                        NavigationBar(containerColor = navBg) {
                            NavigationBarItem(
                                selected = currentRoute == ROUTE_HOME, onClick = navigateHome,
                                icon = { Icon(Icons.Filled.Home, contentDescription = null) },
                                label = { Text(stringResource(R.string.nav_home)) }, colors = navItemColors
                            )
                            NavigationBarItem(
                                selected = currentRoute == ROUTE_SEARCH, onClick = navigateSearch,
                                icon = { Icon(Icons.Filled.Search, contentDescription = null) },
                                label = { Text(stringResource(R.string.nav_search)) }, colors = navItemColors
                            )
                            NavigationBarItem(
                                selected = currentRoute == ROUTE_LIBRARY, onClick = navigateLibrary,
                                icon = { Icon(Icons.Filled.LibraryMusic, contentDescription = null) },
                                label = { Text(stringResource(R.string.nav_library)) }, colors = navItemColors
                            )
                        }
                    }
                }
            ) { innerPadding ->
                mainContent(Modifier.fillMaxSize().padding(innerPadding))
            }
        }

        AnimatedVisibility(visible = showNowPlaying && playbackState.currentTrack != null, enter = slideInVertically { it }, exit = slideOutVertically { it }) {
            NowPlayingScreen(
                playbackState = playbackState,
                positionMsFlow = playerViewModel.positionMs,
                bufferedFractionFlow = playerViewModel.bufferedFraction,
                extrasState = extrasState,
                palette = palette,
                backdropStyle = libraryState.backdropStyle,
                beatPulseEnabled = libraryState.beatPulseEnabled,
                visualizerEnabled = libraryState.visualizerEnabled,
                beatMonitor = container.audioBeatMonitor,
                equalizerEnabled = equalizerState.enabled,
                activeDownloadProgress = activeDownloadProgress,
                onCollapse = { showNowPlaying = false }, onTogglePlayPause = playerViewModel::togglePlayPause,
                onSeekTo = playerViewModel::seekTo, onSkipNext = playerViewModel::skipNext,
                onSkipPrevious = playerViewModel::skipPrevious, onSelectQueueIndex = playerViewModel::playQueueIndex,
                onToggleShuffle = playerViewModel::toggleShuffle, onCycleRepeat = playerViewModel::cycleRepeat,
                onToggleLike = container.playbackExtrasCoordinator::toggleLike, onAddToPlaylist = { trackForPlaylist = it },
                onDownloadTrack = openDownloadTrack, onOpenEqualizer = { showEqualizerSheet = true },
                onOpenAudioTuning = { showAudioTuningSheet = true },
                onOpenQueue = { showQueueSheet = true },
                onOpenArtist = openArtist,
                onOpenAlbum = openCollectionById,
                onAdjustLyricsOffset = container.playbackExtrasCoordinator::adjustLyricsOffset,
                onResetLyricsOffset = container.playbackExtrasCoordinator::resetLyricsOffset
            )
        }

        YtmaRootOverlays(
            playbackState = playbackState, extrasState = extrasState, libraryState = libraryState,
            equalizerState = equalizerState,
            appVersionName = container.appUpdateManager.currentVersion,
            availableUpdate = availableUpdate,
            accentColor = palette.accent,
            snackbarHostState = snackbarHostState, uiScope = uiScope, showQueueSheet = showQueueSheet,
            showAccountSheet = showAccountSheet, showEqualizerSheet = showEqualizerSheet,
            showAudioTuningSheet = showAudioTuningSheet, showRecapSheet = showRecapSheet,
            showCreatePlaylistDialog = showCreatePlaylistDialog, showQualityOnlyDialog = showQualityOnlyDialog,
            oledSaverActive = oledSaverActive, trackForPlaylist = trackForPlaylist, pendingDownload = pendingDownload,
            onDismissQueue = { showQueueSheet = false },
            onSelectQueueIndex = playerViewModel::playQueueIndex,
            onRemoveQueueIndex = playerViewModel::removeFromQueue,
            onMoveQueueItem = playerViewModel::moveQueueItem,
            onClearUpcomingQueue = playerViewModel::clearUpcomingQueue,
            onSaveQueueAsPlaylist = {
                val queueTracks = playbackState.queue
                if (queueTracks.isNotEmpty()) {
                    libraryViewModel.saveTracksAsPlaylist("Cola ${queueTracks.first().title.take(18)}", queueTracks) { count ->
                        uiScope.launch { snackbarHostState.showSnackbar("Playlist guardada ($count canciones)") }
                    }
                    showQueueSheet = false
                }
            },
            onDismissAccount = { showAccountSheet = false },
            onToggleSponsorBlock = container.playbackExtrasCoordinator::setSponsorBlockEnabled,
            onToggleWifiOnly = libraryViewModel::setWifiOnlyDownloads,
            onToggleBluetoothAutoResume = libraryViewModel::setBluetoothAutoResume,
            onToggleVolumeNorm = playerViewModel::setVolumeNormalization,
            onToggleAutoplay = { enabled ->
                libraryViewModel.setAutoplayEnabled(enabled)
                playerViewModel.setAutoplayEnabled(enabled)
            },
            onSelectRefreshRate = libraryViewModel::setRefreshRatePreference,
            onSelectBackdropStyle = libraryViewModel::setBackdropStyle,
            onToggleBeatPulse = libraryViewModel::setBeatPulseEnabled,
            onToggleVisualizer = libraryViewModel::setVisualizerEnabled,
            onToggleAmoledTheme = libraryViewModel::setAmoledThemeEnabled,
            onSelectAmbientIntensity = libraryViewModel::setAmbientIntensity,
            onExportBackupClick = { exportBackupLauncher.launch("ytma_respaldo.json") },
            onImportBackupClick = { importBackupLauncher.launch(arrayOf("application/json", "*/*")) },
            onOpenQualityDialog = { showQualityOnlyDialog = true },
            onOpenEqualizer = { showEqualizerSheet = true },
            onCheckUpdatesClick = container.appUpdateManager::checkNowManual,
            onDownloadUpdateClick = { info ->
                container.appUpdateManager.dismissUpdateDialog()
                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(info.targetOpenUrl))) }
            },
            onDismissUpdateDialog = container.appUpdateManager::dismissUpdateDialog,
            onDismissEqualizer = { showEqualizerSheet = false },
            onDismissAudioTuning = { showAudioTuningSheet = false },
            onSpeedChange = playerViewModel::setPlaybackSpeed,
            onPitchChange = playerViewModel::setPlaybackPitch,
            onSkipSilenceChange = playerViewModel::setSkipSilence,
            onCrossfadeChange = playerViewModel::setCrossfadeSeconds,
            onResetAudioTuning = playerViewModel::resetAudioTuning,
            onDismissRecap = { showRecapSheet = false },
            onSelectRecapWindow = libraryViewModel::loadRecap,
            onPlayTrackFromRecap = playerViewModel::playTrackWithRadio,
            onOpenArtistFromRecap = openArtist,
            onToggleEqEnabled = container.audioEqualizerController::setEnabled,
            onSelectEqPreset = container.audioEqualizerController::selectPreset,
            onEqBandChange = container.audioEqualizerController::setBandLevel,
            onEqBassBoostChange = container.audioEqualizerController::setBassBoostPercent,
            onEqVirtualizerChange = container.audioEqualizerController::setVirtualizerPercent,
            onEqResetFlat = container.audioEqualizerController::resetFlat,
            onChooseDownloadFolder = { queuedDownloadForFolder = null; folderPickerLauncher.launch(null) },
            onResetDownloadFolder = { libraryViewModel.setDownloadTreeUri(null) },
            onToggleAskFolder = libraryViewModel::setAskDownloadFolder,
            onToggleAskFormat = libraryViewModel::setAskFormatBeforeDownload,
            onToggleOledMode = libraryViewModel::setOledModeEnabled,
            onSelectOledTimeout = libraryViewModel::setOledTimeoutSeconds,
            onSignInClick = { loginLauncher.launch(Intent(context, WebViewLoginActivity::class.java)) },
            onSignOutClick = { libraryViewModel.signOut { homeViewModel.retry() } },
            onAddTrackToExistingPlaylist = { playlistId, title ->
                val target = trackForPlaylist ?: return@YtmaRootOverlays
                libraryViewModel.addTrackToPlaylist(playlistId, target) { added ->
                    uiScope.launch { snackbarHostState.showSnackbar(if (added) "Guardada en $title" else "Ya estaba en $title") }
                }
                trackForPlaylist = null
            },
            onOpenCreatePlaylist = { showCreatePlaylistDialog = true }, onDismissPlaylistSheet = { trackForPlaylist = null },
            onCreatePlaylist = { title -> libraryViewModel.createPlaylist(title, trackForPlaylist); showCreatePlaylistDialog = false; trackForPlaylist = null },
            onDismissCreatePlaylist = { showCreatePlaylistDialog = false },
            onConfirmDownload = { request, format, quality, alwaysUse ->
                libraryViewModel.setDownloadPreferences(format, quality, alwaysUse)
                pendingDownload = null
                startDownloadFlow(request, format, quality)
            },
            onDismissDownload = { pendingDownload = null },
            onConfirmDefaultQuality = { format, quality, alwaysUse ->
                libraryViewModel.setDownloadPreferences(format, quality, alwaysUse)
                container.queuePreloader.triggerRefresh()
                showQualityOnlyDialog = false
            },
            onDismissQualityDialog = { showQualityOnlyDialog = false },
            onWakeOled = { oledSaverActive = false; lastInteractionMs = System.currentTimeMillis() }
        )

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = if (showNowPlaying) 24.dp else 96.dp, start = 12.dp, end = 12.dp)
        )
    }
    }
}
