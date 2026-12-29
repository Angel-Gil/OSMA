package com.osma.app.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.view.View
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.SideEffect
import androidx.core.view.WindowCompat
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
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
import com.osma.app.R
import com.osma.app.data.links.UniversalLinkResolver
import com.osma.app.data.migration.LegacyYtmaMigrationHelper
import com.osma.app.data.migration.LegacyYtmaStatus
import com.osma.app.di.AppContainer
import com.osma.app.domain.model.AppIncomingAction
import com.osma.app.domain.model.AppVisualStyle
import com.osma.app.domain.model.AudioQuality
import com.osma.app.domain.model.CollectionSummary
import com.osma.app.domain.model.CollectionType
import com.osma.app.domain.model.DownloadFormat
import com.osma.app.domain.model.ExternalMusicPlatform
import com.osma.app.domain.model.LibraryTab
import com.osma.app.domain.model.PlayerColorSource
import com.osma.app.domain.model.PlaylistMatchItem
import com.osma.app.domain.model.PlaylistTransferCodec
import com.osma.app.domain.model.SearchFilter
import com.osma.app.domain.model.SpeedDialItemType
import com.osma.app.domain.model.ThemeSurfaceMode
import com.osma.app.domain.model.Track
import com.osma.app.domain.model.YoutubeVideo
import com.osma.app.ui.auth.WebViewLoginActivity
import com.osma.app.ui.components.DownloadProgressBar
import com.osma.app.ui.components.MiniPlayerBar
import com.osma.app.ui.components.OfflineStatusBanner
import com.osma.app.ui.components.OsmaFloatingBottomBar
import com.osma.app.ui.components.YtmaMigrationDialog
import com.osma.app.ui.state.ArtistViewModel
import com.osma.app.ui.state.CollectionViewModel
import com.osma.app.ui.state.HomeViewModel
import com.osma.app.ui.state.LibraryViewModel
import com.osma.app.ui.state.PlayerViewModel
import com.osma.app.ui.state.SearchViewModel
import com.osma.app.ui.state.YoutubeViewModel
import com.osma.app.ui.theme.ArtworkThemePalette
import com.osma.app.ui.theme.DisplayRefreshRateController
import com.osma.app.ui.theme.LocalLiquidGlassBackdrop
import com.osma.app.ui.theme.OsmaTheme
import com.osma.app.ui.theme.rememberArtworkPalette
import com.osma.app.ui.theme.rememberOsmaWindowMetrics
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val ROUTE_HOME = "home"
private const val ROUTE_SEARCH = "search"
private const val ROUTE_LIBRARY = "library"
private const val ROUTE_SETTINGS = "settings"
private const val ROUTE_COLLECTION = "collection/{browseId}"
private const val ROUTE_ARTIST = "artist/{browseId}"

private data class QueuedDownloadForFolder(
    val pending: PendingDownload,
    val format: DownloadFormat,
    val quality: AudioQuality
)

