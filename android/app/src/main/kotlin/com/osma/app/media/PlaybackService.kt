package com.osma.app.media

import android.app.PendingIntent
import android.bluetooth.BluetoothA2dp
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.osma.app.MainActivity
import com.osma.app.R
import com.osma.app.OsmaApplication
import com.osma.app.domain.model.Track

/**
 * Servicio Media3 (`MediaLibraryService`) para reproduccion en segundo plano y Android Auto.
 */
@OptIn(UnstableApi::class)
class PlaybackService : MediaLibraryService() {

    private var exoPlayer: ExoPlayer? = null
    private var crossfadePlayer: ExoPlayer? = null
    private var mediaLibrarySession: MediaLibrarySession? = null
    private var lockManager: PlaybackLockManager? = null
    private var bluetoothReceiver: BluetoothResumeReceiver? = null
    @Volatile
    private var activePlayerTag: Int = 0

    override fun onCreate() {
        super.onCreate()
        val container = (application as OsmaApplication).container
        val queueManager = container.queuePlaybackManager
        val chunkedFactory = GooglevideoChunkedDataSource.Factory(queueManager.headerRegistry) {
            container.networkMonitor.bandwidthProfile.value
        }
        val cachedFactory = AudioDiskCache.buildCachedDataSourceFactory(this, chunkedFactory)
        val unifiedFactory = DefaultDataSource.Factory(this, cachedFactory)
        val sourceFactory = AdaptiveMediaSourceFactory(unifiedFactory)
        // El video omite AudioDiskCache (256 MB) para no expulsar música precargada.
        val videoDataFactory = DefaultDataSource.Factory(this, chunkedFactory)
        val videoSourceFactory = AdaptiveMediaSourceFactory(videoDataFactory)
        val mainTrackSelector = DefaultTrackSelector(this)
        val auxTrackSelector = DefaultTrackSelector(this)

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        val beatMonitor = container.audioBeatMonitor
        val eqController = container.audioEqualizerController
        activePlayerTag = 0
        val dspProcessorA = TenBandDspAudioProcessor { eqController.activeDspConfig }
        val dspProcessorB = TenBandDspAudioProcessor { eqController.activeDspConfig }
        val processorA = BeatAnalyzerAudioProcessor(beatMonitor) { activePlayerTag == 0 }
        val processorB = BeatAnalyzerAudioProcessor(beatMonitor) { activePlayerTag == 1 }

        val renderersFactoryA = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink = DefaultAudioSink.Builder(context)
                .setEnableFloatOutput(enableFloatOutput)
                .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                .setAudioProcessors(arrayOf(dspProcessorA, processorA))
                .build()
        }
        val renderersFactoryB = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink = DefaultAudioSink.Builder(context)
                .setEnableFloatOutput(enableFloatOutput)
                .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                .setAudioProcessors(arrayOf(dspProcessorB, processorB))
                .build()
        }

        val player = ExoPlayer.Builder(this, renderersFactoryA)
            .setTrackSelector(mainTrackSelector)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .setLoadControl(createFastLoadControl())
            .build()
        // Segundo reproductor auxiliar sin foco de audio para Crossfade A/B real sin micro-corte.
        val auxPlayer = ExoPlayer.Builder(this, renderersFactoryB)
            .setTrackSelector(auxTrackSelector)
            .setAudioAttributes(audioAttributes, false)
            .setHandleAudioBecomingNoisy(true)
            .setLoadControl(createFastLoadControl())
            .build()
        val sessionIdListener = object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                if (audioSessionId > 0) eqController.attachAudioSession(audioSessionId)
            }
        }
        eqController.attachAudioSession(player.audioSessionId)
        player.addListener(sessionIdListener)

        val locks = PlaybackLockManager(this) {
            container.musicRepository.resetNetworkState()
            queueManager.headerRegistry.clear()
        }.apply { registerNetworkListener() }

        val sessionIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val notificationProvider = DefaultMediaNotificationProvider.Builder(this)
            .build()
            .apply { setSmallIcon(R.drawable.ic_music_note) }
        setMediaNotificationProvider(notificationProvider)

        val forwardingPlayer = QueueForwardingPlayer(player, queueManager)
        val session = MediaLibrarySession.Builder(
            this,
            forwardingPlayer,
            OsmaLibraryCallback(container)
        )
            .setSessionActivity(sessionIntent)
            .build()
        addSession(session)

        val receiver = BluetoothResumeReceiver(
            shouldAutoResume = { container.sessionStore.isBluetoothAutoResumeEnabled() },
            onAudioOutputConnected = { queueManager.resumeIfPaused() }
        )
        val filter = IntentFilter().apply {
            addAction(BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED)
            addAction(AudioManager.ACTION_HEADSET_PLUG)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(receiver, filter, RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(receiver, filter)
        }

        exoPlayer = player
        crossfadePlayer = auxPlayer
        mediaLibrarySession = session
        lockManager = locks
        bluetoothReceiver = receiver
        queueManager.attachService(
            exoPlayer = player,
            crossfadeExoPlayer = auxPlayer,
            audioAttributes = audioAttributes,
            sourceFactory = sourceFactory,
            videoMediaSourceFactory = videoSourceFactory,
            primaryTrackSelector = mainTrackSelector,
            secondaryTrackSelector = auxTrackSelector,
            playbackLockManager = locks,
            onActivePlayerChanged = { newActive, oldActive ->
                activePlayerTag = if (newActive === player) 0 else 1
                oldActive.removeListener(sessionIdListener)
                newActive.addListener(sessionIdListener)
                eqController.attachAudioSession(newActive.audioSessionId)
                mediaLibrarySession?.player = QueueForwardingPlayer(newActive, queueManager)
            }
        )
    }

    private fun createFastLoadControl(): DefaultLoadControl =
        DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                FAST_MIN_BUFFER_MS,
                FAST_MAX_BUFFER_MS,
                FAST_BUFFER_FOR_PLAYBACK_MS,
                FAST_BUFFER_AFTER_REBUFFER_MS
            )
            .build()

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? =
        mediaLibrarySession

    companion object {
        private const val FAST_MIN_BUFFER_MS = 15_000
        private const val FAST_MAX_BUFFER_MS = 45_000
        private const val FAST_BUFFER_FOR_PLAYBACK_MS = 400
        private const val FAST_BUFFER_AFTER_REBUFFER_MS = 1_000
    }

    override fun onDestroy() {
        val container = (application as OsmaApplication).container
        bluetoothReceiver?.let { runCatching { unregisterReceiver(it) } }
        bluetoothReceiver = null
        container.queuePlaybackManager.detachService()
        container.audioEqualizerController.releaseEffects()
        lockManager?.release()
        lockManager = null
        mediaLibrarySession?.release()
        mediaLibrarySession = null
        crossfadePlayer?.release()
        crossfadePlayer = null
        exoPlayer?.release()
        exoPlayer = null
        super.onDestroy()
    }

    private class OsmaLibraryCallback(
        private val container: com.osma.app.di.AppContainer
    ) : MediaLibrarySession.Callback {

        override fun onGetLibraryRoot(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<MediaItem>> {
            val root = browsableNode(ROOT_ID, "OSMA")
            return Futures.immediateFuture(LibraryResult.ofItem(root, params))
        }

        override fun onGetChildren(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            parentId: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> {
            val items: List<MediaItem> = when {
                parentId == ROOT_ID -> listOf(
                    browsableNode(NODE_FAVORITES, "Favoritos"),
                    browsableNode(NODE_DOWNLOADS, "Descargas"),
                    browsableNode(NODE_PLAYLISTS, "Playlists"),
                    browsableNode(NODE_HISTORY, "Recientes")
                )
                parentId == NODE_FAVORITES -> container.musicRepository.getLocalLikes()
                    .map { playableItem(NODE_FAVORITES, it) }
                parentId == NODE_DOWNLOADS -> container.audioOfflineStore.downloadedTracks.value
                    .map { playableItem(NODE_DOWNLOADS, it.track) }
                parentId == NODE_PLAYLISTS -> container.musicRepository.getLocalPlaylists()
                    .map { browsableNode("$PLAYLIST_PREFIX${it.id}", it.title) }
                parentId.startsWith(PLAYLIST_PREFIX) -> {
                    val playlistId = parentId.removePrefix(PLAYLIST_PREFIX)
                    container.musicRepository.getLocalPlaylist(playlistId)?.tracks.orEmpty()
                        .map { playableItem(parentId, it) }
                }
                else -> emptyList()
            }
            return Futures.immediateFuture(
                LibraryResult.ofItemList(ImmutableList.copyOf(items), params)
            )
        }

        override fun onSetMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
            startIndex: Int,
            startPositionMs: Long
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
            val targetId = mediaItems.firstOrNull()?.mediaId.orEmpty()
            handleAndroidAutoSelection(targetId)
            return super.onSetMediaItems(mediaSession, controller, mediaItems, startIndex, startPositionMs)
        }

        private fun handleAndroidAutoSelection(mediaId: String) {
            val parts = mediaId.split("|", limit = 2)
            if (parts.size != 2) return
            val (node, trackId) = parts
            val list = when {
                node == NODE_FAVORITES -> container.musicRepository.getLocalLikes()
                node == NODE_DOWNLOADS -> container.audioOfflineStore.downloadedTracks.value.map { it.track }
                node.startsWith(PLAYLIST_PREFIX) ->
                    container.musicRepository.getLocalPlaylist(node.removePrefix(PLAYLIST_PREFIX))?.tracks.orEmpty()
                else -> emptyList()
            }
            val startIdx = list.indexOfFirst { it.id == trackId }
            if (startIdx >= 0) {
                container.queuePlaybackManager.playCollection(list, startIdx)
            }
        }

        private fun browsableNode(id: String, title: String): MediaItem = MediaItem.Builder()
            .setMediaId(id)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(title)
                    .setIsBrowsable(true)
                    .setIsPlayable(false)
                    .build()
            )
            .build()

        private fun playableItem(parentNode: String, track: Track): MediaItem = MediaItem.Builder()
            .setMediaId("$parentNode|${track.id}")
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(track.title)
                    .setArtist(track.artistDisplay)
                    .setArtworkUri(track.highResArtworkUrl?.let(Uri::parse))
                    .setIsBrowsable(false)
                    .setIsPlayable(true)
                    .build()
            )
            .build()

        companion object {
            private const val ROOT_ID = "osma_root"
            private const val NODE_FAVORITES = "osma_favorites"
            private const val NODE_DOWNLOADS = "osma_downloads"
            private const val NODE_PLAYLISTS = "osma_playlists"
            private const val NODE_HISTORY = "osma_history"
            private const val PLAYLIST_PREFIX = "osma_pl_"
        }
    }
}
