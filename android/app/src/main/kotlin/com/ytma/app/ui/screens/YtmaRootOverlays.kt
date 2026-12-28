package com.ytma.app.ui.screens

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import com.ytma.app.R
import com.ytma.app.data.cast.CastUiState
import com.ytma.app.data.cast.DlnaCastDevice
import com.ytma.app.domain.model.AccentColorPreset
import com.ytma.app.domain.model.AmbientIntensity
import com.ytma.app.domain.model.AppUpdateInfo
import com.ytma.app.domain.model.AppVisualStyle
import com.ytma.app.domain.model.AudioQuality
import com.ytma.app.domain.model.CornerStyle
import com.ytma.app.domain.model.DownloadFormat
import com.ytma.app.domain.model.DownloadedTrack
import com.ytma.app.domain.model.EqualizerPreset
import com.ytma.app.domain.model.EqualizerUiState
import com.ytma.app.domain.model.FolderFilterMode
import com.ytma.app.domain.model.PlaybackExtrasState
import com.ytma.app.domain.model.PlaybackState
import com.ytma.app.domain.model.PlayerBackdropStyle
import com.ytma.app.domain.model.PlaylistMatchItem
import com.ytma.app.domain.model.RefreshRatePreference
import com.ytma.app.domain.model.TextScalePreference
import com.ytma.app.domain.model.ThemeSurfaceMode
import com.ytma.app.domain.model.Track
import com.ytma.app.domain.model.UpdateDownloadState
import com.ytma.app.media.DeviceAudioScanner
import com.ytma.app.ui.components.AudioTuningSheet
import com.ytma.app.ui.components.CastDeviceSheet
import com.ytma.app.ui.components.AddToPlaylistSheet
import com.ytma.app.ui.components.CreatePlaylistDialog
import com.ytma.app.ui.components.DownloadQualityDialog
import com.ytma.app.ui.components.EqualizerBottomSheet
import com.ytma.app.ui.components.HomeCustomizationSheet
import com.ytma.app.ui.components.LocalFoldersFilterSheet
import com.ytma.app.ui.components.OledSaverOverlay
import com.ytma.app.ui.components.PlaylistImportDialog
import com.ytma.app.ui.components.QueueBottomSheet
import com.ytma.app.ui.components.RecapSheet
import com.ytma.app.ui.components.TrackMetadataSheet
import com.ytma.app.ui.components.UpdateAvailableDialog
import com.ytma.app.ui.state.LibraryUiState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

data class PendingDownload(val label: String, val tracks: List<Track>)