@Composable
fun OsmaRootScreen(container: AppContainer) {
    val context = LocalContext.current
    val uiScope = rememberCoroutineScope()
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val metrics = rememberOsmaWindowMetrics()

    val homeViewModel: HomeViewModel = viewModel(
        factory = HomeViewModel.Factory(container.musicRepository, container.sessionStore)
    )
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
    val youtubeViewModel: YoutubeViewModel = viewModel(
        factory = YoutubeViewModel.Factory(container.musicRepository, container.sessionStore)
    )

    val homeState by homeViewModel.uiState.collectAsState()
    val searchState by searchViewModel.uiState.collectAsState()
    val libraryState by libraryViewModel.uiState.collectAsState()
    val youtubeHomeState by youtubeViewModel.homeState.collectAsState()
    val youtubeSearchState by youtubeViewModel.searchState.collectAsState()
    val youtubeRelated by youtubeViewModel.relatedVideos.collectAsState()
    val videoDownloadProgress by container.videoMp4Downloader.activeProgress.collectAsState()
    val videoDownloadNotice by container.videoMp4Downloader.completionNotice.collectAsState()
    val downloadedTracks by libraryViewModel.downloadedTracks.collectAsState()
    val activeDownloadProgress by libraryViewModel.activeDownloadProgress.collectAsState()
    val playbackState by playerViewModel.state.collectAsState()
    val extrasState by container.playbackExtrasCoordinator.extrasState.collectAsState()
    val downloadNotice by container.audioOfflineStore.completionNotice.collectAsState()
    val equalizerState by container.audioEqualizerController.state.collectAsState()
    val castState by container.dlnaCastController.state.collectAsState()
    val availableUpdate by container.appUpdateManager.availableUpdate.collectAsState()
    val updateDownloadState by container.appUpdateManager.downloadState.collectAsState()
    val updateStatusMessage by container.appUpdateManager.checkStatusMessage.collectAsState()
    val openNowPlayingEvent by container.queuePlaybackManager.openNowPlayingEvent.collectAsState()
    val incomingAction by container.incomingAction.collectAsState()
    val palette = rememberArtworkPalette(playbackState.currentTrack?.highResArtworkUrl)

    var showNowPlaying by remember { mutableStateOf(false) }
    var videoForDownload by remember { mutableStateOf<YoutubeVideo?>(null) }
    var legacyYtmaStatus by remember { mutableStateOf<LegacyYtmaStatus?>(null) }
    var showYtmaMigrationDialog by remember { mutableStateOf(false) }
    var checkedLegacyYtmaOnStart by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> playerViewModel.setAppInForeground(true)
                Lifecycle.Event.ON_STOP -> playerViewModel.setAppInForeground(false)
                Lifecycle.Event.ON_RESUME -> {
                    container.appUpdateManager.resumePendingInstallIfPermitted()
                    uiScope.launch {
                        val wasShowing = showYtmaMigrationDialog
                        val status = withContext(Dispatchers.IO) { LegacyYtmaMigrationHelper.inspectStatus(context) }
                        legacyYtmaStatus = status
                        if (wasShowing && !status.isInstalled) {
                            showYtmaMigrationDialog = false
                            container.audioOfflineStore.rescanRecoveredDownloads()
                            snackbarHostState.showSnackbar("YTMA desinstalada. Tus descargas siguen disponibles en OSMA")
                        }
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(Unit) {
        if (checkedLegacyYtmaOnStart) return@LaunchedEffect
        checkedLegacyYtmaOnStart = true
        val status = withContext(Dispatchers.IO) { LegacyYtmaMigrationHelper.inspectStatus(context) }
        legacyYtmaStatus = status
        if (status.isInstalled) {
            container.audioOfflineStore.rescanRecoveredDownloads()
            if (!container.sessionStore.isYtmaMigrationDismissed()) {
                showYtmaMigrationDialog = true
            }
        }
    }
    LaunchedEffect(openNowPlayingEvent) {
        if (openNowPlayingEvent > 0L) showNowPlaying = true
    }
    var showQueueSheet by remember { mutableStateOf(false) }
    var showEqualizerSheet by remember { mutableStateOf(false) }
    var showAudioTuningSheet by remember { mutableStateOf(false) }
    var showRecapSheet by remember { mutableStateOf(false) }
    var showCreatePlaylistDialog by remember { mutableStateOf(false) }
    var showQualityOnlyDialog by remember { mutableStateOf(false) }
    var showHomeCustomizeSheet by remember { mutableStateOf(false) }
    var showLocalFoldersSheet by remember { mutableStateOf(false) }
    var showCastSheet by remember { mutableStateOf(false) }
    var trackForDetails by remember { mutableStateOf<Track?>(null) }
    var showPlaylistImportDialog by remember { mutableStateOf(false) }
    var importPlaylistTitle by remember { mutableStateOf("Playlist importada") }
    var importSpotifyUrl by remember { mutableStateOf("") }
    var isImportingPlaylist by remember { mutableStateOf(false) }
    var importMatchProgress by remember { mutableStateOf(0 to 0) }
    var importMatchedItems by remember { mutableStateOf<List<PlaylistMatchItem>>(emptyList()) }
    var importErrorMessage by remember { mutableStateOf<String?>(null) }
    var pendingExportText by remember { mutableStateOf<String?>(null) }
    var oledSaverActive by remember { mutableStateOf(false) }
    var lastInteractionMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var trackForPlaylist by remember { mutableStateOf<Track?>(null) }
    var batchTracksForPlaylist by remember { mutableStateOf<List<Track>>(emptyList()) }
    var pendingDownload by remember { mutableStateOf<PendingDownload?>(null) }
    var queuedDownloadForFolder by remember { mutableStateOf<QueuedDownloadForFolder?>(null) }

    LaunchedEffect(videoDownloadNotice) {
        val notice = videoDownloadNotice ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(notice)
        container.videoMp4Downloader.consumeCompletionNotice()
    }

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
            startDownloadFlow(request, libraryState.preferredFormat, libraryState.downloadQuality)
        } else {
            pendingDownload = request
        }
    }

    val loginLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val cookie = result.data?.getStringExtra(WebViewLoginActivity.EXTRA_COOKIE)
            if (!cookie.isNullOrBlank()) {
                libraryViewModel.onCookieCaptured(cookie) {
                    homeViewModel.retry()
                    if (libraryState.secretYoutubeUnlocked) youtubeViewModel.loadHome(null)
                }
            }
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

    BackHandler(enabled = !oledSaverActive && (showCastSheet || trackForDetails != null || showQueueSheet || showEqualizerSheet || showAudioTuningSheet || showRecapSheet || showNowPlaying)) {
        when {
            showCastSheet -> showCastSheet = false
            trackForDetails != null -> trackForDetails = null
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
    val weeklyBackupFolderLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { treeUri ->
        if (treeUri == null) return@rememberLauncherForActivityResult
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                treeUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
        }
        libraryViewModel.setWeeklyBackupTreeUri(treeUri.toString())
        libraryViewModel.setWeeklyBackupEnabled(true)
        uiScope.launch { snackbarHostState.showSnackbar("Carpeta de respaldo semanal guardada") }
    }
    val exportPlaylistLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("*/*")
    ) { uri ->
        val content = pendingExportText
        pendingExportText = null
        if (uri == null || content == null) return@rememberLauncherForActivityResult
        uiScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { it.write(content.toByteArray(Charsets.UTF_8)) }
                }
            }.onSuccess {
                snackbarHostState.showSnackbar("Playlist exportada correctamente")
            }.onFailure { error ->
                snackbarHostState.showSnackbar(error.message ?: "No se pudo exportar la playlist")
            }
        }
    }
    val startSpotifyPlaylistImport: (String) -> Unit = { url ->
        uiScope.launch {
            isImportingPlaylist = true
            importErrorMessage = null
            importMatchedItems = emptyList()
            importMatchProgress = 0 to 0
            val (name, entries) = UniversalLinkResolver.fetchPublicSpotifyPlaylist(url)
            if (entries.isEmpty()) {
                isImportingPlaylist = false
                importErrorMessage = "No se encontraron canciones públicas en ese enlace de Spotify."
                return@launch
            }
            importPlaylistTitle = name ?: "Playlist de Spotify"
            importMatchedItems = libraryViewModel.matchImportedEntries(entries) { done, total ->
                importMatchProgress = done to total
            }
            isImportingPlaylist = false
        }
    }
    val importPlaylistFileLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        uiScope.launch {
            isImportingPlaylist = true
            importErrorMessage = null
            importMatchedItems = emptyList()
            importMatchProgress = 0 to 0
            val raw = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                }.getOrNull()
            }.orEmpty()
            val isM3u = raw.trimStart().startsWith("#EXTM3U", ignoreCase = true) || uri.toString().endsWith(".m3u", ignoreCase = true)
            val (name, entries) = if (isM3u) {
                PlaylistTransferCodec.parseM3u(raw)
            } else {
                null to PlaylistTransferCodec.parseCsv(raw)
            }
            if (entries.isEmpty()) {
                isImportingPlaylist = false
                importErrorMessage = "No se encontraron pistas válidas en el archivo."
                return@launch
            }
            importPlaylistTitle = name ?: "Playlist importada"
            importMatchedItems = libraryViewModel.matchImportedEntries(entries) { done, total ->
                importMatchProgress = done to total
            }
            isImportingPlaylist = false
        }
    }

    LaunchedEffect(Unit) {
        libraryViewModel.runWeeklyBackupIfDue(context)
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
    val playNextWithFeedback: (Track) -> Unit = { track ->
        playerViewModel.playNext(track)
        uiScope.launch { snackbarHostState.showSnackbar("Siguiente: ${track.title}") }
    }
    OsmaTheme(
        visualStyle = libraryState.visualStyle,
        surfaceMode = libraryState.surfaceMode,
        accentPreset = libraryState.accentPreset,
        cornerStyle = libraryState.cornerStyle,
        textScale = libraryState.textScale
    ) {
    val isMaterialYou = libraryState.visualStyle == AppVisualStyle.MATERIAL_YOU
    val isLightMode = libraryState.surfaceMode == ThemeSurfaceMode.LIGHT
    val isAmoledMode = libraryState.surfaceMode == ThemeSurfaceMode.AMOLED
    val isLiquidGlass = libraryState.visualStyle == AppVisualStyle.LIQUID_GLASS
    val useAlbumColors = libraryState.playerColorSource == PlayerColorSource.ALBUM_ART
    val staticPalette = if (isMaterialYou) {
        ArtworkThemePalette.fromColorScheme(MaterialTheme.colorScheme, isLightMode)
    } else {
        ArtworkThemePalette.fromPreset(libraryState.accentPreset, isLightMode)
    }
    val effectivePlayerPalette = (if (useAlbumColors) palette else staticPalette).adaptedForSurface(isLightMode)
    val resolvedAccent = if (isLiquidGlass && useAlbumColors) {
        effectivePlayerPalette.accent
    } else {
        MaterialTheme.colorScheme.primary
    }
    val baseBg = MaterialTheme.colorScheme.background
    val intensity = libraryState.ambientIntensity.factor
    val washAlpha = (if (isLightMode) 0.14f else 0.72f) * intensity
    val ambientWash = when {
        isAmoledMode && !isLiquidGlass -> Brush.verticalGradient(listOf(Color.Black, Color.Black))
        isAmoledMode && isLiquidGlass && intensity > 0f -> Brush.verticalGradient(
            0f to effectivePlayerPalette.accent.copy(alpha = 0.16f * intensity),
            0.35f to Color.Black,
            1f to Color.Black
        )
        isAmoledMode -> Brush.verticalGradient(listOf(Color.Black, Color.Black))
        isMaterialYou -> Brush.verticalGradient(listOf(baseBg, baseBg))
        isLiquidGlass && isLightMode -> Brush.linearGradient(
            listOf(
                effectivePlayerPalette.accent.copy(alpha = (0.20f * intensity).coerceAtLeast(0.06f)),
                effectivePlayerPalette.secondaryAccent.copy(alpha = (0.12f * intensity).coerceAtLeast(0.04f)),
                baseBg
            )
        )
        isLiquidGlass -> Brush.linearGradient(
            listOf(
                effectivePlayerPalette.accent.copy(alpha = (0.34f * intensity).coerceAtLeast(0.12f)),
                effectivePlayerPalette.secondaryAccent.copy(alpha = (0.22f * intensity).coerceAtLeast(0.08f)),
                effectivePlayerPalette.deepAmbient.copy(alpha = 0.88f),
                baseBg
            )
        )
        isLightMode -> Brush.verticalGradient(listOf(resolvedAccent.copy(alpha = washAlpha), baseBg, baseBg))
        intensity == 0f -> Brush.verticalGradient(listOf(baseBg, baseBg))
        else -> Brush.verticalGradient(listOf(effectivePlayerPalette.deepAmbient.copy(alpha = washAlpha), baseBg, baseBg))
    }
    val navBg = when {
        isLiquidGlass && isLightMode -> Color.White.copy(alpha = 0.72f)
        isLiquidGlass -> Color(0xFF10121A).copy(alpha = 0.64f)
        isLightMode -> MaterialTheme.colorScheme.surface.copy(alpha = 0.96f)
        isAmoledMode -> Color(0xF5050508)
        else -> MaterialTheme.colorScheme.surface.copy(alpha = 0.96f)
    }
    val railItemColors = NavigationRailItemDefaults.colors(
        selectedIconColor = resolvedAccent, selectedTextColor = resolvedAccent,
        indicatorColor = resolvedAccent.copy(alpha = 0.16f)
    )
    val activityView = (context as? Activity)?.window?.decorView
    SideEffect {
        val window = (context as? Activity)?.window ?: return@SideEffect
        val controller = WindowCompat.getInsetsController(window, activityView ?: return@SideEffect)
        controller.isAppearanceLightStatusBars = isLightMode
        controller.isAppearanceLightNavigationBars = isLightMode
    }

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
    val navigateSettings: () -> Unit = {
        navController.navigate(ROUTE_SETTINGS) { launchSingleTop = true }
    }

    LaunchedEffect(incomingAction) {
        val action = incomingAction ?: return@LaunchedEffect
        container.clearIncomingAction()
        when (action) {
            is AppIncomingAction.PlayDeepLink -> {
                container.queuePlaybackManager.playDeepLinkTrack(
                    videoId = action.link.videoId,
                    titleHint = action.link.titleHint,
                    artistHint = action.link.artistHint
                )
            }
            is AppIncomingAction.OpenShortcut -> {
                showNowPlaying = false
                when (action.target) {
                    "search" -> navigateSearch()
                    "liked" -> { libraryViewModel.selectTab(LibraryTab.LIKED); navigateLibrary() }
                    "local" -> { libraryViewModel.selectTab(LibraryTab.DEVICE); requestDeviceAudioScan(); navigateLibrary() }
                    "downloads" -> { libraryViewModel.selectTab(LibraryTab.DOWNLOADS); navigateLibrary() }
                }
            }
            is AppIncomingAction.ResolveExternalLink -> {
                val link = action.link
                if (link.platform == ExternalMusicPlatform.SPOTIFY_PLAYLIST) {
                    importSpotifyUrl = link.url
                    importMatchedItems = emptyList()
                    importErrorMessage = null
                    showPlaylistImportDialog = true
                    startSpotifyPlaylistImport(link.url)
                } else {
                    snackbarHostState.showSnackbar("Buscando enlace musical…")
                    val query = UniversalLinkResolver.resolveTrackQuery(link)
                    if (!query.isNullOrBlank()) {
                        searchViewModel.searchExternalQuery(query)
                        navigateSearch()
                    } else {
                        snackbarHostState.showSnackbar("No se pudo resolver el enlace externo")
                    }
                }
            }
        }
    }

    val mainContent: @Composable (Modifier) -> Unit = { hostModifier ->
        Column(modifier = hostModifier) {
            OfflineStatusBanner(banner = playbackState.connectivityBanner)
            DownloadProgressBar(progress = activeDownloadProgress, accentColor = resolvedAccent)
            NavHost(navController = navController, startDestination = ROUTE_HOME, modifier = Modifier.weight(1f)) {
                composable(ROUTE_HOME) {
                    if (libraryState.youtubeModeEnabled) {
                        YoutubeHomeScreen(
                            uiState = youtubeHomeState,
                            accentColor = resolvedAccent,
                            isSignedIn = libraryState.isSignedIn,
                            profileAvatarUrl = libraryState.profile?.avatarUrl,
                            onSignInClick = { loginLauncher.launch(Intent(context, WebViewLoginActivity::class.java)) },
                            onEnsureLoaded = youtubeViewModel::ensureHomeLoaded,
                            onSelectChip = youtubeViewModel::loadHome,
                            onToggleFollowingOnly = youtubeViewModel::toggleFollowingFilter,
                            onRefresh = { youtubeViewModel.loadHome(null) },
                            onExitYoutubeMode = { libraryViewModel.setYoutubeModeEnabled(false) },
                            onOpenSettings = navigateSettings,
                            onPlayVideo = { video, queue, resumeMs ->
                                val targetResume = if (resumeMs > 0L) resumeMs else youtubeViewModel.getResumePositionMs(video.id)
                                playerViewModel.playYoutubeVideo(video, queue, targetResume)
                                youtubeViewModel.loadRelated(video.id)
                                showNowPlaying = true
                            },
                            onDownloadVideo = { videoForDownload = it }
                        )
                    } else {
                        HomeScreen(
                            uiState = homeState, activeTrackId = playbackState.currentTrack?.id, accentColor = resolvedAccent,
                            downloadedTrackIds = playbackState.downloadedTrackIds, preloadedTrackIds = playbackState.preloadedTrackIds,
                            activeDownloadProgress = activeDownloadProgress,
                            isSignedIn = libraryState.isSignedIn,
                            profileAvatarUrl = libraryState.profile?.avatarUrl,
                            onSelectChip = homeViewModel::loadHome, onRefresh = homeViewModel::retry,
                            onOpenCustomizeHome = { showHomeCustomizeSheet = true },
                            onOpenSettings = navigateSettings,
                            onSpeedDialClick = { item ->
                                when (item.type) {
                                    SpeedDialItemType.TRACK -> item.track?.let(playerViewModel::playTrackWithRadio)
                                    SpeedDialItemType.COLLECTION -> item.collection?.let(openCollectionSummary)
                                    SpeedDialItemType.ARTIST -> item.artistBrowseId?.let(openArtist)
                                }
                            },
                            onUnpinSpeedDial = homeViewModel::unpinSpeedDialItem,
                            onTogglePinTrack = homeViewModel::togglePinTrack,
                            onPlayTrack = playerViewModel::playTrackWithRadio, onPlayNext = playNextWithFeedback,
                            onAddToQueue = playerViewModel::addToQueue, onAddToPlaylist = { batchTracksForPlaylist = emptyList(); trackForPlaylist = it },
                            onDownloadTrack = openDownloadTrack, onRemoveDownload = libraryViewModel::removeDownload,
                            onOpenCollection = openCollectionSummary,
                            onOpenArtist = openArtist,
                            onStartMoodRadio = { moodTitle, tracks ->
                                if (tracks.size >= 4) {
                                    playerViewModel.playCollection(tracks, 0, shuffle = true)
                                } else {
                                    tracks.firstOrNull()?.let(playerViewModel::startRadio)
                                }
                                uiScope.launch { snackbarHostState.showSnackbar("Radio de $moodTitle iniciada") }
                            }
                        )
                    }
                }
                composable(ROUTE_SEARCH) {
                    if (libraryState.youtubeModeEnabled) {
                        YoutubeSearchScreen(
                            uiState = youtubeSearchState,
                            accentColor = resolvedAccent,
                            onQueryChange = youtubeViewModel::onSearchQueryChange,
                            onSubmitSearch = { youtubeViewModel.submitSearch() },
                            onSearchRecent = { youtubeViewModel.submitSearch(it) },
                            onClearQuery = youtubeViewModel::clearSearch,
                            onPlayVideo = { video, queue ->
                                val resumeMs = youtubeViewModel.getResumePositionMs(video.id)
                                playerViewModel.playYoutubeVideo(video, queue, resumeMs)
                                youtubeViewModel.loadRelated(video.id)
                                showNowPlaying = true
                            },
                            onDownloadVideo = { videoForDownload = it }
                        )
                    } else {
                        SearchScreen(
                            uiState = searchState, activeTrackId = playbackState.currentTrack?.id, accentColor = resolvedAccent,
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
                            onPlayNext = playNextWithFeedback,
                            onAddToQueue = playerViewModel::addToQueue,
                            onAddToPlaylist = { batchTracksForPlaylist = emptyList(); trackForPlaylist = it },
                            onDownloadTrack = openDownloadTrack,
                            onRemoveDownload = libraryViewModel::removeDownload,
                            onOpenCollection = openCollectionSummary,
                            onOpenArtist = openArtist
                        )
                    }
                }
                composable(ROUTE_LIBRARY) {
                    LibraryScreen(
                        uiState = libraryState, downloadedTracks = downloadedTracks,
                        activeDownloadProgress = activeDownloadProgress, preloadedTrackIds = playbackState.preloadedTrackIds,
                        activeTrackId = playbackState.currentTrack?.id, accentColor = resolvedAccent,
                        onOpenAccountSheet = navigateSettings,
                        onOpenRecapClick = { libraryViewModel.loadRecap(); showRecapSheet = true },
                        onRequestDeviceAudioScan = requestDeviceAudioScan,
                        onOpenLocalFoldersFilter = { showLocalFoldersSheet = true },
                        onCreatePlaylistClick = { showCreatePlaylistDialog = true },
                        onImportPlaylistClick = {
                            importSpotifyUrl = ""
                            importMatchedItems = emptyList()
                            importErrorMessage = null
                            showPlaylistImportDialog = true
                        },
                        onSelectTab = libraryViewModel::selectTab, onClearHistory = libraryViewModel::clearHistory,
                        onRetry = libraryViewModel::refreshAll, onPlayTrack = playerViewModel::playTrackWithRadio,
                        onPlayCollection = { tracks, index -> playerViewModel.playCollection(tracks, index, false) },
                        onPlayCollectionWithShuffle = playerViewModel::playCollection,
                        onPlayNext = playNextWithFeedback, onAddToQueue = playerViewModel::addToQueue,
                        onAddToPlaylist = { trackForPlaylist = it }, onDownloadTrack = openDownloadTrack,
                        onRemoveDownload = libraryViewModel::removeDownload,
                        onOpenCollection = openCollectionSummary,
                        onOpenArtist = openArtist,
                        onShowTrackDetails = { trackForDetails = it }
                    )
                }
                composable(ROUTE_SETTINGS) {
                    SettingsScreen(
                        uiState = libraryState,
                        appVersionName = container.appUpdateManager.currentVersion,
                        sponsorBlockEnabled = extrasState.sponsorBlockEnabled,
                        volumeNormEnabled = equalizerState.volumeNormalizationEnabled,
                        lyricsAppearance = extrasState.lyricsAppearance,
                        accentColor = resolvedAccent,
                        onBack = { navController.popBackStack() },
                        onSignInClick = { loginLauncher.launch(Intent(context, WebViewLoginActivity::class.java)) },
                        onSignOutClick = {
                            libraryViewModel.signOut {
                                homeViewModel.retry()
                                if (libraryState.secretYoutubeUnlocked) youtubeViewModel.loadHome(null)
                            }
                        },
                        onSelectStreamingQuality = { quality ->
                            libraryViewModel.setStreamingQuality(quality)
                            container.queuePreloader.triggerRefresh()
                        },
                        onSelectDownloadQuality = libraryViewModel::setDownloadQuality,
                        onSelectDownloadFormat = libraryViewModel::setPreferredDownloadFormat,
                        onOpenEqualizerClick = { showEqualizerSheet = true },
                        onOpenAudioTuningClick = { showAudioTuningSheet = true },
                        onToggleSponsorBlock = container.playbackExtrasCoordinator::setSponsorBlockEnabled,
                        onToggleVolumeNorm = playerViewModel::setVolumeNormalization,
                        onToggleAutoplay = { enabled ->
                            libraryViewModel.setAutoplayEnabled(enabled)
                            playerViewModel.setAutoplayEnabled(enabled)
                        },
                        onTogglePreferTopicAudio = libraryViewModel::setPreferTopicAudio,
                        onToggleBluetoothAutoResume = libraryViewModel::setBluetoothAutoResume,
                        onToggleLyricsRomanization = container.playbackExtrasCoordinator::setLyricsRomanizationEnabled,
                        onToggleLyricsTranslation = container.playbackExtrasCoordinator::setLyricsTranslationEnabled,
                        onSelectLyricsTranslationLang = container.playbackExtrasCoordinator::setLyricsTranslationLang,
                        onSelectLyricsFontSize = container.playbackExtrasCoordinator::setLyricsFontSize,
                        onSelectLyricsFontWeight = container.playbackExtrasCoordinator::setLyricsFontWeight,
                        onSelectLyricsAlignment = container.playbackExtrasCoordinator::setLyricsAlignment,
                        onSelectVisualStyle = libraryViewModel::setVisualStyle,
                        onSelectSurfaceMode = libraryViewModel::setSurfaceMode,
                        onSelectAccentPreset = libraryViewModel::setAccentPreset,
                        onSelectPlayerColorSource = libraryViewModel::setPlayerColorSource,
                        onSelectCornerStyle = libraryViewModel::setCornerStyle,
                        onSelectTextScale = libraryViewModel::setTextScale,
                        onSelectAmbientIntensity = libraryViewModel::setAmbientIntensity,
                        onSelectRefreshRate = libraryViewModel::setRefreshRatePreference,
                        onSelectBackdropStyle = libraryViewModel::setBackdropStyle,
                        onToggleBeatPulse = libraryViewModel::setBeatPulseEnabled,
                        onToggleVisualizer = libraryViewModel::setVisualizerEnabled,
                        onToggleOledMode = libraryViewModel::setOledModeEnabled,
                        onSelectOledTimeout = libraryViewModel::setOledTimeoutSeconds,
                        onImportPlaylistClick = {
                            importSpotifyUrl = ""
                            importMatchedItems = emptyList()
                            importErrorMessage = null
                            showPlaylistImportDialog = true
                        },
                        onOpenLocalFoldersClick = { showLocalFoldersSheet = true },
                        onChooseDownloadFolder = { queuedDownloadForFolder = null; folderPickerLauncher.launch(null) },
                        onResetDownloadFolder = { libraryViewModel.setDownloadTreeUri(null) },
                        onToggleAskFolder = libraryViewModel::setAskDownloadFolder,
                        onToggleAskFormat = libraryViewModel::setAskFormatBeforeDownload,
                        onToggleWifiOnly = libraryViewModel::setWifiOnlyDownloads,
                        onExportBackupClick = { exportBackupLauncher.launch("osma_respaldo.json") },
                        onImportBackupClick = { importBackupLauncher.launch(arrayOf("application/json", "*/*")) },
                        onToggleWeeklyBackup = libraryViewModel::setWeeklyBackupEnabled,
                        onChooseWeeklyBackupFolder = { weeklyBackupFolderLauncher.launch(null) },
                        onRunWeeklyBackupNow = {
                            libraryViewModel.runWeeklyBackupNow(context) { result ->
                                uiScope.launch {
                                    val msg = result.fold(
                                        onSuccess = { name -> "Respaldo guardado: $name" },
                                        onFailure = { error -> error.message ?: "No se pudo respaldar" }
                                    )
                                    snackbarHostState.showSnackbar(msg)
                                }
                            }
                        },
                        onToggleListenBrainz = libraryViewModel::setListenBrainzEnabled,
                        onSaveListenBrainzToken = libraryViewModel::saveAndValidateListenBrainzToken,
                        onClearListenBrainzToken = libraryViewModel::clearListenBrainzToken,
                        onUnlockSecretYoutube = libraryViewModel::unlockSecretYoutube,
                        onHideSecretYoutube = libraryViewModel::hideSecretYoutube,
                        onToggleYoutubeMode = libraryViewModel::setYoutubeModeEnabled,
                        onSelectVideoQuality = { quality ->
                            libraryViewModel.setVideoQuality(quality)
                            playerViewModel.setVideoMaxHeight(quality.maxHeight)
                        },
                        onGoToOsmaVideo = {
                            libraryViewModel.setYoutubeModeEnabled(true)
                            youtubeViewModel.ensureHomeLoaded()
                            navigateHome()
                        },
                        onExitOsmaVideo = {
                            libraryViewModel.setYoutubeModeEnabled(false)
                            navigateHome()
                        },
                        onClearYoutubeLocalData = {
                            youtubeViewModel.clearLocalVideoData()
                            uiScope.launch { snackbarHostState.showSnackbar("Datos locales de OSMA Video eliminados") }
                        },
                        onCheckUpdatesClick = container.appUpdateManager::checkNowManual,
                        showLegacyYtmaMigrationAction = legacyYtmaStatus?.isInstalled == true,
                        onOpenYtmaMigration = {
                            uiScope.launch {
                                legacyYtmaStatus = withContext(Dispatchers.IO) { LegacyYtmaMigrationHelper.inspectStatus(context) }
                                showYtmaMigrationDialog = true
                            }
                        }
                    )
                }
                composable(ROUTE_COLLECTION, arguments = listOf(navArgument("browseId") { type = NavType.StringType })) { entry ->
                    val browseId = Uri.decode(entry.arguments?.getString("browseId").orEmpty())
                    val collectionViewModel: CollectionViewModel = viewModel(
                        factory = CollectionViewModel.Factory(container.musicRepository, container.audioOfflineStore)
                    )
                    val collectionState by collectionViewModel.uiState.collectAsState()
                    LaunchedEffect(browseId) { collectionViewModel.loadCollection(browseId) }
                    CollectionScreen(
                        uiState = collectionState, activeTrackId = playbackState.currentTrack?.id,
                        downloadedTrackIds = playbackState.downloadedTrackIds, preloadedTrackIds = playbackState.preloadedTrackIds,
                        activeDownloadProgress = activeDownloadProgress,
                        isPinnedToSpeedDial = collectionState.detail?.summary?.let { homeState.speedDialItems.any { item -> item.id == "col_${it.browseId}" } } ?: false,
                        onTogglePinCollection = homeViewModel::togglePinCollection,
                        onBack = { navController.popBackStack() }, onRetry = { collectionViewModel.loadCollection(browseId, force = true) },
                        onPlayCollection = playerViewModel::playCollection,
                        onDownloadCollection = { title, tracks -> requestDownload(PendingDownload(title, tracks)) },
                        onAddTracksToQueue = { tracks ->
                            playerViewModel.addTracksToQueue(tracks)
                            uiScope.launch { snackbarHostState.showSnackbar("${tracks.size} canciones añadidas a la cola") }
                        },
                        onAddTracksToPlaylist = { tracks ->
                            if (tracks.isNotEmpty()) {
                                batchTracksForPlaylist = tracks
                                trackForPlaylist = tracks.first()
                            }
                        },
                        onExportM3u = { title, tracks ->
                            pendingExportText = PlaylistTransferCodec.exportM3u(title, tracks)
                            val safeName = title.replace(Regex("[^A-Za-z0-9_-]+"), "_").ifBlank { "playlist" }
                            exportPlaylistLauncher.launch("$safeName.m3u")
                        },
                        onExportCsv = { title, tracks ->
                            pendingExportText = PlaylistTransferCodec.exportCsv(tracks)
                            val safeName = title.replace(Regex("[^A-Za-z0-9_-]+"), "_").ifBlank { "playlist" }
                            exportPlaylistLauncher.launch("$safeName.csv")
                        },
                        onDeleteLocalPlaylist = { collectionViewModel.deleteLocalPlaylist { libraryViewModel.refreshAll(); navController.popBackStack() } },
                        onRemoveFromLocalPlaylist = { videoId -> collectionViewModel.removeTrackFromLocalPlaylist(videoId); libraryViewModel.refreshAll() },
                        onPlayNext = playNextWithFeedback, onAddToQueue = playerViewModel::addToQueue,
                        onAddToPlaylist = { batchTracksForPlaylist = emptyList(); trackForPlaylist = it }, onDownloadTrack = openDownloadTrack,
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
                        accentColor = resolvedAccent,
                        onBack = { navController.popBackStack() },
                        onRetry = artistViewModel::retry,
                        onPlayTracks = { tracks, idx -> playerViewModel.playCollection(tracks, idx, false) },
                        onStartRadio = playerViewModel::startRadio,
                        onStartArtistRadio = playerViewModel::startArtistRadio,
                        onPlayNext = playerViewModel::playNext,
                        onAddToQueue = playerViewModel::addToQueue,
                        onAddToPlaylist = { trackForPlaylist = it },
                        onDownloadTrack = openDownloadTrack,
                        onOpenCollection = openCollectionSummary
                    )
                }
            }
            if (metrics.useNavigationRail && playbackState.currentTrack != null && !showNowPlaying) {
                val activeLiked = playbackState.currentTrack?.id in extrasState.likedTrackIds
                MiniPlayerBar(
                    playbackState = playbackState,
                    positionMsFlow = playerViewModel.positionMs,
                    palette = effectivePlayerPalette,
                    isLiked = activeLiked,
                    onToggleLike = { playbackState.currentTrack?.let(container.playbackExtrasCoordinator::toggleLike) },
                    onOpenNowPlaying = { showNowPlaying = true },
                    onTogglePlayPause = playerViewModel::togglePlayPause,
                    onSkipNext = playerViewModel::skipNext,
                    onSkipPrevious = playerViewModel::skipPrevious
                )
            }
        }
    }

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
            val shellBackdrop = rememberLayerBackdrop()
            Box(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(if (isLiquidGlass) Modifier.layerBackdrop(shellBackdrop) else Modifier)
                        .background(ambientWash)
                        .statusBarsPadding()
                ) {
                    mainContent(Modifier.fillMaxSize())
                }
                if (!showNowPlaying) {
                    CompositionLocalProvider(
                        LocalLiquidGlassBackdrop provides if (isLiquidGlass) shellBackdrop else null
                    ) {
                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .navigationBarsPadding()
                                .padding(bottom = 8.dp)
                        ) {
                            if (playbackState.currentTrack != null) {
                                val activeLiked = playbackState.currentTrack?.id in extrasState.likedTrackIds
                                MiniPlayerBar(
                                    playbackState = playbackState,
                                    positionMsFlow = playerViewModel.positionMs,
                                    palette = effectivePlayerPalette,
                                    isLiked = activeLiked,
                                    onToggleLike = { playbackState.currentTrack?.let(container.playbackExtrasCoordinator::toggleLike) },
                                    onOpenNowPlaying = { showNowPlaying = true },
                                    onTogglePlayPause = playerViewModel::togglePlayPause,
                                    onSkipNext = playerViewModel::skipNext,
                                    onSkipPrevious = playerViewModel::skipPrevious
                                )
                            }
                            OsmaFloatingBottomBar(
                                currentRoute = currentRoute,
                                accentColor = resolvedAccent,
                                onSelectHome = navigateHome,
                                onSelectSearch = navigateSearch,
                                onSelectLibrary = navigateLibrary,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                    }
                }
            }
        }

        AnimatedVisibility(visible = showNowPlaying && playbackState.currentTrack != null, enter = slideInVertically { it }, exit = slideOutVertically { it }) {
            if (libraryState.youtubeModeEnabled && playbackState.isVideoPlayback) {
                YoutubeVideoPlayerScreen(
                    playbackState = playbackState,
                    positionMsFlow = playerViewModel.positionMs,
                    bufferedFractionFlow = playerViewModel.bufferedFraction,
                    relatedVideos = youtubeRelated,
                    currentQuality = libraryState.videoQuality,
                    ambientModeEnabled = libraryState.videoAmbientModeEnabled,
                    accentColor = resolvedAccent,
                    activeDownloadProgress = videoDownloadProgress ?: activeDownloadProgress,
                    skipNotice = extrasState.skipNotice,
                    isChannelFollowed = playbackState.currentTrack?.artistDisplay?.let { youtubeViewModel.isChannelFollowed(it) } == true,
                    onToggleFollowChannel = { video ->
                        val followed = youtubeViewModel.toggleFollowChannel(video.channelName, video.channelId, video.bestThumbnailUrl)
                        uiScope.launch {
                            snackbarHostState.showSnackbar(if (followed) "Siguiendo a ${video.channelName}" else "Dejaste de seguir a ${video.channelName}")
                        }
                    },
                    onSaveWatchProgress = youtubeViewModel::recordWatchProgress,
                    onAttachTextureView = playerViewModel::attachVideoTextureView,
                    onSelectQuality = { quality ->
                        libraryViewModel.setVideoQuality(quality)
                        playerViewModel.setVideoMaxHeight(quality.maxHeight)
                    },
                    onSelectCodec = playerViewModel::setVideoCodecPreference,
                    onSelectCaption = playerViewModel::selectVideoCaptionTrack,
                    onSelectAudioTrack = playerViewModel::selectVideoAudioTrack,
                    onToggleAmbientMode = libraryViewModel::setVideoAmbientModeEnabled,
                    onToggleLoop = playerViewModel::setVideoLoopEnabled,
                    onSetPlaybackSpeed = playerViewModel::setPlaybackSpeed,
                    onTogglePlayPause = playerViewModel::togglePlayPause,
                    onSeekTo = playerViewModel::seekTo,
                    onSkipPrevious = playerViewModel::skipPrevious,
                    onSkipNext = playerViewModel::skipNext,
                    onPlayRelated = { video, queue ->
                        val resumeMs = youtubeViewModel.getResumePositionMs(video.id)
                        playerViewModel.playYoutubeVideo(video, queue, resumeMs)
                        youtubeViewModel.loadRelated(video.id)
                    },
                    onDownloadVideo = { videoForDownload = it },
                    onOpenEqualizer = { showEqualizerSheet = true },
                    onOpenAudioTuning = { showAudioTuningSheet = true },
                    onCollapse = { showNowPlaying = false }
                )
            } else {
                NowPlayingScreen(
                playbackState = playbackState,
                positionMsFlow = playerViewModel.positionMs,
                bufferedFractionFlow = playerViewModel.bufferedFraction,
                extrasState = extrasState,
                palette = effectivePlayerPalette,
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
                onOpenTrackDetails = { trackForDetails = playbackState.currentTrack },
                onOpenCastSheet = {
                    showCastSheet = true
                    container.dlnaCastController.scanDevices()
                },
                isCasting = castState.isCasting,
                castDeviceName = castState.connectedDevice?.friendlyName,
                onPlayNext = playNextWithFeedback,
                onAddToQueue = playerViewModel::addToQueue,
                onStartRadio = playerViewModel::startRadio,
                onTogglePinSpeedDial = homeViewModel::togglePinTrack,
                isPinnedToSpeedDial = playbackState.currentTrack?.let { t -> homeState.speedDialItems.any { it.id == "track_${t.id}" } } ?: false,
                onOpenArtist = openArtist,
                onOpenAlbum = openCollectionById,
                onAdjustLyricsOffset = container.playbackExtrasCoordinator::adjustLyricsOffset,
                onResetLyricsOffset = container.playbackExtrasCoordinator::resetLyricsOffset,
                onTogglePerTrackLyricsOffset = container.playbackExtrasCoordinator::setPerTrackLyricsOffsetMode,
                onToggleLyricsRomanization = container.playbackExtrasCoordinator::setLyricsRomanizationEnabled,
                onToggleLyricsTranslation = container.playbackExtrasCoordinator::setLyricsTranslationEnabled,
                onSelectLyricsTranslationLang = container.playbackExtrasCoordinator::setLyricsTranslationLang,
                onSelectLyricsFontSize = container.playbackExtrasCoordinator::setLyricsFontSize,
                onSelectLyricsFontWeight = container.playbackExtrasCoordinator::setLyricsFontWeight,
                onSelectLyricsAlignment = container.playbackExtrasCoordinator::setLyricsAlignment
            )
            }
        }

        val pendingVideoDl = videoForDownload
        if (pendingVideoDl != null) {
            YoutubeDownloadDialog(
                video = pendingVideoDl,
                initialQuality = libraryState.videoQuality,
                onDownloadMp4 = { quality ->
                    videoForDownload = null
                    container.videoMp4Downloader.enqueueMp4Download(
                        video = pendingVideoDl,
                        maxHeight = quality.maxHeight,
                        treeUriString = libraryState.downloadTreeUri
                    )
                },
                onDownloadMp3 = {
                    videoForDownload = null
                    libraryViewModel.enqueueDownload(
                        tracks = listOf(pendingVideoDl.toTrack()),
                        quality = libraryState.downloadQuality,
                        format = DownloadFormat.MP3
                    )
                    uiScope.launch { snackbarHostState.showSnackbar("Descargando MP3 de ${pendingVideoDl.title}…") }
                },
                onDismiss = { videoForDownload = null }
            )
        }

        OsmaRootOverlays(
            playbackState = playbackState, extrasState = extrasState, libraryState = libraryState,
            equalizerState = equalizerState,
            appVersionName = container.appUpdateManager.currentVersion,
            availableUpdate = availableUpdate,
            updateDownloadState = updateDownloadState,
            accentColor = resolvedAccent,
            snackbarHostState = snackbarHostState, uiScope = uiScope, showQueueSheet = showQueueSheet,
            showEqualizerSheet = showEqualizerSheet,
            showAudioTuningSheet = showAudioTuningSheet, showRecapSheet = showRecapSheet,
            showCreatePlaylistDialog = showCreatePlaylistDialog, showQualityOnlyDialog = showQualityOnlyDialog,
            showHomeCustomizeSheet = showHomeCustomizeSheet,
            showLocalFoldersSheet = showLocalFoldersSheet,
            showPlaylistImportDialog = showPlaylistImportDialog,
            importPlaylistTitle = importPlaylistTitle,
            importSpotifyUrl = importSpotifyUrl,
            isImportingPlaylist = isImportingPlaylist,
            importMatchProgress = importMatchProgress,
            importMatchedItems = importMatchedItems,
            importErrorMessage = importErrorMessage,
            orderedHomeShelfTitles = homeViewModel.orderedShelfTitles(),
            hiddenHomeShelfTitles = homeState.layoutPreferences.hiddenShelfTitles,
            oledSaverActive = oledSaverActive, trackForPlaylist = trackForPlaylist,
            trackForDetails = trackForDetails,
            downloadedTracks = downloadedTracks,
            showCastSheet = showCastSheet,
            castState = castState,
            pendingDownload = pendingDownload,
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
            onToggleSmartShuffle = playerViewModel::setSmartShuffleEnabled,
            onToggleShuffle = playerViewModel::toggleShuffle,
            onSetAbLoopStart = playerViewModel::setAbLoopStart,
            onSetAbLoopEnd = playerViewModel::setAbLoopEnd,
            onClearAbLoop = playerViewModel::clearAbLoop,
            onToggleTrackAudioMemory = playerViewModel::setRememberAudioForCurrentTrack,
            onDismissHomeCustomize = { showHomeCustomizeSheet = false },
            onToggleHomeShelfVisibility = homeViewModel::toggleShelfVisibility,
            onMoveHomeShelf = homeViewModel::moveShelf,
            onResetHomeLayout = homeViewModel::resetHomeLayout,
            onDismissLocalFolders = { showLocalFoldersSheet = false },
            onSelectLocalFolderMode = libraryViewModel::setLocalFolderFilterMode,
            onToggleLocalFolder = libraryViewModel::toggleLocalFolderInActiveList,
            onAddCustomLocalFolder = libraryViewModel::addCustomLocalFolderRule,
            onToggleLocalHideShortClips = libraryViewModel::setLocalHideShortClips,
            onApplyVoiceNotesPreset = libraryViewModel::applyExcludeVoiceNotesPreset,
            onResetLocalFolderFilter = libraryViewModel::resetLocalFolderFilter,
            onDismissAccount = { },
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
            onSelectVisualStyle = libraryViewModel::setVisualStyle,
            onSelectSurfaceMode = libraryViewModel::setSurfaceMode,
            onSelectAccentPreset = libraryViewModel::setAccentPreset,
            onSelectCornerStyle = libraryViewModel::setCornerStyle,
            onSelectTextScale = libraryViewModel::setTextScale,
            onExportBackupClick = { exportBackupLauncher.launch("osma_respaldo.json") },
            onImportBackupClick = { importBackupLauncher.launch(arrayOf("application/json", "*/*")) },
            onImportPlaylistClick = {
                importSpotifyUrl = ""
                importMatchedItems = emptyList()
                importErrorMessage = null
                showPlaylistImportDialog = true
            },
            onPickImportPlaylistFile = { importPlaylistFileLauncher.launch(arrayOf("audio/x-mpegurl", "text/csv", "text/plain", "*/*")) },
            onImportSpotifyPlaylistUrl = startSpotifyPlaylistImport,
            onSelectImportCandidate = { itemIdx, candIdx ->
                importMatchedItems = importMatchedItems.mapIndexed { idx, item ->
                    if (idx == itemIdx) item.copy(selectedCandidateIndex = candIdx) else item
                }
            },
            onConfirmSaveImportedPlaylist = { title, tracks ->
                libraryViewModel.saveTracksAsPlaylist(title, tracks) { count ->
                    uiScope.launch { snackbarHostState.showSnackbar("Playlist \"$title\" importada ($count canciones)") }
                }
                showPlaylistImportDialog = false
                importMatchedItems = emptyList()
            },
            onDismissPlaylistImport = { showPlaylistImportDialog = false; importMatchedItems = emptyList(); importErrorMessage = null },
            onToggleWeeklyBackup = libraryViewModel::setWeeklyBackupEnabled,
            onChooseWeeklyBackupFolder = { weeklyBackupFolderLauncher.launch(null) },
            onRunWeeklyBackupNow = {
                libraryViewModel.runWeeklyBackupNow(context) { result ->
                    uiScope.launch {
                        val msg = result.fold(
                            onSuccess = { name -> "Respaldo guardado: $name" },
                            onFailure = { error -> error.message ?: "No se pudo respaldar" }
                        )
                        snackbarHostState.showSnackbar(msg)
                    }
                }
            },
            onToggleListenBrainz = libraryViewModel::setListenBrainzEnabled,
            onSaveListenBrainzToken = libraryViewModel::saveAndValidateListenBrainzToken,
            onClearListenBrainzToken = libraryViewModel::clearListenBrainzToken,
            onDismissTrackDetails = { trackForDetails = null },
            onManageLocalFoldersFromDetails = { showLocalFoldersSheet = true },
            onDismissCastSheet = { showCastSheet = false },
            onRescanCastDevices = container.dlnaCastController::scanDevices,
            onSelectCastDevice = { device ->
                val track = playbackState.currentTrack
                val stream = playbackState.activeStream
                if (track != null && stream != null) {
                    container.dlnaCastController.castStream(device, track, stream) {
                        uiScope.launch {
                            if (playbackState.isPlaying) {
                                playerViewModel.togglePlayPause()
                            }
                        }
                    }
                }
            },
            onCastPlay = container.dlnaCastController::sendPlay,
            onCastPause = container.dlnaCastController::sendPause,
            onCastStopAndDisconnect = container.dlnaCastController::sendStopAndDisconnect,
            onOpenQualityDialog = { showQualityOnlyDialog = true },
            onOpenEqualizer = { showEqualizerSheet = true },
            onCheckUpdatesClick = container.appUpdateManager::checkNowManual,
            onDownloadUpdateClick = container.appUpdateManager::downloadAndVerifyUpdate,
            onInstallUpdateClick = container.appUpdateManager::installDownloadedUpdate,
            onOpenUpdateBrowserClick = { info ->
                container.appUpdateManager.dismissUpdateDialog()
                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(info.releasePageUrl))) }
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
            onEqBalanceChange = container.audioEqualizerController::setBalance,
            onEqMonoChange = container.audioEqualizerController::setMonoEnabled,
            onEqCrossfeedChange = container.audioEqualizerController::setCrossfeedPercent,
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
                val batch = batchTracksForPlaylist
                if (batch.isNotEmpty()) {
                    var addedCount = 0
                    batch.forEachIndexed { idx, item ->
                        libraryViewModel.addTrackToPlaylist(playlistId, item) { added ->
                            if (added) addedCount += 1
                            if (idx == batch.lastIndex) {
                                uiScope.launch { snackbarHostState.showSnackbar("$addedCount/${batch.size} guardadas en $title") }
                            }
                        }
                    }
                    batchTracksForPlaylist = emptyList()
                    trackForPlaylist = null
                } else {
                    val target = trackForPlaylist ?: return@OsmaRootOverlays
                    libraryViewModel.addTrackToPlaylist(playlistId, target) { added ->
                        uiScope.launch { snackbarHostState.showSnackbar(if (added) "Guardada en $title" else "Ya estaba en $title") }
                    }
                    trackForPlaylist = null
                }
            },
            onOpenCreatePlaylist = { showCreatePlaylistDialog = true },
            onDismissPlaylistSheet = { batchTracksForPlaylist = emptyList(); trackForPlaylist = null },
            onCreatePlaylist = { title ->
                val batch = batchTracksForPlaylist
                if (batch.isNotEmpty()) {
                    libraryViewModel.saveTracksAsPlaylist(title, batch) { count ->
                        uiScope.launch { snackbarHostState.showSnackbar("Playlist \"$title\" creada ($count canciones)") }
                    }
                } else {
                    libraryViewModel.createPlaylist(title, trackForPlaylist)
                }
                showCreatePlaylistDialog = false
                batchTracksForPlaylist = emptyList()
                trackForPlaylist = null
            },
            onDismissCreatePlaylist = { showCreatePlaylistDialog = false },
            onConfirmDownload = { request, format, quality, alwaysUse ->
                libraryViewModel.setDownloadPreferences(format, quality, alwaysUse)
                pendingDownload = null
                startDownloadFlow(request, format, quality)
            },
            onDismissDownload = { pendingDownload = null },
            onConfirmDefaultQuality = { format, quality, alwaysUse ->
                libraryViewModel.setDownloadPreferences(format, quality, alwaysUse)
                showQualityOnlyDialog = false
            },
            onDismissQualityDialog = { showQualityOnlyDialog = false },
            onWakeOled = { oledSaverActive = false; lastInteractionMs = System.currentTimeMillis() }
        )

        val migrationStatus = legacyYtmaStatus
        if (showYtmaMigrationDialog && migrationStatus != null && migrationStatus.isInstalled) {
            YtmaMigrationDialog(
                status = migrationStatus,
                onImportAutoBackup = { backup ->
                    uiScope.launch {
                        runCatching {
                            val raw = withContext(Dispatchers.IO) {
                                context.contentResolver.openInputStream(backup.uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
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
                },
                onPickBackupFile = { importBackupLauncher.launch(arrayOf("application/json", "*/*")) },
                onOpenLegacyYtma = {
                    val opened = LegacyYtmaMigrationHelper.launchLegacyYtmaApp(context)
                    if (!opened) {
                        uiScope.launch { snackbarHostState.showSnackbar("No se pudo abrir YTMA") }
                    }
                },
                onUninstallLegacyYtma = {
                    val started = LegacyYtmaMigrationHelper.launchUninstallLegacyYtma(context)
                    if (!started) {
                        uiScope.launch { snackbarHostState.showSnackbar("No se pudo iniciar la desinstalación de YTMA") }
                    }
                },
                onDismiss = {
                    container.sessionStore.setYtmaMigrationDismissed(true)
                    showYtmaMigrationDialog = false
                }
            )
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = if (showNowPlaying) 24.dp else 148.dp, start = 12.dp, end = 12.dp)
        )
    }
    }
}
