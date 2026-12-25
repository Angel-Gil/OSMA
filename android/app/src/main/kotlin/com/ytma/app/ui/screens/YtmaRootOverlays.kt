package com.ytma.app.ui.screens

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import com.ytma.app.R
import com.ytma.app.domain.model.AmbientIntensity
import com.ytma.app.domain.model.AppUpdateInfo
import com.ytma.app.domain.model.AudioQuality
import com.ytma.app.domain.model.DownloadFormat
import com.ytma.app.domain.model.EqualizerPreset
import com.ytma.app.domain.model.EqualizerUiState
import com.ytma.app.domain.model.PlaybackExtrasState
import com.ytma.app.domain.model.PlaybackState
import com.ytma.app.domain.model.PlayerBackdropStyle
import com.ytma.app.domain.model.RefreshRatePreference
import com.ytma.app.domain.model.Track
import com.ytma.app.ui.components.AccountSettingsSheet
import com.ytma.app.ui.components.AddToPlaylistSheet
import com.ytma.app.ui.components.AudioTuningSheet
import com.ytma.app.ui.components.CreatePlaylistDialog
import com.ytma.app.ui.components.DownloadQualityDialog
import com.ytma.app.ui.components.EqualizerBottomSheet
import com.ytma.app.ui.components.OledSaverOverlay
import com.ytma.app.ui.components.QueueBottomSheet
import com.ytma.app.ui.components.RecapSheet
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
    accentColor: Color,
    snackbarHostState: SnackbarHostState,
    uiScope: CoroutineScope,
    showQueueSheet: Boolean,
    showAccountSheet: Boolean,
    showEqualizerSheet: Boolean,
    showAudioTuningSheet: Boolean,
    showRecapSheet: Boolean,
    showCreatePlaylistDialog: Boolean,
    showQualityOnlyDialog: Boolean,
    oledSaverActive: Boolean,
    trackForPlaylist: Track?,
    pendingDownload: PendingDownload?,
    onDismissQueue: () -> Unit,
    onSelectQueueIndex: (Int) -> Unit,
    onRemoveQueueIndex: (Int) -> Unit,
    onMoveQueueItem: (Int, Int) -> Unit,
    onClearUpcomingQueue: () -> Unit,
    onSaveQueueAsPlaylist: () -> Unit,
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
    onExportBackupClick: () -> Unit,
    onImportBackupClick: () -> Unit,
    onOpenQualityDialog: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onCheckUpdatesClick: () -> Unit,
    onDownloadUpdateClick: (AppUpdateInfo) -> Unit,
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
            onToggleAutoplay = onToggleAutoplay
        )
    }
    if (showAccountSheet) {
        AccountSettingsSheet(
            uiState = libraryState,
            appVersionName = appVersionName,
            sponsorBlockEnabled = extrasState.sponsorBlockEnabled,
            onToggleSponsorBlock = onToggleSponsorBlock,
            onChangeQualityClick = onOpenQualityDialog,
            onOpenEqualizerClick = onOpenEqualizer,
            onCheckUpdatesClick = onCheckUpdatesClick,
            onChooseDownloadFolder = onChooseDownloadFolder,
            onResetDownloadFolder = onResetDownloadFolder,
            onToggleAskFolder = onToggleAskFolder,
            onToggleAskFormat = onToggleAskFormat,
            onToggleOledMode = onToggleOledMode,
            onSelectOledTimeout = onSelectOledTimeout,
            onToggleWifiOnly = onToggleWifiOnly,
            onToggleBluetoothAutoResume = onToggleBluetoothAutoResume,
            onToggleVolumeNorm = onToggleVolumeNorm,
            onToggleAutoplay = onToggleAutoplay,
            onSelectRefreshRate = onSelectRefreshRate,
            onSelectBackdropStyle = onSelectBackdropStyle,
            onToggleBeatPulse = onToggleBeatPulse,
            onToggleVisualizer = onToggleVisualizer,
            onToggleAmoledTheme = onToggleAmoledTheme,
            onSelectAmbientIntensity = onSelectAmbientIntensity,
            volumeNormEnabled = equalizerState.volumeNormalizationEnabled,
            onExportBackupClick = onExportBackupClick,
            onImportBackupClick = onImportBackupClick,
            onSignInClick = onSignInClick,
            onSignOutClick = onSignOutClick,
            onDismiss = onDismissAccount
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
            initialQuality = libraryState.preferredQuality,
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
            initialQuality = libraryState.preferredQuality,
            initialAlwaysUse = libraryState.alwaysUseDownloadOptions,
            onConfirm = { format, quality, alwaysUse ->
                onConfirmDefaultQuality(format, quality, alwaysUse)
            },
            onDismiss = onDismissQualityDialog
        )
    }
    if (oledSaverActive) {
        OledSaverOverlay(currentTrack = playbackState.currentTrack, onWake = onWakeOled)
    }
    if (availableUpdate != null) {
        UpdateAvailableDialog(
            updateInfo = availableUpdate,
            onDownloadClick = { onDownloadUpdateClick(availableUpdate) },
            onDismiss = onDismissUpdateDialog
        )
    }
}
