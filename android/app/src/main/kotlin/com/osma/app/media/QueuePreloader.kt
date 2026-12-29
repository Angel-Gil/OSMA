package com.osma.app.media

import android.content.Context
import coil.Coil
import coil.request.ImageRequest
import com.osma.app.data.auth.SecureSessionStore
import com.osma.app.domain.model.BandwidthProfile
import com.osma.app.domain.model.Track
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/**
 * Pre-descarga en cache temporal las siguientes canciones de la cola ajustando ventana
 * y concurrencia al perfil de red/térmico (`4` en modo normal, `8` en Wi-Fi rápido no medido).
 */
class QueuePreloader(
    private val appContext: Context,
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
                networkMonitor.isWifiConnected,
                networkMonitor.bandwidthProfile
            ) { playback, online, wifi, profile ->
                PreloadTrigger(
                    index = playback.currentIndex,
                    queue = playback.queue,
                    online = online,
                    wifi = wifi,
                    profile = profile
                )
            }
                .distinctUntilChanged { old, new ->
                    old.index == new.index &&
                        old.online == new.online &&
                        old.wifi == new.wifi &&
                        old.profile == new.profile &&
                        old.queue.map { it.id } == new.queue.map { it.id }
                }
                .collect { trigger ->
                    val blockedByWifiOnly = sessionStore.isWifiOnlyDownloadsEnabled() && !trigger.wifi
                    if (!trigger.online || blockedByWifiOnly || trigger.index < 0) {
                        preloadJob?.cancel()
                        return@collect
                    }
                    // Incluye la pista actual primero para asegurar reproducción completa ante cortes de red.
                    val window = trigger.queue.drop(trigger.index)
                        .take(1 + trigger.profile.preloadLookaheadCount)
                        .filterNot { DeviceAudioScanner.isDeviceTrack(it.id) }
                    val protectedIds = window.map { it.id }.toSet()
                    scheduleLookahead(window, protectedIds, trigger.profile)
                }
        }
    }

    fun triggerRefresh() {
        val snapshot = queueManager.state.value
        val profile = networkMonitor.bandwidthProfile.value
        val blockedByWifiOnly = sessionStore.isWifiOnlyDownloadsEnabled() && !networkMonitor.isWifiConnected.value
        if (!networkMonitor.isOnline.value || blockedByWifiOnly || snapshot.currentIndex < 0) return
        val window = snapshot.queue
            .drop(snapshot.currentIndex)
            .take(1 + profile.preloadLookaheadCount)
            .filterNot { DeviceAudioScanner.isDeviceTrack(it.id) }
        val protectedIds = window.map { it.id }.toSet()
        scheduleLookahead(window, protectedIds, profile)
    }

    fun release() {
        preloadJob?.cancel()
        scope.cancel()
    }

    private fun scheduleLookahead(
        tracks: List<Track>,
        protectedIds: Set<String>,
        profile: BandwidthProfile
    ) {
        preloadJob?.cancel()
        if (tracks.isEmpty()) return
        val quality = sessionStore.getPreferredQuality()
        preloadJob = scope.launch {
            delay(profile.preloadDebounceMs)
            prewarmUpcomingArtwork(tracks, profile.prewarmArtworkAndLyricsCount)
            if (profile.preloadTrackConcurrency <= 1) {
                for (track in tracks) {
                    if (!networkMonitor.isOnline.value) break
                    if (sessionStore.isWifiOnlyDownloadsEnabled() && !networkMonitor.isWifiConnected.value) break
                    offlineStore.preloadTrack(track, quality, protectedIds)
                }
            } else {
                val semaphore = Semaphore(profile.preloadTrackConcurrency)
                tracks.map { track ->
                    async(Dispatchers.IO) {
                        semaphore.withPermit {
                            if (!networkMonitor.isOnline.value) return@withPermit
                            if (sessionStore.isWifiOnlyDownloadsEnabled() && !networkMonitor.isWifiConnected.value) return@withPermit
                            offlineStore.preloadTrack(track, quality, protectedIds)
                        }
                    }
                }.awaitAll()
            }
        }
    }

    private fun prewarmUpcomingArtwork(tracks: List<Track>, count: Int) {
        if (count <= 0) return
        val imageLoader = Coil.imageLoader(appContext)
        tracks.drop(1).take(count).forEach { track ->
            val artworkUrl = track.highResArtworkUrl ?: return@forEach
            val request = ImageRequest.Builder(appContext)
                .data(artworkUrl)
                .build()
            imageLoader.enqueue(request)
        }
    }

    private data class PreloadTrigger(
        val index: Int,
        val queue: List<Track>,
        val online: Boolean,
        val wifi: Boolean,
        val profile: BandwidthProfile
    )
}
