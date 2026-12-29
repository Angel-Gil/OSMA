package com.osma.app.di

import android.content.Context
import com.osma.app.constants.PlaybackConstants
import com.osma.app.data.auth.SecureSessionStore
import com.osma.app.data.cast.DlnaCastController
import com.osma.app.data.ffi.RustMusicDataSource
import com.osma.app.data.repository.MusicRepository
import com.osma.app.data.repository.MusicRepositoryImpl
import com.osma.app.data.update.AppUpdateManager
import com.osma.app.domain.model.AppIncomingAction
import com.osma.app.media.AudioBeatMonitor
import com.osma.app.media.AudioEqualizerController
import com.osma.app.media.AudioOfflineStore
import com.osma.app.media.NetworkMonitor
import com.osma.app.media.PlaybackExtrasCoordinator
import com.osma.app.media.QueuePlaybackManager
import com.osma.app.media.QueuePreloader
import com.osma.app.media.StreamHeaderRegistry
import com.osma.app.media.VideoMp4Downloader
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.util.Locale

class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    private val deviceLocale: Locale = Locale.getDefault()

    val sessionStore = SecureSessionStore(appContext)

    private val rustDataSource: RustMusicDataSource = RustMusicDataSource(
        cacheDir = File(appContext.filesDir, PlaybackConstants.CACHE_DIR_NAME),
        languageTag = deviceLocale.language.ifBlank { "es" },
        countryCode = deviceLocale.country.ifBlank { "US" }
    )

    val musicRepository: MusicRepository = MusicRepositoryImpl(rustDataSource).also { repo ->
        repo.setPreferTopicAudio(sessionStore.isPreferTopicAudioEnabled())
        val savedCookie = sessionStore.loadCookie()
        if (!savedCookie.isNullOrBlank()) {
            repo.setCookieSession(savedCookie)
        }
    }

    val streamHeaderRegistry = StreamHeaderRegistry()
    val dlnaCastController = DlnaCastController(appContext)
    val appUpdateManager = AppUpdateManager(appContext).apply { checkForUpdateOnColdStart() }
    val networkMonitor = NetworkMonitor(appContext).apply { start() }
    val audioBeatMonitor = AudioBeatMonitor()
    val audioEqualizerController = AudioEqualizerController(appContext, sessionStore)
    val audioOfflineStore = AudioOfflineStore(appContext, musicRepository, sessionStore, networkMonitor)
    val videoMp4Downloader = VideoMp4Downloader(appContext, musicRepository)
    val queuePlaybackManager = QueuePlaybackManager(
        appContext = appContext,
        repository = musicRepository,
        headerRegistry = streamHeaderRegistry,
        sessionStore = sessionStore,
        offlineStore = audioOfflineStore,
        networkMonitor = networkMonitor,
        equalizerController = audioEqualizerController
    )
    val queuePreloader = QueuePreloader(
        appContext = appContext,
        queueManager = queuePlaybackManager,
        offlineStore = audioOfflineStore,
        networkMonitor = networkMonitor,
        sessionStore = sessionStore
    )
    val playbackExtrasCoordinator = PlaybackExtrasCoordinator(
        repository = musicRepository,
        queueManager = queuePlaybackManager,
        sessionStore = sessionStore,
        networkMonitor = networkMonitor
    )

    private val _incomingAction = MutableStateFlow<AppIncomingAction?>(null)
    val incomingAction: StateFlow<AppIncomingAction?> = _incomingAction.asStateFlow()

    fun emitIncomingAction(action: AppIncomingAction) {
        _incomingAction.value = action
    }

    fun clearIncomingAction() {
        _incomingAction.value = null
    }
}
