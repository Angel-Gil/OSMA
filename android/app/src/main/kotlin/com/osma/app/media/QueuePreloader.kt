package com.osma.app.media

import com.osma.app.constants.PlaybackConstants
import com.osma.app.data.auth.SecureSessionStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/**
 * Pre-descarga en cache temporal hasta 4 canciones adelante en la cola cuando hay red.
 */
class QueuePreloader(
    private val queueManager: QueuePlaybackManager,
    private val offlineStore: AudioOfflineStore,
    private val networkMonitor: NetworkMonitor,
    private val sessionStore: SecureSessionStore
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var preloadJob: Job? = null

    init {
        scope.launch {
            combine(
                queueManager.state,
                networkMonitor.isOnline,
                networkMonitor.isWifiConnected
            ) { playback, online, wifi ->
                Triple(playback.currentIndex to playback.queue, online, wifi)
            }
                .distinctUntilChanged { old, new ->
                    old.first.first == new.first.first &&
                        old.second == new.second &&
                        old.third == new.third &&
                        old.first.second.map { it.id } == new.first.second.map { it.id }
                }
                .collect { (indexQueue, online, wifi) ->
                    val (index, queue) = indexQueue
                    val blockedByWifiOnly = sessionStore.isWifiOnlyDownloadsEnabled() && !wifi
                    if (!online || blockedByWifiOnly || index < 0) {
                        preloadJob?.cancel()
                        return@collect
                    }
                    // Incluye la pista actual primero para asegurar reproducción completa ante cortes de red.
                    val window = queue.drop(index).take(1 + PlaybackConstants.PRELOAD_LOOKAHEAD_COUNT)
                        .filterNot { DeviceAudioScanner.isDeviceTrack(it.id) }
                    val protectedIds = window.map { it.id }.toSet()
                    scheduleLookahead(window, protectedIds)
                }
        }
    }

    fun triggerRefresh() {
        val snapshot = queueManager.state.value
        val blockedByWifiOnly = sessionStore.isWifiOnlyDownloadsEnabled() && !networkMonitor.isWifiConnected.value
        if (!networkMonitor.isOnline.value || blockedByWifiOnly || snapshot.currentIndex < 0) return
        val window = snapshot.queue
            .drop(snapshot.currentIndex)
            .take(1 + PlaybackConstants.PRELOAD_LOOKAHEAD_COUNT)
            .filterNot { DeviceAudioScanner.isDeviceTrack(it.id) }
        val protectedIds = window.map { it.id }.toSet()
        scheduleLookahead(window, protectedIds)
    }

    fun release() {
        preloadJob?.cancel()
        scope.cancel()
    }

    private fun scheduleLookahead(
        tracks: List<com.osma.app.domain.model.Track>,
        protectedIds: Set<String>
    ) {
        preloadJob?.cancel()
        if (tracks.isEmpty()) return
        val quality = sessionStore.getPreferredQuality()
        preloadJob = scope.launch {
            // Espera breve para no saturar la red al saltar varias pistas seguidas.
            delay(1_200L)
            for (track in tracks) {
                if (!networkMonitor.isOnline.value) break
                if (sessionStore.isWifiOnlyDownloadsEnabled() && !networkMonitor.isWifiConnected.value) break
                offlineStore.preloadTrack(track, quality, protectedIds)
            }
        }
    }
}