@Composable
fun YtmaRootOverlays(
    playbackState: PlaybackState,
    extrasState: PlaybackExtrasState,
    libraryState: LibraryUiState,
    equalizerState: EqualizerUiState,
    appVersionName: String,
    availableUpdate: AppUpdateInfo?,
    updateDownloadState: UpdateDownloadState,
    accentColor: Color,
    snackbarHostState: SnackbarHostState,
    uiScope: CoroutineScope,
    showQueueSheet: Boolean,
    showEqualizerSheet: Boolean,
    showAudioTuningSheet: Boolean,
    showRecapSheet: Boolean,
    showCreatePlaylistDialog: Boolean,
    showQualityOnlyDialog: Boolean,
    showHomeCustomizeSheet: Boolean,
    showLocalFoldersSheet: Boolean,
    showPlaylistImportDialog: Boolean,
    importPlaylistTitle: String,
    importSpotifyUrl: String,
    isImportingPlaylist: Boolean,
    importMatchProgress: Pair<Int, Int>,
    importMatchedItems: List<PlaylistMatchItem>,
    importErrorMessage: String?,
    orderedHomeShelfTitles: List<String>,
    hiddenHomeShelfTitles: Set<String>,
    oledSaverActive: Boolean,
    trackForPlaylist: Track?,
    trackForDetails: Track?,
    downloadedTracks: List<DownloadedTrack>,
    showCastSheet: Boolean,
    castState: CastUiState,
    pendingDownload: PendingDownload?,
    onDismissQueue: () -> Unit,
    onSelectQueueIndex: (Int) -> Unit,
    onRemoveQueueIndex: (Int) -> Unit,
    onMoveQueueItem: (Int, Int) -> Unit,
    onClearUpcomingQueue: () -> Unit,
    onSaveQueueAsPlaylist: () -> Unit,
    onToggleSmartShuffle: (Boolean) -> Unit,
    onToggleShuffle: () -> Unit,
    onSetAbLoopStart: () -> Unit,
    onSetAbLoopEnd: () -> Unit,
    onClearAbLoop: () -> Unit,
    onToggleTrackAudioMemory: (Boolean) -> Unit,
    onDismissHomeCustomize: () -> Unit,
    onToggleHomeShelfVisibility: (String) -> Unit,
    onMoveHomeShelf: (String, Int) -> Unit,
    onResetHomeLayout: () -> Unit,
    onDismissLocalFolders: () -> Unit,
    onSelectLocalFolderMode: (FolderFilterMode) -> Unit,
    onToggleLocalFolder: (String) -> Unit,
    onAddCustomLocalFolder: (String) -> Unit,
    onToggleLocalHideShortClips: (Boolean) -> Unit,
    onApplyVoiceNotesPreset: () -> Unit,
    onResetLocalFolderFilter: () -> Unit,
    onDismissAccount: () -> Unit,
    onToggleSponsorBlock: (Boolean) -> Unit,
    onToggleWifiOnly: (Boolean) -> Unit,
    onToggleBluetoothAutoResume: (Boolean) -> Unit,
    onToggleVolumeNorm: (Boolean) -> Unit,
    onToggleAutoplay: (Boolean) -> Unit,
    onSelectRefreshRate: (RefreshRatePreference) -> Unit,
    onSelectBackdropStyle: (PlayerBackdropStyle) -> Unit,
    onToggleBeatPulse: (Boolean) -> Unit,
    onToggleVisualizer: (Boolean) -> Unit,
    onToggleAmoledTheme: (Boolean) -> Unit,
    onSelectAmbientIntensity: (AmbientIntensity) -> Unit,
    onSelectVisualStyle: (AppVisualStyle) -> Unit,
    onSelectSurfaceMode: (ThemeSurfaceMode) -> Unit,
    onSelectAccentPreset: (AccentColorPreset) -> Unit,
    onSelectCornerStyle: (CornerStyle) -> Unit,
    onSelectTextScale: (TextScalePreference) -> Unit,
    onExportBackupClick: () -> Unit,
    onImportBackupClick: () -> Unit,
    onImportPlaylistClick: () -> Unit,
    onPickImportPlaylistFile: () -> Unit,
    onImportSpotifyPlaylistUrl: (String) -> Unit,
    onSelectImportCandidate: (Int, Int?) -> Unit,
    onConfirmSaveImportedPlaylist: (String, List<Track>) -> Unit,
    onDismissPlaylistImport: () -> Unit,
    onToggleWeeklyBackup: (Boolean) -> Unit,
    onChooseWeeklyBackupFolder: () -> Unit,
    onRunWeeklyBackupNow: () -> Unit,
    onToggleListenBrainz: (Boolean) -> Unit,
    onSaveListenBrainzToken: (String) -> Unit,
    onClearListenBrainzToken: () -> Unit,
    onDismissTrackDetails: () -> Unit,
    onManageLocalFoldersFromDetails: () -> Unit,
    onDismissCastSheet: () -> Unit,
    onRescanCastDevices: () -> Unit,
    onSelectCastDevice: (DlnaCastDevice) -> Unit,
    onCastPlay: () -> Unit,
    onCastPause: () -> Unit,
    onCastStopAndDisconnect: () -> Unit,
    onOpenQualityDialog: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onCheckUpdatesClick: () -> Unit,
    onDownloadUpdateClick: (AppUpdateInfo) -> Unit,
    onInstallUpdateClick: () -> Unit,
    onOpenUpdateBrowserClick: (AppUpdateInfo) -> Unit,
    onDismissUpdateDialog: () -> Unit,
    onDismissEqualizer: () -> Unit,
    onDismissAudioTuning: () -> Unit,
    onSpeedChange: (Float) -> Unit,
    onPitchChange: (Float) -> Unit,
    onSkipSilenceChange: (Boolean) -> Unit,
    onCrossfadeChange: (Int) -> Unit,
    onResetAudioTuning: () -> Unit,
    onDismissRecap: () -> Unit,
    onSelectRecapWindow: (Int?) -> Unit,
    onPlayTrackFromRecap: (Track) -> Unit,
    onOpenArtistFromRecap: (String) -> Unit,
    onToggleEqEnabled: (Boolean) -> Unit,
    onSelectEqPreset: (EqualizerPreset) -> Unit,
    onEqBandChange: (Int, Int) -> Unit,
    onEqBassBoostChange: (Int) -> Unit,
    onEqVirtualizerChange: (Int) -> Unit,
    onEqBalanceChange: (Float) -> Unit,
    onEqMonoChange: (Boolean) -> Unit,
    onEqCrossfeedChange: (Int) -> Unit,
    onEqResetFlat: () -> Unit,
    onChooseDownloadFolder: () -> Unit,
    onResetDownloadFolder: () -> Unit,
    onToggleAskFolder: (Boolean) -> Unit,
    onToggleAskFormat: (Boolean) -> Unit,
    onToggleOledMode: (Boolean) -> Unit,
    onSelectOledTimeout: (Int) -> Unit,
    onSignInClick: () -> Unit,
    onSignOutClick: () -> Unit,
    onAddTrackToExistingPlaylist: (String, String) -> Unit,
    onOpenCreatePlaylist: () -> Unit,
    onDismissPlaylistSheet: () -> Unit,
    onCreatePlaylist: (String) -> Unit,
    onDismissCreatePlaylist: () -> Unit,
    onConfirmDownload: (PendingDownload, DownloadFormat, AudioQuality, Boolean) -> Unit,
    onDismissDownload: () -> Unit,
    onConfirmDefaultQuality: (DownloadFormat, AudioQuality, Boolean) -> Unit,
    onDismissQualityDialog: () -> Unit,
    onWakeOled: () -> Unit
) {
    if (showQueueSheet) {
        QueueBottomSheet(
            playbackState = playbackState,
            onDismiss = onDismissQueue,
            onSelectIndex = { index -> onSelectQueueIndex(index); onDismissQueue() },
            onRemoveIndex = onRemoveQueueIndex,
            onMoveIndex = onMoveQueueItem,
            onClearUpcoming = onClearUpcomingQueue,
            onSaveQueueAsPlaylist = onSaveQueueAsPlaylist,
            onToggleAutoplay = onToggleAutoplay,
            onToggleSmartShuffle = onToggleSmartShuffle,
            onToggleShuffle = onToggleShuffle
        )
    }
    if (showHomeCustomizeSheet) {
        HomeCustomizationSheet(
            orderedShelfTitles = orderedHomeShelfTitles,
            hiddenTitles = hiddenHomeShelfTitles,
            accentColor = accentColor,
            onToggleVisibility = onToggleHomeShelfVisibility,
            onMoveShelf = onMoveHomeShelf,
            onReset = onResetHomeLayout,
            onDismiss = onDismissHomeCustomize
        )
    }
    if (showLocalFoldersSheet) {
        LocalFoldersFilterSheet(
            config = libraryState.localFolderFilter,
            discoveredFolders = libraryState.localFolders,
            accentColor = accentColor,
            onSelectMode = onSelectLocalFolderMode,
            onToggleFolder = onToggleLocalFolder,
            onAddCustomRule = onAddCustomLocalFolder,
            onToggleHideShortClips = onToggleLocalHideShortClips,
            onApplyVoiceNotesPreset = onApplyVoiceNotesPreset,
            onReset = onResetLocalFolderFilter,
            onDismiss = onDismissLocalFolders
        )
    }
    if (showPlaylistImportDialog) {
        PlaylistImportDialog(
            initialTitle = importPlaylistTitle,
            initialSpotifyUrl = importSpotifyUrl,
            isMatching = isImportingPlaylist,
            matchProgress = importMatchProgress,
            matchedItems = importMatchedItems,
            errorMessage = importErrorMessage,
            accentColor = accentColor,
            onPickFileClick = onPickImportPlaylistFile,
            onImportSpotifyUrl = onImportSpotifyPlaylistUrl,
            onSelectCandidate = onSelectImportCandidate,
            onConfirmSave = onConfirmSaveImportedPlaylist,
            onDismiss = onDismissPlaylistImport
        )
    }
    if (showEqualizerSheet) {
        EqualizerBottomSheet(
            state = equalizerState,
            accentColor = accentColor,
            onToggleEnabled = onToggleEqEnabled,
            onSelectPreset = onSelectEqPreset,
            onBandLevelChange = onEqBandChange,
            onBassBoostChange = onEqBassBoostChange,
            onVirtualizerChange = onEqVirtualizerChange,
            onBalanceChange = onEqBalanceChange,
            onMonoChange = onEqMonoChange,
            onCrossfeedChange = onEqCrossfeedChange,
            onVolumeNormChange = onToggleVolumeNorm,
            onResetFlat = onEqResetFlat,
            onDismiss = onDismissEqualizer
        )
    }
    if (showAudioTuningSheet) {
        AudioTuningSheet(
            playbackState = playbackState,
            accentColor = accentColor,
            onDismiss = onDismissAudioTuning,
            onSpeedChange = onSpeedChange,
            onPitchChange = onPitchChange,
            onSkipSilenceChange = onSkipSilenceChange,
            onCrossfadeChange = onCrossfadeChange,
            onVolumeNormChange = onToggleVolumeNorm,
            onSmartShuffleChange = onToggleSmartShuffle,
            onSetAbLoopStart = onSetAbLoopStart,
            onSetAbLoopEnd = onSetAbLoopEnd,
            onClearAbLoop = onClearAbLoop,
            onToggleTrackAudioMemory = onToggleTrackAudioMemory,
            onReset = onResetAudioTuning
        )
    }
    if (showRecapSheet) {
        RecapSheet(
            recap = libraryState.recap,
            selectedWindowDays = libraryState.recapWindowDays,
            accentColor = accentColor,
            onSelectWindow = onSelectRecapWindow,
            onPlayTrack = onPlayTrackFromRecap,
            onOpenArtist = onOpenArtistFromRecap,
            onDismiss = onDismissRecap
        )
    }
    if (trackForPlaylist != null && !showCreatePlaylistDialog) {
        AddToPlaylistSheet(
            track = trackForPlaylist,
            playlists = libraryState.localPlaylists,
            onAddToExisting = { playlist -> onAddTrackToExistingPlaylist(playlist.id, playlist.title) },
            onCreateNew = onOpenCreatePlaylist,
            onDismiss = onDismissPlaylistSheet
        )
    }
    if (showCreatePlaylistDialog) {
        CreatePlaylistDialog(
            onConfirm = { title ->
                onCreatePlaylist(title)
                uiScope.launch { snackbarHostState.showSnackbar("Lista \"$title\" creada") }
            },
            onDismiss = onDismissCreatePlaylist
        )
    }
    if (pendingDownload != null) {
        DownloadQualityDialog(
            targetLabel = if (pendingDownload.tracks.size == 1) pendingDownload.label
            else "${pendingDownload.label} (${pendingDownload.tracks.size} canciones)",
            initialFormat = libraryState.preferredFormat,
            initialQuality = libraryState.downloadQuality,
            initialAlwaysUse = false,
            onConfirm = { format, quality, alwaysUse ->
                onConfirmDownload(pendingDownload, format, quality, alwaysUse)
            },
            onDismiss = onDismissDownload
        )
    }
    if (showQualityOnlyDialog) {
        DownloadQualityDialog(
            targetLabel = stringResource(R.string.default_quality_label),
            initialFormat = libraryState.preferredFormat,
            initialQuality = libraryState.downloadQuality,
            initialAlwaysUse = libraryState.alwaysUseDownloadOptions,
            onConfirm = { format, quality, alwaysUse ->
                onConfirmDefaultQuality(format, quality, alwaysUse)
            },
            onDismiss = onDismissQualityDialog
        )
    }
    if (trackForDetails != null) {
        val localItem = DeviceAudioScanner.findLocalItem(trackForDetails.id)
        val downloadedItem = downloadedTracks.firstOrNull { it.track.id == trackForDetails.id }
        val activeStream = if (playbackState.currentTrack?.id == trackForDetails.id) {
            playbackState.activeStream
        } else {
            null
        }
        TrackMetadataSheet(
            track = trackForDetails,
            activeStream = activeStream,
            localItem = localItem,
            downloadedTrack = downloadedItem,
            accentColor = accentColor,
            onFilterByFolder = if (localItem != null) { _ -> onManageLocalFoldersFromDetails() } else null,
            onDismiss = onDismissTrackDetails
        )
    }
    if (showCastSheet) {
        val canCast = playbackState.currentTrack != null && playbackState.activeStream != null
        CastDeviceSheet(
            castState = castState,
            canCastCurrentTrack = canCast,
            accentColor = accentColor,
            onRescan = onRescanCastDevices,
            onSelectDevice = onSelectCastDevice,
            onPlay = onCastPlay,
            onPause = onCastPause,
            onStopAndDisconnect = onCastStopAndDisconnect,
            onDismiss = onDismissCastSheet
        )
    }
    if (oledSaverActive) {
        OledSaverOverlay(currentTrack = playbackState.currentTrack, onWake = onWakeOled)
    }
    if (availableUpdate != null) {
        UpdateAvailableDialog(
            updateInfo = availableUpdate,
            downloadState = updateDownloadState,
            onDownloadClick = { onDownloadUpdateClick(availableUpdate) },
            onInstallClick = onInstallUpdateClick,
            onOpenBrowserClick = { onOpenUpdateBrowserClick(availableUpdate) },
            onDismiss = onDismissUpdateDialog
        )
    }
}
