package com.ytma.app.ui.state

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.ytma.app.data.auth.SecureSessionStore
import com.ytma.app.data.repository.MusicRepository
import com.ytma.app.domain.model.AccountProfile
import com.ytma.app.domain.model.AmbientIntensity
import com.ytma.app.domain.model.AudioQuality
import com.ytma.app.domain.model.BackupImportSummary
import com.ytma.app.domain.model.CollectionSummary
import com.ytma.app.domain.model.DownloadFormat
import com.ytma.app.domain.model.LibraryTab
import com.ytma.app.domain.model.LocalPlaylist
import com.ytma.app.domain.model.PlayerBackdropStyle
import com.ytma.app.domain.model.RecapSummary
import com.ytma.app.domain.model.RefreshRatePreference
import com.ytma.app.domain.model.Track
import com.ytma.app.media.AudioOfflineStore
import com.ytma.app.media.DeviceAudioScanner
import com.ytma.app.media.DownloadStorageTarget
import com.ytma.app.media.PlaybackExtrasCoordinator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class LibraryUiState(
    val isSignedIn: Boolean = false,
    val profile: AccountProfile? = null,
    val selectedTab: LibraryTab = LibraryTab.LIKED,
    val preferredQuality: AudioQuality = AudioQuality.HIGH,
    val preferredFormat: DownloadFormat = DownloadFormat.MP3,
    val alwaysUseDownloadOptions: Boolean = false,
    val downloadTreeUri: String? = null,
    val downloadFolderLabel: String = DownloadStorageTarget.describeTargetFolder(null),
    val askDownloadFolder: Boolean = false,
    val oledModeEnabled: Boolean = false,
    val oledTimeoutSeconds: Int = 45,
    val wifiOnlyDownloads: Boolean = false,
    val bluetoothAutoResume: Boolean = false,
    val refreshRatePreference: RefreshRatePreference = RefreshRatePreference.MAX_HIGH,
    val backdropStyle: PlayerBackdropStyle = PlayerBackdropStyle.FLUID_AURORA,
    val beatPulseEnabled: Boolean = true,
    val visualizerEnabled: Boolean = false,
    val amoledThemeEnabled: Boolean = false,
    val ambientIntensity: AmbientIntensity = AmbientIntensity.VIBRANT,
    val autoplayEnabled: Boolean = true,
    val isLoading: Boolean = false,
    val historyTracks: List<Track> = emptyList(),
    val likedTracks: List<Track> = emptyList(),
    val deviceTracks: List<Track> = emptyList(),
    val localPlaylists: List<LocalPlaylist> = emptyList(),
    val savedPlaylists: List<CollectionSummary> = emptyList(),
    val savedAlbums: List<CollectionSummary> = emptyList(),
    val recap: RecapSummary = RecapSummary(),
    val recapWindowDays: Int? = 30,
    val errorMessage: String? = null
)

