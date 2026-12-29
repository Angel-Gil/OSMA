package com.osma.app.ui.state

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.osma.app.data.auth.SecureSessionStore
import com.osma.app.data.repository.MusicRepository
import com.osma.app.data.scrobble.ListenBrainzScrobbler
import com.osma.app.domain.model.AccentColorPreset
import com.osma.app.domain.model.AccountProfile
import com.osma.app.domain.model.AmbientIntensity
import com.osma.app.domain.model.AppVisualStyle
import com.osma.app.domain.model.AudioQuality
import com.osma.app.domain.model.BackupImportSummary
import com.osma.app.domain.model.CollectionSummary
import com.osma.app.domain.model.CornerStyle
import com.osma.app.domain.model.DownloadFormat
import com.osma.app.domain.model.FolderFilterMode
import com.osma.app.domain.model.ImportedTrackEntry
import com.osma.app.domain.model.LibraryTab
import com.osma.app.domain.model.LocalAudioItem
import com.osma.app.domain.model.LocalFolderFilterConfig
import com.osma.app.domain.model.LocalFolderSummary
import com.osma.app.domain.model.LocalLibraryFilter
import com.osma.app.domain.model.LocalPlaylist
import com.osma.app.domain.model.PlayerBackdropStyle
import com.osma.app.domain.model.PlayerColorSource
import com.osma.app.domain.model.PlaylistMatchItem
import com.osma.app.domain.model.PlaylistTransferCodec
import com.osma.app.domain.model.RecapSummary
import com.osma.app.domain.model.RefreshRatePreference
import com.osma.app.domain.model.SearchFilter
import com.osma.app.domain.model.SmartPlaylistBuilder
import com.osma.app.domain.model.TextScalePreference
import com.osma.app.domain.model.ThemeSurfaceMode
import com.osma.app.domain.model.Track
import com.osma.app.domain.model.VideoQuality
import com.osma.app.data.playback.WeeklyBackupManager
import com.osma.app.media.AudioOfflineStore
import com.osma.app.media.DeviceAudioScanner
import com.osma.app.media.DownloadStorageTarget
import com.osma.app.media.PlaybackExtrasCoordinator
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
    val downloadQuality: AudioQuality = AudioQuality.HIGH,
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
    val visualStyle: AppVisualStyle = AppVisualStyle.OSMA_AMOLED,
    val surfaceMode: ThemeSurfaceMode = ThemeSurfaceMode.DARK,
    val accentPreset: AccentColorPreset = AccentColorPreset.RED,
    val playerColorSource: PlayerColorSource = PlayerColorSource.ALBUM_ART,
    val cornerStyle: CornerStyle = CornerStyle.NORMAL,
    val textScale: TextScalePreference = TextScalePreference.NORMAL,
    val amoledThemeEnabled: Boolean = false,
    val ambientIntensity: AmbientIntensity = AmbientIntensity.VIBRANT,
    val autoplayEnabled: Boolean = true,
    val preferTopicAudio: Boolean = true,
    val isLoading: Boolean = false,
    val historyTracks: List<Track> = emptyList(),
    val likedTracks: List<Track> = emptyList(),
    val allLocalAudioItems: List<LocalAudioItem> = emptyList(),
    val localAudioItems: List<LocalAudioItem> = emptyList(),
    val localFolders: List<LocalFolderSummary> = emptyList(),
    val localFolderFilter: LocalFolderFilterConfig = LocalFolderFilterConfig(),
    val hasScannedDevice: Boolean = false,
    val deviceTracks: List<Track> = emptyList(),
    val weeklyBackupEnabled: Boolean = false,
    val weeklyBackupFolderLabel: String = "Sin carpeta elegida",
    val lastWeeklyBackupMs: Long = 0L,
    val listenBrainzEnabled: Boolean = false,
    val listenBrainzUsername: String? = null,
    val listenBrainzHasToken: Boolean = false,
    val listenBrainzStatus: String? = null,
    val isValidatingListenBrainz: Boolean = false,
    val secretYoutubeUnlocked: Boolean = false,
    val youtubeModeEnabled: Boolean = false,
    val videoQuality: VideoQuality = VideoQuality.P720,
    val videoAmbientModeEnabled: Boolean = true,
    val localPlaylists: List<LocalPlaylist> = emptyList(),
    val savedPlaylists: List<CollectionSummary> = emptyList(),
    val savedAlbums: List<CollectionSummary> = emptyList(),
    val recap: RecapSummary = RecapSummary(),
    val recapWindowDays: Int? = 30,
    val smartMostPlayedCount: Int = 0,
    val smartForgottenCount: Int = 0,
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
            downloadQuality = sessionStore.getDownloadQuality(),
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
            visualStyle = sessionStore.getAppVisualStyle(),
            surfaceMode = sessionStore.getThemeSurfaceMode(),
            accentPreset = sessionStore.getAccentColorPreset(),
            playerColorSource = sessionStore.getPlayerColorSource(),
            cornerStyle = sessionStore.getCornerStyle(),
            textScale = sessionStore.getTextScalePreference(),
            amoledThemeEnabled = sessionStore.getThemeSurfaceMode() == ThemeSurfaceMode.AMOLED,
            ambientIntensity = sessionStore.getAmbientIntensity(),
            autoplayEnabled = sessionStore.isAutoplayEnabled(),
            preferTopicAudio = sessionStore.isPreferTopicAudioEnabled(),
            localFolderFilter = sessionStore.getLocalFolderFilterConfig(),
            weeklyBackupEnabled = sessionStore.isWeeklyBackupEnabled(),
            weeklyBackupFolderLabel = sessionStore.getWeeklyBackupTreeUri()?.let {
                DownloadStorageTarget.describeTargetFolder(it)
            } ?: "Sin carpeta elegida",
            lastWeeklyBackupMs = sessionStore.getLastWeeklyBackupMs(),
            listenBrainzEnabled = sessionStore.isListenBrainzEnabled(),
            listenBrainzUsername = sessionStore.getListenBrainzUsername(),
            listenBrainzHasToken = !sessionStore.loadListenBrainzToken().isNullOrBlank(),
            secretYoutubeUnlocked = sessionStore.isSecretYoutubeUnlocked(),
            youtubeModeEnabled = sessionStore.isYoutubeModeEnabled(),
            videoQuality = sessionStore.getVideoQuality(),
            videoAmbientModeEnabled = sessionStore.isVideoAmbientModeEnabled()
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

    fun setStreamingQuality(quality: AudioQuality) {
        setPreferredQuality(quality)
    }

    fun setDownloadQuality(quality: AudioQuality) {
        sessionStore.setDownloadQuality(quality)
        _uiState.update { it.copy(downloadQuality = quality) }
    }

    fun setPreferredDownloadFormat(format: DownloadFormat) {
        sessionStore.setPreferredDownloadFormat(format)
        _uiState.update { it.copy(preferredFormat = format) }
    }

    fun setDownloadPreferences(format: DownloadFormat, quality: AudioQuality, alwaysUse: Boolean) {
        sessionStore.setPreferredDownloadFormat(format)
        sessionStore.setDownloadQuality(quality)
        sessionStore.setAlwaysUseDownloadOptions(alwaysUse)
        _uiState.update {
            it.copy(
                preferredFormat = format,
                downloadQuality = quality,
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

    fun setVisualStyle(style: AppVisualStyle) {
        sessionStore.setAppVisualStyle(style)
        _uiState.update { it.copy(visualStyle = style) }
    }

    fun setSurfaceMode(mode: ThemeSurfaceMode) {
        sessionStore.setThemeSurfaceMode(mode)
        _uiState.update { it.copy(surfaceMode = mode, amoledThemeEnabled = mode == ThemeSurfaceMode.AMOLED) }
    }

    fun setAccentPreset(preset: AccentColorPreset) {
        sessionStore.setAccentColorPreset(preset)
        _uiState.update { it.copy(accentPreset = preset) }
    }

    fun setPlayerColorSource(source: PlayerColorSource) {
        sessionStore.setPlayerColorSource(source)
        _uiState.update { it.copy(playerColorSource = source) }
    }

    fun setCornerStyle(style: CornerStyle) {
        sessionStore.setCornerStyle(style)
        _uiState.update { it.copy(cornerStyle = style) }
    }

    fun setTextScale(pref: TextScalePreference) {
        sessionStore.setTextScalePreference(pref)
        _uiState.update { it.copy(textScale = pref) }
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
        val mode = if (enabled) ThemeSurfaceMode.AMOLED else ThemeSurfaceMode.DARK
        setSurfaceMode(mode)
    }

    fun setAmbientIntensity(intensity: AmbientIntensity) {
        sessionStore.setAmbientIntensity(intensity)
        _uiState.update { it.copy(ambientIntensity = intensity) }
    }

    fun setAutoplayEnabled(enabled: Boolean) {
        sessionStore.setAutoplayEnabled(enabled)
        _uiState.update { it.copy(autoplayEnabled = enabled) }
    }

    fun setPreferTopicAudio(enabled: Boolean) {
        sessionStore.setPreferTopicAudioEnabled(enabled)
        repository.setPreferTopicAudio(enabled)
        _uiState.update { it.copy(preferTopicAudio = enabled) }
    }

    fun unlockSecretYoutube() {
        sessionStore.setSecretYoutubeUnlocked(true)
        _uiState.update { it.copy(secretYoutubeUnlocked = true) }
    }

    fun hideSecretYoutube() {
        sessionStore.setYoutubeModeEnabled(false)
        sessionStore.setSecretYoutubeUnlocked(false)
        _uiState.update { it.copy(youtubeModeEnabled = false, secretYoutubeUnlocked = false) }
    }

    fun setYoutubeModeEnabled(enabled: Boolean) {
        val allowed = enabled && sessionStore.isSecretYoutubeUnlocked()
        sessionStore.setYoutubeModeEnabled(allowed)
        _uiState.update { it.copy(youtubeModeEnabled = allowed) }
    }

    fun setVideoQuality(quality: VideoQuality) {
        sessionStore.setVideoQuality(quality)
        _uiState.update { it.copy(videoQuality = quality) }
    }

    fun setVideoAmbientModeEnabled(enabled: Boolean) {
        sessionStore.setVideoAmbientModeEnabled(enabled)
        _uiState.update { it.copy(videoAmbientModeEnabled = enabled) }
    }

    fun loadDeviceTracks(context: Context) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            val scanned = withContext(Dispatchers.IO) { DeviceAudioScanner.scanDetailed(context) }
            val folders = LocalLibraryFilter.extractFolders(scanned)
            _uiState.update { current ->
                val filtered = LocalLibraryFilter.applyFolderFilter(scanned, current.localFolderFilter)
                current.copy(
                    allLocalAudioItems = scanned,
                    localFolders = folders,
                    localAudioItems = filtered,
                    deviceTracks = filtered.map { it.track },
                    hasScannedDevice = true,
                    isLoading = false,
                    errorMessage = null
                )
            }
        }
    }

    fun setLocalFolderFilterMode(mode: FolderFilterMode) {
        updateLocalFolderFilter { it.copy(mode = mode) }
    }

    fun toggleLocalFolderInActiveList(folderPath: String) {
        val normalized = LocalLibraryFilter.normalizeFolderPath(folderPath)
        updateLocalFolderFilter { config ->
            if (config.mode == FolderFilterMode.WHITELIST) {
                val next = if (normalized in config.whitelistFolders) {
                    config.whitelistFolders - normalized
                } else {
                    config.whitelistFolders + normalized
                }
                config.copy(whitelistFolders = next)
            } else {
                val next = if (normalized in config.blacklistFolders) {
                    config.blacklistFolders - normalized
                } else {
                    config.blacklistFolders + normalized
                }
                config.copy(blacklistFolders = next)
            }
        }
    }

    fun addCustomLocalFolderRule(rawFolderPath: String) {
        val normalized = LocalLibraryFilter.normalizeFolderPath(rawFolderPath)
        if (normalized.isBlank() || normalized == "Raíz") return
        updateLocalFolderFilter { config ->
            if (config.mode == FolderFilterMode.WHITELIST) {
                config.copy(whitelistFolders = config.whitelistFolders + normalized)
            } else {
                config.copy(blacklistFolders = config.blacklistFolders + normalized)
            }
        }
    }

    fun setLocalHideShortClips(hide: Boolean) {
        updateLocalFolderFilter { it.copy(hideShortClips = hide) }
    }

    fun applyExcludeVoiceNotesPreset() {
        updateLocalFolderFilter { config ->
            config.copy(
                mode = FolderFilterMode.BLACKLIST,
                blacklistFolders = config.blacklistFolders + LocalFolderFilterConfig.DEFAULT_BLACKLIST_FOLDERS,
                hideShortClips = true
            )
        }
    }

    fun resetLocalFolderFilter() {
        updateLocalFolderFilter { LocalFolderFilterConfig() }
    }

    private fun updateLocalFolderFilter(transform: (LocalFolderFilterConfig) -> LocalFolderFilterConfig) {
        _uiState.update { current ->
            val nextConfig = transform(current.localFolderFilter)
            sessionStore.saveLocalFolderFilterConfig(nextConfig)
            val filtered = LocalLibraryFilter.applyFolderFilter(current.allLocalAudioItems, nextConfig)
            current.copy(
                localFolderFilter = nextConfig,
                localAudioItems = filtered,
                deviceTracks = filtered.map { it.track }
            )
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

    fun setWeeklyBackupEnabled(enabled: Boolean) {
        sessionStore.setWeeklyBackupEnabled(enabled)
        _uiState.update { it.copy(weeklyBackupEnabled = enabled) }
    }

    fun setWeeklyBackupTreeUri(uri: String?) {
        sessionStore.setWeeklyBackupTreeUri(uri)
        _uiState.update {
            it.copy(
                weeklyBackupFolderLabel = uri?.let { raw -> DownloadStorageTarget.describeTargetFolder(raw) }
                    ?: "Sin carpeta elegida"
            )
        }
    }

    fun runWeeklyBackupNow(context: Context, onResult: (Result<String>) -> Unit) {
        viewModelScope.launch {
            val result = WeeklyBackupManager.runBackupNow(context, repository, sessionStore)
            if (result.isSuccess) {
                _uiState.update { it.copy(lastWeeklyBackupMs = sessionStore.getLastWeeklyBackupMs()) }
            }
            onResult(result)
        }
    }

    suspend fun runWeeklyBackupIfDue(context: Context): Boolean {
        val ran = WeeklyBackupManager.runIfDue(context, repository, sessionStore)
        if (ran) {
            _uiState.update { it.copy(lastWeeklyBackupMs = sessionStore.getLastWeeklyBackupMs()) }
        }
        return ran
    }

    suspend fun matchImportedEntries(
        entries: List<ImportedTrackEntry>,
        onProgress: (Int, Int) -> Unit
    ): List<PlaylistMatchItem> = withContext(Dispatchers.IO) {
        val total = entries.size
        entries.mapIndexed { index, entry ->
            val query = listOf(entry.title, entry.artist).filter { it.isNotBlank() }.joinToString(" ")
            val results = runCatching { repository.searchFiltered(query, SearchFilter.SONGS).tracks }
                .getOrDefault(emptyList())
                .take(5)
            val scored = results
                .map { cand -> cand to PlaylistTransferCodec.scoreTrackMatch(entry, cand) }
                .sortedByDescending { it.second }
            val best = scored.firstOrNull()
            val doubtful = best == null || PlaylistTransferCodec.isDoubtfulScore(best.second)
            onProgress(index + 1, total)
            PlaylistMatchItem(
                source = entry,
                candidates = scored.map { it.first },
                selectedCandidateIndex = if (best != null && !doubtful) 0 else if (best != null) 0 else null,
                isDoubtful = doubtful
            )
        }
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

    fun setListenBrainzEnabled(enabled: Boolean) {
        sessionStore.setListenBrainzEnabled(enabled)
        _uiState.update { it.copy(listenBrainzEnabled = enabled) }
    }

    fun saveAndValidateListenBrainzToken(rawToken: String) {
        val clean = rawToken.trim()
        if (clean.isEmpty()) {
            _uiState.update { it.copy(listenBrainzStatus = "Pega tu token de ListenBrainz.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isValidatingListenBrainz = true, listenBrainzStatus = "Validando token…") }
            val result = ListenBrainzScrobbler.validateToken(clean)
            result.fold(
                onSuccess = { username ->
                    sessionStore.saveListenBrainzToken(clean)
                    sessionStore.setListenBrainzUsername(username)
                    sessionStore.setListenBrainzEnabled(true)
                    _uiState.update {
                        it.copy(
                            isValidatingListenBrainz = false,
                            listenBrainzEnabled = true,
                            listenBrainzUsername = username,
                            listenBrainzHasToken = true,
                            listenBrainzStatus = "Conectado como @$username"
                        )
                    }
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            isValidatingListenBrainz = false,
                            listenBrainzStatus = error.message ?: "No se pudo validar el token"
                        )
                    }
                }
            )
        }
    }

    fun clearListenBrainzToken() {
        sessionStore.clearListenBrainzToken()
        _uiState.update {
            it.copy(
                listenBrainzEnabled = false,
                listenBrainzUsername = null,
                listenBrainzHasToken = false,
                listenBrainzStatus = "Token eliminado"
            )
        }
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
            val (mostPlayedCount, forgottenCount) = withContext(Dispatchers.IO) {
                val recapAll = repository.getRecapSummary(null)
                val recap30 = repository.getRecapSummary(30)
                val history = repository.getHistory()
                val downloads = offlineStore.downloadedTracks.value
                val mostPlayed = SmartPlaylistBuilder.buildMostPlayed(recapAll, history).size
                val forgotten = SmartPlaylistBuilder.buildForgotten30Days(
                    likedTracks = localLikes,
                    localPlaylists = localLists,
                    downloadedTracks = downloads,
                    recent30DayRecap = recap30
                ).size
                mostPlayed to forgotten
            }
            _uiState.update {
                it.copy(
                    isSignedIn = signedIn,
                    likedTracks = localLikes,
                    localPlaylists = localLists,
                    smartMostPlayedCount = mostPlayedCount,
                    smartForgottenCount = forgottenCount,
                    preferredQuality = sessionStore.getPreferredQuality(),
                    downloadQuality = sessionStore.getDownloadQuality()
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
