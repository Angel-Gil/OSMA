package com.ytma.app.di

import android.content.Context
import com.ytma.app.constants.PlaybackConstants
import com.ytma.app.data.auth.SecureSessionStore
import com.ytma.app.data.cast.DlnaCastController
import com.ytma.app.data.ffi.RustMusicDataSource
import com.ytma.app.data.repository.MusicRepository
import com.ytma.app.data.repository.MusicRepositoryImpl
import com.ytma.app.data.update.AppUpdateManager
import com.ytma.app.domain.model.AppIncomingAction
import com.ytma.app.media.AudioBeatMonitor
import com.ytma.app.media.AudioEqualizerController
import com.ytma.app.media.AudioOfflineStore
import com.ytma.app.media.NetworkMonitor
import com.ytma.app.media.PlaybackExtrasCoordinator
import com.ytma.app.media.QueuePlaybackManager
import com.ytma.app.media.QueuePreloader
import com.ytma.app.media.StreamHeaderRegistry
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
        queueManager = queuePlaybackManager,
        offlineStore = audioOfflineStore,
        networkMonitor = networkMonitor,
        sessionStore = sessionStore
    )
    val playbackExtrasCoordinator = PlaybackExtrasCoordinator(
        repository = musicRepository,
        queueManager = queuePlaybackManager,
        sessionStore = sessionStore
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