class LibraryViewModel(
    private val repository: MusicRepository,
    private val sessionStore: SecureSessionStore,
    private val extrasCoordinator: PlaybackExtrasCoordinator,
    private val offlineStore: AudioOfflineStore
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        LibraryUiState(
            isSignedIn = repository.isSignedIn(),
            preferredQuality = sessionStore.getPreferredQuality(),
            preferredFormat = sessionStore.getPreferredDownloadFormat(),
            alwaysUseDownloadOptions = sessionStore.isAlwaysUseDownloadOptions(),
            downloadTreeUri = sessionStore.getDownloadTreeUri(),
            downloadFolderLabel = DownloadStorageTarget.describeTargetFolder(sessionStore.getDownloadTreeUri()),
            askDownloadFolder = sessionStore.isAskDownloadFolderEnabled(),
            oledModeEnabled = sessionStore.isOledModeEnabled(),
            oledTimeoutSeconds = sessionStore.getOledTimeoutSeconds(),
            wifiOnlyDownloads = sessionStore.isWifiOnlyDownloadsEnabled(),
            bluetoothAutoResume = sessionStore.isBluetoothAutoResumeEnabled(),
            refreshRatePreference = sessionStore.getRefreshRatePreference(),
            backdropStyle = sessionStore.getBackdropStyle(),
            beatPulseEnabled = sessionStore.isBeatPulseEnabled(),
            visualizerEnabled = sessionStore.isVisualizerEnabled(),
            amoledThemeEnabled = sessionStore.isAmoledThemeEnabled(),
            ambientIntensity = sessionStore.getAmbientIntensity(),
            autoplayEnabled = sessionStore.isAutoplayEnabled()
        )
    )
    val uiState: StateFlow<LibraryUiState> = _uiState.asStateFlow()

    val downloadedTracks = offlineStore.downloadedTracks
    val activeDownloadProgress = offlineStore.activeProgress

    init {
        refreshAll()
    }

    fun selectTab(tab: LibraryTab) {
        _uiState.update { it.copy(selectedTab = tab, errorMessage = null) }
        loadTab(tab)
    }

    fun setPreferredQuality(quality: AudioQuality) {
        sessionStore.setPreferredQuality(quality)
        _uiState.update { it.copy(preferredQuality = quality) }
    }

    fun setDownloadPreferences(format: DownloadFormat, quality: AudioQuality, alwaysUse: Boolean) {
        sessionStore.setPreferredDownloadFormat(format)
        sessionStore.setPreferredQuality(quality)
        sessionStore.setAlwaysUseDownloadOptions(alwaysUse)
        _uiState.update {
            it.copy(
                preferredFormat = format,
                preferredQuality = quality,
                alwaysUseDownloadOptions = alwaysUse
            )
        }
    }

    fun setAskFormatBeforeDownload(ask: Boolean) {
        sessionStore.setAlwaysUseDownloadOptions(!ask)
        _uiState.update { it.copy(alwaysUseDownloadOptions = !ask) }
    }

    fun setDownloadTreeUri(uri: String?) {
        sessionStore.setDownloadTreeUri(uri)
        _uiState.update {
            it.copy(
                downloadTreeUri = uri,
                downloadFolderLabel = DownloadStorageTarget.describeTargetFolder(uri)
            )
        }
    }

    fun setAskDownloadFolder(enabled: Boolean) {
        sessionStore.setAskDownloadFolderEnabled(enabled)
        _uiState.update { it.copy(askDownloadFolder = enabled) }
    }

    fun setOledModeEnabled(enabled: Boolean) {
        sessionStore.setOledModeEnabled(enabled)
        _uiState.update { it.copy(oledModeEnabled = enabled) }
    }

    fun setOledTimeoutSeconds(seconds: Int) {
        sessionStore.setOledTimeoutSeconds(seconds)
        _uiState.update { it.copy(oledTimeoutSeconds = seconds) }
    }

    fun setWifiOnlyDownloads(enabled: Boolean) {
        sessionStore.setWifiOnlyDownloadsEnabled(enabled)
        _uiState.update { it.copy(wifiOnlyDownloads = enabled) }
    }

    fun setBluetoothAutoResume(enabled: Boolean) {
        sessionStore.setBluetoothAutoResumeEnabled(enabled)
        _uiState.update { it.copy(bluetoothAutoResume = enabled) }
    }

    fun setRefreshRatePreference(pref: RefreshRatePreference) {
        sessionStore.setRefreshRatePreference(pref)
        _uiState.update { it.copy(refreshRatePreference = pref) }
    }

    fun setBackdropStyle(style: PlayerBackdropStyle) {
        sessionStore.setBackdropStyle(style)
        _uiState.update { it.copy(backdropStyle = style) }
    }

    fun setBeatPulseEnabled(enabled: Boolean) {
        sessionStore.setBeatPulseEnabled(enabled)
        _uiState.update { it.copy(beatPulseEnabled = enabled) }
    }

    fun setVisualizerEnabled(enabled: Boolean) {
        sessionStore.setVisualizerEnabled(enabled)
        _uiState.update { it.copy(visualizerEnabled = enabled) }
    }

    fun setAmoledThemeEnabled(enabled: Boolean) {
        sessionStore.setAmoledThemeEnabled(enabled)
        _uiState.update { it.copy(amoledThemeEnabled = enabled) }
    }

    fun setAmbientIntensity(intensity: AmbientIntensity) {
        sessionStore.setAmbientIntensity(intensity)
        _uiState.update { it.copy(ambientIntensity = intensity) }
    }

    fun setAutoplayEnabled(enabled: Boolean) {
        sessionStore.setAutoplayEnabled(enabled)
        _uiState.update { it.copy(autoplayEnabled = enabled) }
    }

    fun loadDeviceTracks(context: Context) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            val tracks = withContext(Dispatchers.IO) { DeviceAudioScanner.scan(context) }
            _uiState.update { it.copy(deviceTracks = tracks, isLoading = false) }
        }
    }

    fun loadRecap(windowDays: Int? = _uiState.value.recapWindowDays) {
        viewModelScope.launch {
            val summary = withContext(Dispatchers.IO) { repository.getRecapSummary(windowDays) }
            _uiState.update { it.copy(recap = summary, recapWindowDays = windowDays) }
        }
    }

    fun saveTracksAsPlaylist(title: String, tracks: List<Track>, onDone: (Int) -> Unit) {
        viewModelScope.launch {
            val savedCount = withContext(Dispatchers.IO) {
                val created = repository.createLocalPlaylist(title) ?: return@withContext 0
                tracks.distinctBy { it.id }.count { repository.addTrackToLocalPlaylist(created.id, it) }
            }
            val updated = withContext(Dispatchers.IO) { repository.getLocalPlaylists() }
            _uiState.update { it.copy(localPlaylists = updated) }
            onDone(savedCount)
        }
    }

    suspend fun exportBackupJson(): String = repository.exportLocalBackupJson()

    suspend fun importBackupJson(rawJson: String): BackupImportSummary {
        val summary = repository.importLocalBackupJson(rawJson)
        refreshAll()
        return summary
    }

    fun createPlaylist(title: String, initialTrack: Track? = null) {
        viewModelScope.launch {
            val created = withContext(Dispatchers.IO) {
                val playlist = repository.createLocalPlaylist(title)
                if (playlist != null && initialTrack != null) {
                    repository.addTrackToLocalPlaylist(playlist.id, initialTrack)
                }
                repository.getLocalPlaylists()
            }
            _uiState.update { it.copy(localPlaylists = created) }
        }
    }

    fun addTrackToPlaylist(playlistId: String, track: Track, onDone: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            val added = withContext(Dispatchers.IO) { repository.addTrackToLocalPlaylist(playlistId, track) }
            val updated = withContext(Dispatchers.IO) { repository.getLocalPlaylists() }
            _uiState.update { it.copy(localPlaylists = updated) }
            onDone(added)
        }
    }

    fun deleteLocalPlaylist(playlistId: String) {
        viewModelScope.launch {
            val updated = withContext(Dispatchers.IO) {
                repository.deleteLocalPlaylist(playlistId)
                repository.getLocalPlaylists()
            }
            _uiState.update { it.copy(localPlaylists = updated) }
        }
    }

    fun enqueueDownload(
        tracks: List<Track>,
        quality: AudioQuality,
        format: DownloadFormat = sessionStore.getPreferredDownloadFormat(),
        overrideTreeUri: String? = null
    ) {
        offlineStore.enqueueDownload(tracks, quality, format, overrideTreeUri)
    }

    fun removeDownload(videoId: String) {
        offlineStore.removeDownload(videoId)
    }

    fun onCookieCaptured(cookie: String, onSessionChanged: () -> Unit) {
        val authenticated = repository.setCookieSession(cookie)
        if (authenticated) {
            sessionStore.saveCookie(cookie)
            extrasCoordinator.refreshAuthState()
            _uiState.update { it.copy(isSignedIn = true) }
            refreshAll()
            onSessionChanged()
        }
    }

    fun signOut(onSessionChanged: () -> Unit) {
        sessionStore.clearCookie()
        repository.setCookieSession(null)
        extrasCoordinator.refreshAuthState()
        _uiState.update {
            it.copy(
                isSignedIn = false,
                profile = null,
                savedPlaylists = emptyList(),
                savedAlbums = emptyList(),
                selectedTab = if (it.selectedTab == LibraryTab.ALBUMS) LibraryTab.LIKED else it.selectedTab
            )
        }
        refreshAll()
        onSessionChanged()
    }

    fun clearHistory() {
        repository.clearHistory()
        _uiState.update { it.copy(historyTracks = emptyList()) }
    }

    fun refreshAll() {
        viewModelScope.launch {
            val signedIn = repository.isSignedIn()
            val localLikes = withContext(Dispatchers.IO) { repository.getLocalLikes() }
            val localLists = withContext(Dispatchers.IO) { repository.getLocalPlaylists() }
            _uiState.update {
                it.copy(
                    isSignedIn = signedIn,
                    likedTracks = localLikes,
                    localPlaylists = localLists,
                    preferredQuality = sessionStore.getPreferredQuality()
                )
            }
            if (signedIn) {
                runCatching { repository.getAccountProfile() }
                    .onSuccess { profile -> _uiState.update { it.copy(profile = profile) } }
            }
            loadTab(_uiState.value.selectedTab)
        }
    }

    fun loadTab(tab: LibraryTab) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            try {
                when (tab) {
                    LibraryTab.LIKED -> {
                        val local = withContext(Dispatchers.IO) { repository.getLocalLikes() }
                        val cloud = if (repository.isSignedIn()) {
                            runCatching { repository.getLikedSongs() }.getOrDefault(emptyList())
                        } else {
                            emptyList()
                        }
                        val merged = (local + cloud).distinctBy { it.id }
                        _uiState.update { it.copy(likedTracks = merged) }
                    }
                    LibraryTab.PLAYLISTS -> {
                        val local = withContext(Dispatchers.IO) { repository.getLocalPlaylists() }
                        val cloud = if (repository.isSignedIn()) {
                            runCatching { repository.getSavedPlaylists() }.getOrDefault(emptyList())
                        } else {
                            emptyList()
                        }
                        _uiState.update { it.copy(localPlaylists = local, savedPlaylists = cloud) }
                    }
                    LibraryTab.DOWNLOADS -> Unit
                    LibraryTab.DEVICE -> Unit
                    LibraryTab.HISTORY -> {
                        val tracks = repository.getHistory()
                        _uiState.update { it.copy(historyTracks = tracks) }
                    }
                    LibraryTab.ALBUMS -> {
                        if (repository.isSignedIn()) {
                            val albums = repository.getSavedAlbums()
                            _uiState.update { it.copy(savedAlbums = albums) }
                        }
                    }
                }
            } catch (error: Exception) {
                _uiState.update {
                    it.copy(errorMessage = error.message ?: "No se pudo cargar la biblioteca")
                }
            } finally {
                _uiState.update { it.copy(isLoading = false) }
            }
        }
    }

    class Factory(
        private val repository: MusicRepository,
        private val sessionStore: SecureSessionStore,
        private val extrasCoordinator: PlaybackExtrasCoordinator,
        private val offlineStore: AudioOfflineStore
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            LibraryViewModel(repository, sessionStore, extrasCoordinator, offlineStore) as T
    }
}
