package com.osma.app.media

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.SurfaceTexture
import android.util.Log
import android.view.TextureView
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.osma.app.constants.PlaybackConstants
import com.osma.app.data.auth.SecureSessionStore
import com.osma.app.data.playback.LastSessionStore
import com.osma.app.data.repository.MusicRepository
import com.osma.app.domain.model.ConnectivityBannerState
import com.osma.app.domain.model.EntityReference
import com.osma.app.domain.model.PlaybackState
import com.osma.app.domain.model.QueueOrderHelper
import com.osma.app.domain.model.RepeatModeState
import com.osma.app.domain.model.StreamInfo
import com.osma.app.domain.model.StreamSourceType
import com.osma.app.domain.model.Track
import com.osma.app.domain.model.TrackAudioMemory
import com.osma.app.domain.model.VideoAudioTrackOption
import com.osma.app.domain.model.VideoCaptionTrack
import com.osma.app.domain.model.VideoCodecPreference
import com.osma.app.domain.model.VideoStreamInfo
import com.osma.app.domain.model.YoutubeVideo
import com.osma.app.widget.OsmaWidgetProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Orquestador central de cola, Gapless, Crossfade, velocidad/tono, normalizacion y failover.
 */
@OptIn(UnstableApi::class)
class QueuePlaybackManager(
    private val appContext: Context,
    private val repository: MusicRepository,
    val headerRegistry: StreamHeaderRegistry,
    private val sessionStore: SecureSessionStore,
    private val offlineStore: AudioOfflineStore,
    private val networkMonitor: NetworkMonitor,
    private val equalizerController: AudioEqualizerController
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val lastSessionStore = LastSessionStore(appContext)

    private val _state = MutableStateFlow(
        PlaybackState(
            smartShuffleEnabled = sessionStore.isSmartShuffleEnabled(),
            autoplayEnabled = sessionStore.isAutoplayEnabled(),
            playbackSpeed = sessionStore.getPlaybackSpeed(),
            playbackPitch = sessionStore.getPlaybackPitch(),
            skipSilenceEnabled = sessionStore.isSkipSilenceEnabled(),
            crossfadeSeconds = sessionStore.getCrossfadeSeconds(),
            volumeNormalizationEnabled = sessionStore.isVolumeNormalizationEnabled(),
            videoCodecPreference = sessionStore.getVideoCodecPreference()
        )
    )
    val state: StateFlow<PlaybackState> = _state.asStateFlow()

    // Flujo desacoplado de alta frecuencia para no recomponer toda la app en cada tick de 150 ms.
    private val _positionMs = MutableStateFlow(0L)
    val positionMs: StateFlow<Long> = _positionMs.asStateFlow()

    private val _bufferedFraction = MutableStateFlow(0f)
    val bufferedFraction: StateFlow<Float> = _bufferedFraction.asStateFlow()

    private val _openNowPlayingEvent = MutableStateFlow(0L)
    val openNowPlayingEvent: StateFlow<Long> = _openNowPlayingEvent.asStateFlow()

    private var player: ExoPlayer? = null
    private var auxPlayer: ExoPlayer? = null
    private var musicAudioAttributes: AudioAttributes? = null
    private var onActivePlayerChanged: ((ExoPlayer, ExoPlayer) -> Unit)? = null
    private var mediaSourceFactory: AdaptiveMediaSourceFactory? = null
    private var videoSourceFactory: AdaptiveMediaSourceFactory? = null
    private var trackSelector: DefaultTrackSelector? = null
    private var auxTrackSelector: DefaultTrackSelector? = null
    private var activeVideoTextureView: TextureView? = null
    private var boundVideoPlayer: ExoPlayer? = null
    private var boundVideoTextureView: TextureView? = null
    private var boundSurfaceTexture: SurfaceTexture? = null
    private var firstVideoFrameRendered: Boolean = false
    private var videoSurfaceRecoveryTried: Boolean = false
    private var isAppInForeground: Boolean = true
    private var videoQueueItems: List<YoutubeVideo> = emptyList()
    private var lockManager: PlaybackLockManager? = null
    private var resolveJob: Job? = null
    private var neighborWarmupJob: Job? = null
    private var radioJob: Job? = null
    private var pollJob: Job? = null
    private var prefetchJob: Job? = null
    private var recoveryBannerJob: Job? = null
    private var crossfadeJob: Job? = null
    private var microFadeJob: Job? = null
    private var autoplayJob: Job? = null
    private var smartShuffleJob: Job? = null
    private var subtitleJob: Job? = null
    private var isCrossfading: Boolean = false
    private var videoCodecFallbackAttempted: Boolean = false
    private var prefetchedTrackId: String? = null
    private var prefetchedNextIndex: Int = -1
    private var prefetchedNextStream: StreamInfo? = null
    private var queuedGaplessTrackId: String? = null
    private var queuedGaplessIndex: Int = -1
    private var queuedGaplessStream: StreamInfo? = null
    private var activeRequestToken: Long = 0L
    private var lastSmartShuffleSeedId: String? = null
    private var lastAutoplaySeedId: String? = null
    private var unshuffledQueue: List<Track> = emptyList()
    private val playedIndexHistory = ArrayDeque<Int>()
    private var failoverAttempts = 0
    private var pendingAutoPlay = false
    private var pendingRestoredSeekMs: Long = 0L
    private var lastSavedAtMs: Long = 0L
    private var wasOnline = networkMonitor.isOnline.value
    private var controllerFuture: ListenableFuture<MediaController>? = null

    init {
        restoreLastSession()
        observeOfflineAndConnectivity()
    }

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            // Durante Crossfade el reproductor principal cambia de estado/buffer al hacer el traspaso.
            if (isCrossfading) return
            _state.update { it.copy(isPlaying = isPlaying) }
            lockManager?.setLocksActive(isPlaying)
            if (!isPlaying) {
                cancelActiveCrossfade()
                persistCurrentSession()
            }
            OsmaWidgetProvider.updateWidgets(appContext, _state.value)
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            when (playbackState) {
                Player.STATE_BUFFERING -> if (!isCrossfading) _state.update { it.copy(isBuffering = true) }
                Player.STATE_READY -> {
                    failoverAttempts = 0
                    val durationMs = player?.duration?.takeIf { it > 0L } ?: _state.value.durationMs
                    _state.update { it.copy(isBuffering = false, durationMs = durationMs) }
                }
                Player.STATE_ENDED -> if (!isCrossfading) handleTrackEnded()
                Player.STATE_IDLE -> if (!isCrossfading) _state.update { it.copy(isBuffering = false) }
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            if (reason != Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) return
            val nextId = mediaItem?.mediaId ?: return
            val snapshotQueue = _state.value.queue
            if (
                nextId == queuedGaplessTrackId &&
                queuedGaplessIndex in snapshotQueue.indices &&
                snapshotQueue[queuedGaplessIndex].id == nextId
            ) {
                val previousIndex = _state.value.currentIndex
                val transitionedStream = queuedGaplessStream
                val newIndex = queuedGaplessIndex
                queuedGaplessTrackId = null
                queuedGaplessIndex = -1
                queuedGaplessStream = null
                prefetchedTrackId = null
                failoverAttempts = 0
                recordPlayedIndex(previousIndex, newIndex)
                // Eliminar items previos para que currentMediaItemIndex regrese a 0 (count = 1).
                val exo = player
                if (exo != null && exo.currentMediaItemIndex > 0) {
                    exo.removeMediaItems(0, exo.currentMediaItemIndex)
                }
                equalizerController.applyTrackLoudness(transitionedStream?.loudnessDb)
                _state.update {
                    it.copy(
                        currentIndex = newIndex,
                        positionMs = 0L,
                        durationMs = transitionedStream?.durationMs?.takeIf { ms -> ms > 0L }
                            ?: ((it.queue.getOrNull(newIndex)?.durationSeconds ?: 0) * 1000L),
                        activeStream = transitionedStream ?: it.activeStream,
                        abLoopStartMs = null,
                        abLoopEndMs = null
                    )
                }
                _state.value.currentTrack?.id?.let(::applyAudioMemoryForTrack)
                player?.volume = 1f
                persistCurrentSession()
                OsmaWidgetProvider.updateWidgets(appContext, _state.value)
                scheduleNeighborWarmup(newIndex)
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            handlePlayerError(error)
        }

        override fun onVideoSizeChanged(videoSize: VideoSize) {
            if (videoSize.width > 0 && videoSize.height > 0) {
                val ratio = (videoSize.width.toFloat() * videoSize.pixelWidthHeightRatio) / videoSize.height.toFloat()
                if (ratio.isFinite() && ratio in 0.4f..3.0f) {
                    _state.update { it.copy(videoAspectRatio = ratio, activeVideoHeight = videoSize.height) }
                }
            }
        }

        override fun onRenderedFirstFrame() {
            firstVideoFrameRendered = true
        }

        override fun onTracksChanged(tracks: Tracks) {
            if (!_state.value.isVideoPlayback) return
            val foundCodecs = linkedSetOf<String>()
            var activeCodec: String? = null
            var activeHeight = 0
            val discoveredAudio = mutableListOf<VideoAudioTrackOption>()
            var activeAudioId: String? = null

            for (group in tracks.groups) {
                when (group.type) {
                    C.TRACK_TYPE_VIDEO -> {
                        for (i in 0 until group.length) {
                            val format = group.getTrackFormat(i)
                            val label = codecLabelForFormat(format.sampleMimeType, format.codecs)
                            if (label != null) foundCodecs.add(label)
                            if (group.isTrackSelected(i)) {
                                if (label != null) activeCodec = label
                                if (format.height > 0) activeHeight = format.height
                            }
                        }
                    }
                    C.TRACK_TYPE_AUDIO -> {
                        for (i in 0 until group.length) {
                            val format = group.getTrackFormat(i)
                            val lang = format.language?.takeIf { it.isNotBlank() && it != "und" } ?: continue
                            val id = format.id?.takeIf { it.isNotBlank() } ?: lang
                            val display = format.label?.takeIf { it.isNotBlank() } ?: lang.uppercase()
                            val isDefault = (format.selectionFlags and C.SELECTION_FLAG_DEFAULT) != 0
                            if (discoveredAudio.none { it.id == id }) {
                                discoveredAudio.add(
                                    VideoAudioTrackOption(
                                        id = id,
                                        displayName = display,
                                        languageCode = lang,
                                        isOriginal = isDefault,
                                        isDefault = isDefault
                                    )
                                )
                            }
                            if (group.isTrackSelected(i)) activeAudioId = id
                        }
                    }
                }
            }

            _state.update { current ->
                current.copy(
                    activeVideoCodec = activeCodec ?: current.activeVideoCodec,
                    activeVideoHeight = activeHeight.takeIf { it > 0 } ?: current.activeVideoHeight,
                    availableVideoCodecs = if (foundCodecs.isNotEmpty()) foundCodecs.toList() else current.availableVideoCodecs,
                    videoAudioTracks = if (current.videoAudioTracks.size <= 1 && discoveredAudio.size > 1) {
                        discoveredAudio
                    } else {
                        current.videoAudioTracks
                    },
                    selectedVideoAudioTrackId = current.selectedVideoAudioTrackId ?: activeAudioId
                )
            }
        }
    }

    fun attachService(
        exoPlayer: ExoPlayer,
        crossfadeExoPlayer: ExoPlayer,
        audioAttributes: AudioAttributes,
        sourceFactory: AdaptiveMediaSourceFactory,
        videoMediaSourceFactory: AdaptiveMediaSourceFactory,
        primaryTrackSelector: DefaultTrackSelector,
        secondaryTrackSelector: DefaultTrackSelector,
        playbackLockManager: PlaybackLockManager,
        onActivePlayerChanged: (ExoPlayer, ExoPlayer) -> Unit
    ) {
        player = exoPlayer
        auxPlayer = crossfadeExoPlayer
        musicAudioAttributes = audioAttributes
        this.onActivePlayerChanged = onActivePlayerChanged
        mediaSourceFactory = sourceFactory
        videoSourceFactory = videoMediaSourceFactory
        trackSelector = primaryTrackSelector
        auxTrackSelector = secondaryTrackSelector
        boundVideoPlayer = null
        boundVideoTextureView = null
        boundSurfaceTexture = null
        lockManager = playbackLockManager
        if (_state.value.isVideoPlayback && isAppInForeground) {
            attachVideoTextureView(activeVideoTextureView)
        }
        applyAudioTuningToPlayer(exoPlayer)
        exoPlayer.addListener(playerListener)
        startPositionPolling()
        if (pendingAutoPlay) {
            pendingAutoPlay = false
            val activeIndex = _state.value.currentIndex
            if (activeIndex >= 0) {
                val seekMs = pendingRestoredSeekMs
                pendingRestoredSeekMs = 0L
                playAtIndex(activeIndex, resumePositionMs = seekMs, forceRefresh = false)
            }
        }
    }

    fun playDeepLinkTrack(videoId: String, titleHint: String?, artistHint: String?) {
        val cleanId = videoId.trim()
        if (cleanId.isEmpty()) return
        val placeholder = Track(
            id = cleanId,
            title = titleHint?.takeIf { it.isNotBlank() } ?: "Cargando canción…",
            artists = listOf(EntityReference(artistHint?.takeIf { it.isNotBlank() } ?: "YouTube Music", null)),
            album = null,
            durationSeconds = null,
            thumbnails = emptyList(),
            isExplicit = false
        )
        _openNowPlayingEvent.value = System.currentTimeMillis()
        playTrackWithRadio(placeholder)
        scope.launch {
            runCatching { repository.getRadioQueue(cleanId) }
                .onSuccess { related ->
                    val resolved = related.firstOrNull { it.id == cleanId } ?: return@onSuccess
                    _state.update { current ->
                        val updatedQueue = current.queue.map { if (it.id == cleanId) resolved else it }
                        current.copy(queue = updatedQueue)
                    }
                    persistCurrentSession()
                    OsmaWidgetProvider.updateWidgets(appContext, _state.value)
                }
        }
    }

    fun detachService() {
        persistCurrentSession()
        cancelActiveCrossfade()
        pollJob?.cancel()
        resolveJob?.cancel()
        neighborWarmupJob?.cancel()
        prefetchJob?.cancel()
        radioJob?.cancel()
        microFadeJob?.cancel()
        autoplayJob?.cancel()
        smartShuffleJob?.cancel()
        subtitleJob?.cancel()
        player?.removeListener(playerListener)
        player = null
        auxPlayer = null
        onActivePlayerChanged = null
        musicAudioAttributes = null
        mediaSourceFactory = null
        videoSourceFactory = null
        trackSelector = null
        auxTrackSelector = null
        boundVideoPlayer = null
        boundVideoTextureView = null
        boundSurfaceTexture = null
        lockManager = null
    }

    fun playYoutubeVideo(video: YoutubeVideo, queue: List<YoutubeVideo> = emptyList(), resumePositionMs: Long = 0L) {
        ensureServiceStarted()
        radioJob?.cancel()
        cancelActiveCrossfade()
        clearQueuedGapless()
        neighborWarmupJob?.cancel()
        unshuffledQueue = emptyList()
        playedIndexHistory.clear()
        pendingRestoredSeekMs = 0L

        val mergedVideos = if (queue.isNotEmpty() && queue.any { it.id == video.id }) {
            queue
        } else {
            listOf(video) + queue.filterNot { it.id == video.id }
        }
        videoQueueItems = mergedVideos
        val tracks = mergedVideos.map { it.toTrack() }
        val startIndex = mergedVideos.indexOfFirst { it.id == video.id }.coerceAtLeast(0)

        _state.update {
            it.copy(
                queue = tracks,
                currentIndex = startIndex,
                positionMs = resumePositionMs.coerceAtLeast(0L),
                durationMs = (video.durationSeconds ?: 0) * 1000L,
                isVideoPlayback = true,
                videoAspectRatio = 16f / 9f,
                isResolving = true,
                isBuffering = true,
                errorMessage = null,
                abLoopStartMs = null,
                abLoopEndMs = null
            )
        }
        updateVideoTrackEnabled(true)
        playVideoAtIndex(startIndex, resumePositionMs.coerceAtLeast(0L))
    }

    private fun playVideoAtIndex(
        index: Int,
        resumePositionMs: Long = 0L,
        preferredAudioTrackIdOverride: String? = null,
        codecOverride: VideoCodecPreference? = null,
        keepCaptions: Boolean = false
    ) {
        val video = videoQueueItems.getOrNull(index) ?: return
        val exo = player ?: return
        val vFactory = videoSourceFactory ?: return
        val requestToken = ++activeRequestToken
        resolveJob?.cancel()
        firstVideoFrameRendered = false
        videoSurfaceRecoveryTried = false
        if (!keepCaptions) {
            subtitleJob?.cancel()
            videoCodecFallbackAttempted = false
        }
        _positionMs.value = resumePositionMs
        _bufferedFraction.value = 0f
        _state.update {
            it.copy(
                currentIndex = index,
                positionMs = resumePositionMs,
                durationMs = (video.durationSeconds ?: 0) * 1000L,
                isVideoPlayback = true,
                isResolving = true,
                isBuffering = true,
                errorMessage = null,
                selectedCaptionLanguage = if (keepCaptions) it.selectedCaptionLanguage else null,
                activeSubtitles = if (keepCaptions) it.activeSubtitles else emptyList()
            )
        }
        lockManager?.setLocksActive(true)
        resolveJob = scope.launch {
            try {
                val maxHeight = sessionStore.getVideoQuality().maxHeight
                val codecPref = codecOverride ?: sessionStore.getVideoCodecPreference()
                val vStream = repository.resolveVideoStreamWithOptions(
                    videoId = video.id,
                    maxHeight = maxHeight,
                    codec = codecPref,
                    preferredAudioTrackId = preferredAudioTrackIdOverride
                )
                if (!isActive || requestToken != activeRequestToken) return@launch
                applyVideoStreamToPlayer(exo, vFactory, video.toTrack(), vStream, maxHeight, resumePositionMs)
                if (videoQueueItems.size <= 1) {
                    launch {
                        val related = runCatching { repository.getYoutubeRelated(video.id) }.getOrDefault(emptyList())
                        if (related.isNotEmpty() && _state.value.isVideoPlayback && _state.value.currentTrack?.id == video.id) {
                            videoQueueItems = listOf(video) + related.filterNot { it.id == video.id }
                            _state.update { current ->
                                current.copy(queue = videoQueueItems.map { it.toTrack() })
                            }
                        }
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                if (requestToken != activeRequestToken) return@launch
                _state.update {
                    it.copy(
                        isResolving = false,
                        isBuffering = false,
                        errorMessage = error.message ?: "No se pudo reproducir el video"
                    )
                }
            }
        }
    }

    private fun applyVideoStreamToPlayer(
        exo: ExoPlayer,
        factory: AdaptiveMediaSourceFactory,
        track: Track,
        vStream: VideoStreamInfo,
        maxHeight: Int,
        resumePositionMs: Long = 0L
    ) {
        val streamInfo = vStream.toStreamInfo(
            if (vStream.isHls) StreamSourceType.VISION_OS_HLS else StreamSourceType.VISION_OS_PROGRESSIVE
        )
        headerRegistry.register(streamInfo)
        val metadata = MediaMetadata.Builder()
            .setTitle(track.title)
            .setArtist(track.artistDisplay)
            .setArtworkUri(track.highResArtworkUrl?.let(android.net.Uri::parse))
            .build()
        val videoItem = MediaItem.Builder()
            .setMediaId(track.id)
            .setUri(vStream.url)
            .setMimeType(if (vStream.isHls) "application/x-mpegURL" else vStream.mimeType)
            .setMediaMetadata(metadata)
            .build()
        val audioItem = vStream.audioUrl?.let { audioUrl ->
            val audioMime = if (audioUrl.contains("mime=audio%2Fwebm", ignoreCase = true) ||
                audioUrl.contains("mime=audio/webm", ignoreCase = true)
            ) "audio/webm" else "audio/mp4"
            headerRegistry.register(streamInfo.copy(url = audioUrl, isHls = false, mimeType = audioMime))
            MediaItem.Builder()
                .setMediaId("${track.id}_aud")
                .setUri(audioUrl)
                .setMimeType(audioMime)
                .build()
        }
        val mediaSource = factory.createVideo(videoItem, audioItem, vStream.isHls)
        val preferredAudioLang = _state.value.selectedVideoAudioTrackId?.let { id ->
            vStream.audioTracks.firstOrNull { it.id == id }?.languageCode ?: id.substringBefore('.')
        }
        applyVideoTrackSelectorParams(
            maxHeight = maxHeight,
            codec = sessionStore.getVideoCodecPreference(),
            preferredAudioLanguage = preferredAudioLang
        )
        updateVideoTrackEnabled(isAppInForeground)
        firstVideoFrameRendered = false
        videoSurfaceRecoveryTried = false
        if (isAppInForeground) {
            activeVideoTextureView?.let { tv ->
                val currentSurface = tv.surfaceTexture
                if (boundVideoTextureView !== tv || boundVideoPlayer !== exo || currentSurface == null || currentSurface !== boundSurfaceTexture) {
                    exo.setVideoTextureView(tv)
                    boundVideoTextureView = tv
                    boundVideoPlayer = exo
                    boundSurfaceTexture = currentSurface
                }
            }
        }
        equalizerController.applyTrackLoudness(vStream.loudnessDb)
        applyAudioTuningToPlayer(exo)
        exo.volume = 1f
        exo.setMediaSource(mediaSource, resumePositionMs.coerceAtLeast(0L))
        exo.prepare()
        exo.play()
        _state.update {
            it.copy(
                isResolving = false,
                isVideoPlayback = true,
                activeStream = streamInfo,
                durationMs = vStream.durationMs.takeIf { ms -> ms > 0L } ?: it.durationMs,
                errorMessage = null,
                activeVideoCodec = vStream.videoCodec,
                activeVideoHeight = vStream.height.takeIf { h -> h > 0 } ?: it.activeVideoHeight,
                availableVideoCodecs = vStream.availableCodecs,
                videoAudioTracks = vStream.audioTracks,
                selectedVideoAudioTrackId = vStream.selectedAudioTrackId,
                videoCaptionTracks = vStream.captionTracks
            )
        }
        repository.recordHistory(track)
        OsmaWidgetProvider.updateWidgets(appContext, _state.value)
    }

    fun setVideoCodecPreference(codec: VideoCodecPreference) {
        sessionStore.setVideoCodecPreference(codec)
        _state.update { it.copy(videoCodecPreference = codec) }
        val snapshot = _state.value
        if (!snapshot.isVideoPlayback) return
        if (snapshot.activeStream?.isHls == true) {
            val lang = snapshot.selectedVideoAudioTrackId?.let { id ->
                snapshot.videoAudioTracks.firstOrNull { it.id == id }?.languageCode ?: id.substringBefore('.')
            }
            applyVideoTrackSelectorParams(sessionStore.getVideoQuality().maxHeight, codec, lang)
        } else if (snapshot.currentIndex in videoQueueItems.indices) {
            playVideoAtIndex(
                index = snapshot.currentIndex,
                resumePositionMs = _positionMs.value.coerceAtLeast(0L),
                preferredAudioTrackIdOverride = snapshot.selectedVideoAudioTrackId,
                codecOverride = codec,
                keepCaptions = true
            )
        }
    }

    fun selectVideoAudioTrack(trackId: String?) {
        val snapshot = _state.value
        if (!snapshot.isVideoPlayback || snapshot.currentIndex !in videoQueueItems.indices) return
        _state.update { it.copy(selectedVideoAudioTrackId = trackId) }
        if (snapshot.activeStream?.isHls == true) {
            val lang = trackId?.let { id ->
                snapshot.videoAudioTracks.firstOrNull { it.id == id }?.languageCode ?: id.substringBefore('.')
            }
            applyVideoTrackSelectorParams(sessionStore.getVideoQuality().maxHeight, snapshot.videoCodecPreference, lang)
        } else {
            playVideoAtIndex(
                index = snapshot.currentIndex,
                resumePositionMs = _positionMs.value.coerceAtLeast(0L),
                preferredAudioTrackIdOverride = trackId,
                keepCaptions = true
            )
        }
    }

    fun selectVideoCaptionTrack(caption: VideoCaptionTrack?) {
        subtitleJob?.cancel()
        if (caption == null) {
            _state.update { it.copy(selectedCaptionLanguage = null, activeSubtitles = emptyList()) }
            return
        }
        _state.update { it.copy(selectedCaptionLanguage = caption.languageCode) }
        subtitleJob = scope.launch {
            val cues = repository.fetchVideoSubtitles(caption.baseUrl)
            if (_state.value.selectedCaptionLanguage == caption.languageCode) {
                _state.update { it.copy(activeSubtitles = cues) }
            }
        }
    }

    fun setVideoLoopEnabled(enabled: Boolean) {
        _state.update { it.copy(videoLoopEnabled = enabled) }
    }

    fun attachVideoTextureView(textureView: TextureView?) {
        activeVideoTextureView = textureView
        val exo = player ?: return
        if (textureView == null) {
            exo.clearVideoSurface()
            boundVideoTextureView = null
            boundVideoPlayer = null
            boundSurfaceTexture = null
        } else if (_state.value.isVideoPlayback && isAppInForeground) {
            val currentSurface = textureView.surfaceTexture
            if (boundVideoTextureView === textureView && boundVideoPlayer === exo && currentSurface != null && currentSurface === boundSurfaceTexture) {
                return
            }
            exo.setVideoTextureView(textureView)
            boundVideoTextureView = textureView
            boundVideoPlayer = exo
            boundSurfaceTexture = currentSurface
        }
    }

    fun setVideoMaxHeight(maxHeight: Int) {
        val snapshot = _state.value
        val lang = snapshot.selectedVideoAudioTrackId?.let { id ->
            snapshot.videoAudioTracks.firstOrNull { it.id == id }?.languageCode ?: id.substringBefore('.')
        }
        applyVideoTrackSelectorParams(maxHeight, snapshot.videoCodecPreference, lang)
    }

    private fun applyVideoTrackSelectorParams(
        maxHeight: Int,
        codec: VideoCodecPreference,
        preferredAudioLanguage: String?
    ) {
        val selector = trackSelector ?: return
        val builder = selector.buildUponParameters()
        if (maxHeight > 0) {
            builder.setMaxVideoSize(Int.MAX_VALUE, maxHeight)
        } else {
            builder.clearVideoSizeConstraints()
        }
        val mimePrefs = when (codec) {
            VideoCodecPreference.AUTO -> emptyArray()
            VideoCodecPreference.AV1 -> arrayOf(MimeTypes.VIDEO_AV1, MimeTypes.VIDEO_VP9, MimeTypes.VIDEO_H264)
            VideoCodecPreference.VP9 -> arrayOf(MimeTypes.VIDEO_VP9, MimeTypes.VIDEO_H264, MimeTypes.VIDEO_AV1)
            VideoCodecPreference.AVC -> arrayOf(MimeTypes.VIDEO_H264, MimeTypes.VIDEO_VP9, MimeTypes.VIDEO_AV1)
        }
        builder.setPreferredVideoMimeTypes(*mimePrefs)
        if (!preferredAudioLanguage.isNullOrBlank()) {
            builder.setPreferredAudioLanguage(preferredAudioLanguage)
        } else {
            builder.setPreferredAudioLanguages()
        }
        selector.setParameters(builder)
    }

    private fun codecLabelForFormat(mimeType: String?, codecs: String?): String? {
        val combined = "${mimeType.orEmpty()} ${codecs.orEmpty()}".lowercase()
        return when {
            "av01" in combined || "av1" in combined -> "AV1"
            "vp9" in combined || "vp09" in combined -> "VP9"
            "avc1" in combined || "avc" in combined || "h264" in combined -> "H.264"
            "hvc1" in combined || "hev1" in combined || "hevc" in combined -> "HEVC"
            else -> null
        }
    }

    fun setAppInForeground(inForeground: Boolean) {
        isAppInForeground = inForeground
        if (_state.value.isVideoPlayback) {
            updateVideoTrackEnabled(inForeground)
            val exo = player ?: return
            if (inForeground) {
                attachVideoTextureView(activeVideoTextureView)
            } else {
                // Desacoplar la superficie y pausar pista de video para ahorrar datos/batería.
                exo.clearVideoSurface()
                boundVideoTextureView = null
                boundVideoPlayer = null
                boundSurfaceTexture = null
            }
        }
    }

    private fun updateVideoTrackEnabled(enabled: Boolean) {
        val selector = trackSelector ?: return
        selector.setParameters(
            selector.buildUponParameters().setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, !enabled)
        )
    }

    private fun exitVideoModeIfActive() {
        if (!_state.value.isVideoPlayback) return
        subtitleJob?.cancel()
        videoQueueItems = emptyList()
        player?.clearVideoSurface()
        boundVideoTextureView = null
        boundVideoPlayer = null
        boundSurfaceTexture = null
        trackSelector?.let { selector ->
            selector.setParameters(
                selector.buildUponParameters()
                    .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, true)
                    .setPreferredVideoMimeTypes()
                    .setPreferredAudioLanguages()
                    .clearVideoSizeConstraints()
            )
        }
        _state.update {
            it.copy(
                isVideoPlayback = false,
                selectedCaptionLanguage = null,
                activeSubtitles = emptyList()
            )
        }
    }

    fun playTrackWithRadio(track: Track) {
        ensureServiceStarted()
        exitVideoModeIfActive()
        radioJob?.cancel()
        autoplayJob?.cancel()
        smartShuffleJob?.cancel()
        prefetchJob?.cancel()
        neighborWarmupJob?.cancel()
        clearQueuedGapless()
        lastSmartShuffleSeedId = null
        lastAutoplaySeedId = null
        unshuffledQueue = emptyList()
        playedIndexHistory.clear()
        pendingRestoredSeekMs = 0L
        _state.update {
            it.copy(
                queue = listOf(track),
                currentIndex = 0,
                positionMs = 0L,
                durationMs = (track.durationSeconds ?: 0) * 1000L,
                errorMessage = null
            )
        }
        playAtIndex(0, resumePositionMs = 0L, forceRefresh = false)
        if (!DeviceAudioScanner.isDeviceTrack(track.id)) {
            fetchRadioIntoQueue(track)
        }
    }

    fun startRadio(track: Track) {
        playTrackWithRadio(track)
    }

    fun startArtistRadio(radioPlaylistId: String?, fallbackTracks: List<Track>) {
        if (!radioPlaylistId.isNullOrBlank()) {
            scope.launch {
                val radioTracks = runCatching { repository.getCollection(radioPlaylistId).tracks }
                    .getOrDefault(emptyList())
                if (radioTracks.isNotEmpty()) {
                    playCollection(radioTracks, 0, shuffle = false)
                } else {
                    launchArtistRadioFallback(fallbackTracks)
                }
            }
            return
        }
        launchArtistRadioFallback(fallbackTracks)
    }

    private fun launchArtistRadioFallback(fallbackTracks: List<Track>) {
        when {
            fallbackTracks.size > 1 -> playCollection(fallbackTracks, 0, shuffle = true)
            fallbackTracks.size == 1 -> startRadio(fallbackTracks.first())
        }
    }

    fun playCollection(tracks: List<Track>, startIndex: Int, shuffle: Boolean = false) {
        if (tracks.isEmpty()) return
        ensureServiceStarted()
        exitVideoModeIfActive()
        radioJob?.cancel()
        autoplayJob?.cancel()
        smartShuffleJob?.cancel()
        prefetchJob?.cancel()
        neighborWarmupJob?.cancel()
        clearQueuedGapless()
        lastSmartShuffleSeedId = null
        lastAutoplaySeedId = null
        playedIndexHistory.clear()
        pendingRestoredSeekMs = 0L
        val ordered = if (shuffle) {
            unshuffledQueue = tracks
            tracks.shuffled()
        } else {
            unshuffledQueue = emptyList()
            tracks
        }
        val safeIndex = if (shuffle) 0 else startIndex.coerceIn(0, ordered.lastIndex)
        _state.update {
            it.copy(
                queue = ordered,
                currentIndex = safeIndex,
                shuffleEnabled = shuffle,
                errorMessage = null
            )
        }
        playAtIndex(safeIndex, resumePositionMs = 0L, forceRefresh = false)
    }

    fun playNext(track: Track) {
        clearQueuedGapless()
        _state.update { current ->
            if (current.queue.isEmpty()) {
                current.copy(queue = listOf(track), currentIndex = 0)
            } else {
                val mutable = current.queue.toMutableList()
                val insertAt = (current.currentIndex + 1).coerceIn(0, mutable.size)
                mutable.add(insertAt, track)
                current.copy(queue = mutable)
            }
        }
        if (_state.value.queue.size == 1) {
            ensureServiceStarted()
            playAtIndex(0, resumePositionMs = 0L, forceRefresh = false)
        } else {
            persistCurrentSession()
            scheduleNeighborWarmup(_state.value.currentIndex)
        }
    }

    fun addToQueue(track: Track) {
        val wasEmpty = _state.value.queue.isEmpty()
        _state.update { current -> current.copy(queue = current.queue + track) }
        if (wasEmpty) {
            ensureServiceStarted()
            playAtIndex(0, resumePositionMs = 0L, forceRefresh = false)
        } else {
            persistCurrentSession()
        }
    }

    fun addTracksToQueue(tracks: List<Track>) {
        if (tracks.isEmpty()) return
        val wasEmpty = _state.value.queue.isEmpty()
        _state.update { current -> current.copy(queue = current.queue + tracks) }
        if (wasEmpty) {
            ensureServiceStarted()
            playAtIndex(0, resumePositionMs = 0L, forceRefresh = false)
        } else {
            persistCurrentSession()
        }
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        if (fromIndex == toIndex) return
        clearQueuedGapless()
        _state.update { current ->
            if (fromIndex !in current.queue.indices || toIndex !in current.queue.indices) return@update current
            val mutable = current.queue.toMutableList()
            val moved = mutable.removeAt(fromIndex)
            mutable.add(toIndex, moved)
            val newCurrentIndex = when (current.currentIndex) {
                fromIndex -> toIndex
                in (fromIndex + 1)..toIndex -> current.currentIndex - 1
                in toIndex until fromIndex -> current.currentIndex + 1
                else -> current.currentIndex
            }
            current.copy(queue = mutable, currentIndex = newCurrentIndex)
        }
        persistCurrentSession()
    }

    fun clearUpcomingQueue() {
        clearQueuedGapless()
        _state.update { current ->
            val active = current.currentTrack ?: return@update current.copy(queue = emptyList(), currentIndex = -1)
            current.copy(queue = listOf(active), currentIndex = 0)
        }
        persistCurrentSession()
    }

    fun togglePlayPause() {
        val exo = player ?: run {
            if (_state.value.currentIndex >= 0) {
                pendingAutoPlay = true
                ensureServiceStarted()
            }
            return
        }
        microFadeJob?.cancel()
        if (isCrossfading) {
            cancelActiveCrossfade()
            exo.pause()
        } else if (exo.isPlaying) {
            // Micro-fade de 120 ms para evitar "clic" seco al pausar.
            microFadeJob = scope.launch {
                val startVol = exo.volume.coerceIn(0f, 1f)
                for (step in 1..6) {
                    exo.volume = startVol * (1f - step / 6f)
                    delay(20L)
                }
                exo.pause()
                exo.volume = 1f
            }
        } else if (exo.mediaItemCount == 0 && _state.value.currentIndex >= 0) {
            val seekMs = pendingRestoredSeekMs
            pendingRestoredSeekMs = 0L
            playAtIndex(_state.value.currentIndex, resumePositionMs = seekMs, forceRefresh = false)
        } else {
            exo.volume = 0f
            exo.play()
            microFadeJob = scope.launch {
                for (step in 1..6) {
                    exo.volume = step / 6f
                    delay(20L)
                }
                exo.volume = 1f
            }
        }
    }

    fun resumeIfPaused() {
        val exo = player ?: return
        if (!exo.isPlaying && exo.mediaItemCount > 0 && _state.value.currentTrack != null) {
            exo.play()
        }
    }

    fun seekTo(positionMs: Long) {
        cancelActiveCrossfade()
        val target = positionMs.coerceAtLeast(0L)
        pendingRestoredSeekMs = target
        _positionMs.value = target
        player?.seekTo(target)
        _state.update { it.copy(positionMs = target) }
    }

    fun skipNext() {
        val snapshot = _state.value
        val nextIndex = computeNextIndex(snapshot) ?: return
        recordPlayedIndex(snapshot.currentIndex, nextIndex)
        failoverAttempts = 0
        pendingRestoredSeekMs = 0L
        if (snapshot.isVideoPlayback && nextIndex in videoQueueItems.indices) {
            playVideoAtIndex(nextIndex)
        } else {
            playAtIndex(nextIndex, resumePositionMs = 0L, forceRefresh = false)
        }
    }

    fun skipPrevious() {
        val exo = player
        if (exo != null && exo.currentPosition > PlaybackConstants.PREVIOUS_RESTART_THRESHOLD_MS) {
            seekTo(0L)
            return
        }
        val snapshot = _state.value
        if (snapshot.queue.isEmpty()) return
        val prevIndex = popPreviousIndex(snapshot)
        failoverAttempts = 0
        pendingRestoredSeekMs = 0L
        if (snapshot.isVideoPlayback && prevIndex in videoQueueItems.indices) {
            playVideoAtIndex(prevIndex)
        } else {
            playAtIndex(prevIndex, resumePositionMs = 0L, forceRefresh = false)
        }
    }

    fun playQueueIndex(index: Int) {
        val snapshot = _state.value
        if (index !in snapshot.queue.indices) return
        recordPlayedIndex(snapshot.currentIndex, index)
        failoverAttempts = 0
        pendingRestoredSeekMs = 0L
        if (snapshot.isVideoPlayback && index in videoQueueItems.indices) {
            playVideoAtIndex(index)
        } else {
            playAtIndex(index, resumePositionMs = 0L, forceRefresh = false)
        }
    }

    private fun recordPlayedIndex(fromIndex: Int, toIndex: Int) {
        if (fromIndex < 0 || fromIndex == toIndex) return
        if (playedIndexHistory.size >= MAX_PLAYED_HISTORY) {
            playedIndexHistory.removeFirst()
        }
        playedIndexHistory.addLast(fromIndex)
    }

    private fun popPreviousIndex(snapshot: PlaybackState): Int {
        while (playedIndexHistory.isNotEmpty()) {
            val candidate = playedIndexHistory.removeLast()
            if (candidate in snapshot.queue.indices && candidate != snapshot.currentIndex) {
                return candidate
            }
        }
        return if (snapshot.currentIndex > 0) snapshot.currentIndex - 1 else snapshot.queue.lastIndex
    }

    fun removeFromQueue(index: Int) {
        clearQueuedGapless()
        _state.update { current ->
            if (index !in current.queue.indices || index == current.currentIndex) return@update current
            val mutable = current.queue.toMutableList()
            mutable.removeAt(index)
            val updatedIndex = if (index < current.currentIndex) current.currentIndex - 1 else current.currentIndex
            current.copy(queue = mutable, currentIndex = updatedIndex)
        }
        persistCurrentSession()
    }

    fun toggleShuffle() {
        clearQueuedGapless()
        _state.update { current ->
            if (!current.shuffleEnabled) {
                unshuffledQueue = current.queue
                val shuffledQueue = QueueOrderHelper.shuffleUpcoming(current.queue, current.currentIndex)
                current.copy(queue = shuffledQueue, shuffleEnabled = true)
            } else {
                val restored = if (unshuffledQueue.isNotEmpty()) {
                    QueueOrderHelper.restoreOriginalOrderForTrack(unshuffledQueue, current.currentTrack)
                } else {
                    current.queue to current.currentIndex
                }
                unshuffledQueue = emptyList()
                playedIndexHistory.clear()
                current.copy(queue = restored.first, currentIndex = restored.second, shuffleEnabled = false)
            }
        }
        persistCurrentSession()
        scheduleNeighborWarmup(_state.value.currentIndex)
    }

    fun cycleRepeatMode() {
        clearQueuedGapless()
        _state.update { current ->
            val next = when (current.repeatMode) {
                RepeatModeState.OFF -> RepeatModeState.ALL
                RepeatModeState.ALL -> RepeatModeState.ONE
                RepeatModeState.ONE -> RepeatModeState.OFF
            }
            current.copy(repeatMode = next)
        }
    }

    fun setPlaybackSpeed(speed: Float) {
        val safe = speed.coerceIn(0.5f, 2f)
        _state.update { it.copy(playbackSpeed = safe) }
        if (_state.value.hasTrackAudioMemory) {
            saveCurrentTrackAudioMemory()
        } else {
            sessionStore.setPlaybackSpeed(safe)
        }
        player?.let { applyAudioTuningToPlayer(it) }
    }

    fun setPlaybackPitch(pitch: Float) {
        val safe = pitch.coerceIn(0.5f, 2f)
        _state.update { it.copy(playbackPitch = safe) }
        if (_state.value.hasTrackAudioMemory) {
            saveCurrentTrackAudioMemory()
        } else {
            sessionStore.setPlaybackPitch(safe)
        }
        player?.let { applyAudioTuningToPlayer(it) }
    }

    fun setSkipSilence(enabled: Boolean) {
        _state.update { it.copy(skipSilenceEnabled = enabled) }
        if (_state.value.hasTrackAudioMemory) {
            saveCurrentTrackAudioMemory()
        } else {
            sessionStore.setSkipSilenceEnabled(enabled)
        }
        player?.skipSilenceEnabled = enabled
    }

    fun setSmartShuffleEnabled(enabled: Boolean) {
        sessionStore.setSmartShuffleEnabled(enabled)
        _state.update {
            it.copy(
                smartShuffleEnabled = enabled,
                shuffleEnabled = if (enabled) true else it.shuffleEnabled
            )
        }
        if (enabled) {
            maybeInterleaveSmartShuffle(_state.value, force = true)
        } else {
            smartShuffleJob?.cancel()
        }
    }

    fun setAbLoopStart() {
        val currentMs = _positionMs.value.coerceAtLeast(0L)
        _state.update { current ->
            val validEnd = current.abLoopEndMs?.takeIf { it > currentMs + 500L }
            current.copy(abLoopStartMs = currentMs, abLoopEndMs = validEnd)
        }
        if (_state.value.abLoopEndMs != null) clearQueuedGapless()
    }

    fun setAbLoopEnd() {
        val currentMs = _positionMs.value.coerceAtLeast(0L)
        _state.update { current ->
            val start = current.abLoopStartMs ?: 0L
            if (currentMs <= start + 500L) return@update current
            current.copy(abLoopStartMs = start, abLoopEndMs = currentMs)
        }
        clearQueuedGapless()
    }

    fun clearAbLoop() {
        _state.update { it.copy(abLoopStartMs = null, abLoopEndMs = null) }
    }

    fun setRememberAudioForCurrentTrack(remember: Boolean) {
        val track = _state.value.currentTrack ?: return
        if (remember) {
            _state.update { it.copy(hasTrackAudioMemory = true) }
            saveCurrentTrackAudioMemory()
        } else {
            sessionStore.removeTrackAudioMemory(track.id)
            equalizerController.clearTrackAudioOverride()
            val defaultSpeed = sessionStore.getPlaybackSpeed()
            val defaultPitch = sessionStore.getPlaybackPitch()
            val defaultSkip = sessionStore.isSkipSilenceEnabled()
            _state.update {
                it.copy(
                    hasTrackAudioMemory = false,
                    playbackSpeed = defaultSpeed,
                    playbackPitch = defaultPitch,
                    skipSilenceEnabled = defaultSkip
                )
            }
            player?.let { applyAudioTuningToPlayer(it) }
        }
    }

    private fun saveCurrentTrackAudioMemory() {
        val snapshot = _state.value
        val track = snapshot.currentTrack ?: return
        val eqState = equalizerController.state.value
        sessionStore.saveTrackAudioMemory(
            track.id,
            TrackAudioMemory(
                speed = snapshot.playbackSpeed,
                pitch = snapshot.playbackPitch,
                skipSilence = snapshot.skipSilenceEnabled,
                balance = eqState.balance,
                monoEnabled = eqState.monoEnabled,
                crossfeedPercent = eqState.crossfeedPercent
            )
        )
    }

    private fun applyAudioMemoryForTrack(trackId: String) {
        val memory = sessionStore.getTrackAudioMemory(trackId)
        if (memory != null) {
            equalizerController.applyTrackAudioOverride(memory.balance, memory.monoEnabled, memory.crossfeedPercent)
            _state.update {
                it.copy(
                    hasTrackAudioMemory = true,
                    playbackSpeed = memory.speed,
                    playbackPitch = memory.pitch,
                    skipSilenceEnabled = memory.skipSilence
                )
            }
        } else {
            equalizerController.clearTrackAudioOverride()
            _state.update {
                it.copy(
                    hasTrackAudioMemory = false,
                    playbackSpeed = sessionStore.getPlaybackSpeed(),
                    playbackPitch = sessionStore.getPlaybackPitch(),
                    skipSilenceEnabled = sessionStore.isSkipSilenceEnabled()
                )
            }
        }
        player?.let { applyAudioTuningToPlayer(it) }
    }

    fun setCrossfadeSeconds(seconds: Int) {
        val safe = seconds.coerceIn(0, 8)
        sessionStore.setCrossfadeSeconds(safe)
        _state.update { it.copy(crossfadeSeconds = safe) }
        if (safe > 0) {
            clearQueuedGapless()
        } else {
            cancelActiveCrossfade()
            player?.volume = 1f
        }
    }

    fun setVolumeNormalization(enabled: Boolean) {
        equalizerController.setVolumeNormalizationEnabled(enabled)
        _state.update { it.copy(volumeNormalizationEnabled = enabled) }
    }

    fun setAutoplayEnabled(enabled: Boolean) {
        sessionStore.setAutoplayEnabled(enabled)
        _state.update { it.copy(autoplayEnabled = enabled) }
    }

    fun resetAudioTuning() {
        setPlaybackSpeed(1f)
        setPlaybackPitch(1f)
        setSkipSilence(false)
        setCrossfadeSeconds(0)
        setVolumeNormalization(true)
    }

    fun dismissError() {
        _state.update { it.copy(errorMessage = null) }
    }

    fun release() {
        detachService()
        recoveryBannerJob?.cancel()
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        scope.cancel()
    }

    private fun restoreLastSession() {
        val saved = lastSessionStore.load() ?: return
        if (_state.value.queue.isNotEmpty()) return
        pendingRestoredSeekMs = saved.positionMs
        _positionMs.value = saved.positionMs
        val currentTrack = saved.queue.getOrNull(saved.currentIndex)
        _state.update {
            it.copy(
                queue = saved.queue,
                currentIndex = saved.currentIndex,
                positionMs = saved.positionMs,
                durationMs = (currentTrack?.durationSeconds ?: 0) * 1000L,
                isPlaying = false
            )
        }
        OsmaWidgetProvider.updateWidgets(appContext, _state.value)
    }

    private fun persistCurrentSession() {
        val snapshot = _state.value
        if (snapshot.queue.isEmpty() || snapshot.currentIndex !in snapshot.queue.indices) return
        lastSavedAtMs = System.currentTimeMillis()
        lastSessionStore.save(snapshot.queue, snapshot.currentIndex, _positionMs.value.coerceAtLeast(0L))
    }

    private fun applyAudioTuningToPlayer(exo: ExoPlayer) {
        val snapshot = _state.value
        exo.playbackParameters = PlaybackParameters(snapshot.playbackSpeed, snapshot.playbackPitch)
        exo.skipSilenceEnabled = snapshot.skipSilenceEnabled
    }

    private fun fetchRadioIntoQueue(track: Track) {
        radioJob = scope.launch {
            runCatching { repository.getRadioQueue(track.id) }
                .onSuccess { related ->
                    if (related.isNotEmpty()) {
                        var addedAny = false
                        _state.update { current ->
                            if (current.currentTrack?.id == track.id) {
                                val additions = QueueOrderHelper.filterNewUniqueTracks(current.queue, related)
                                if (additions.isEmpty()) return@update current
                                addedAny = true
                                current.copy(queue = current.queue + additions)
                            } else {
                                current
                            }
                        }
                        if (addedAny) {
                            persistCurrentSession()
                            scheduleNeighborWarmup(_state.value.currentIndex)
                        }
                    }
                }
                .onFailure { error ->
                    Log.w(PlaybackConstants.LOG_TAG, "No se pudo cargar la radio", error)
                }
        }
    }

    private fun observeOfflineAndConnectivity() {
        scope.launch {
            offlineStore.preloadedIds.collect { preloaded ->
                _state.update { current ->
                    val updated = current.copy(preloadedTrackIds = preloaded)
                    if (!networkMonitor.isOnline.value) updated.copy(connectivityBanner = buildOfflineBanner(updated)) else updated
                }
            }
        }
        scope.launch {
            offlineStore.downloadedTracks.collect { downloaded ->
                val ids = downloaded.map { it.track.id }.toSet()
                _state.update { current ->
                    val updated = current.copy(downloadedTrackIds = ids)
                    if (!networkMonitor.isOnline.value) updated.copy(connectivityBanner = buildOfflineBanner(updated)) else updated
                }
            }
        }
        scope.launch {
            networkMonitor.isOnline.collect { online ->
                if (!online) {
                    wasOnline = false
                    recoveryBannerJob?.cancel()
                    _state.update { it.copy(connectivityBanner = buildOfflineBanner(it)) }
                } else if (!wasOnline) {
                    wasOnline = true
                    repository.resetNetworkState()
                    val snapshot = _state.value
                    _state.update { it.copy(connectivityBanner = ConnectivityBannerState(isOnline = true, justRecovered = true)) }
                    // Reintento silencioso si la pista actual quedo con error al perder red.
                    if (snapshot.currentTrack != null && snapshot.errorMessage != null && !snapshot.isPlaying) {
                        playAtIndex(snapshot.currentIndex, resumePositionMs = _positionMs.value, forceRefresh = true)
                    }
                    recoveryBannerJob?.cancel()
                    recoveryBannerJob = scope.launch {
                        delay(PlaybackConstants.RECOVERY_BANNER_DURATION_MS)
                        _state.update {
                            if (it.connectivityBanner.isOnline) it.copy(connectivityBanner = ConnectivityBannerState(isOnline = true)) else it
                        }
                    }
                }
            }
        }
    }

    private fun buildOfflineBanner(snapshot: PlaybackState): ConnectivityBannerState {
        val availableIds = snapshot.preloadedTrackIds + snapshot.downloadedTrackIds
        val currentTrack = snapshot.currentTrack
        val currentStreamUrl = snapshot.activeStream?.url.orEmpty()
        val currentGuaranteed = currentTrack != null && (
            currentTrack.id in availableIds ||
                DeviceAudioScanner.isDeviceTrack(currentTrack.id) ||
                currentStreamUrl.startsWith("file://") ||
                currentStreamUrl.startsWith("content://")
            )
        val upcoming = if (snapshot.currentIndex >= 0) {
            snapshot.queue.drop(snapshot.currentIndex + 1)
                .filter { it.id in availableIds || DeviceAudioScanner.isDeviceTrack(it.id) }
                .map { it.title }
        } else {
            emptyList()
        }
        return ConnectivityBannerState(
            isOnline = false,
            justRecovered = false,
            currentTrackGuaranteed = currentGuaranteed,
            guaranteedUpcomingTitles = upcoming
        )
    }

    private fun ensureServiceStarted() {
        runCatching {
            appContext.startService(Intent(appContext, PlaybackService::class.java))
        }.onFailure { error ->
            Log.w(PlaybackConstants.LOG_TAG, "No se pudo iniciar PlaybackService", error)
        }
        if (controllerFuture == null) {
            val token = SessionToken(appContext, ComponentName(appContext, PlaybackService::class.java))
            controllerFuture = MediaController.Builder(appContext, token).buildAsync()
        }
    }

    private fun cancelActiveCrossfade() {
        crossfadeJob?.cancel()
        crossfadeJob = null
        isCrossfading = false
        auxPlayer?.stop()
        auxPlayer?.clearMediaItems()
        auxPlayer?.volume = 0f
        player?.volume = 1f
    }

    private fun clearQueuedGapless() {
        prefetchedTrackId = null
        prefetchedNextIndex = -1
        prefetchedNextStream = null
        queuedGaplessTrackId = null
        queuedGaplessIndex = -1
        queuedGaplessStream = null
        cancelActiveCrossfade()
        val exo = player ?: return
        if (exo.mediaItemCount > 1) {
            val keepIndex = exo.currentMediaItemIndex
            if (keepIndex + 1 < exo.mediaItemCount) {
                exo.removeMediaItems(keepIndex + 1, exo.mediaItemCount)
            }
        }
    }

    private fun playAtIndex(index: Int, resumePositionMs: Long, forceRefresh: Boolean) {
        val track = _state.value.queue.getOrNull(index) ?: return
        val exo = player
        val factory = mediaSourceFactory
        if (exo == null || factory == null) {
            pendingAutoPlay = true
            ensureServiceStarted()
            return
        }

        val requestToken = ++activeRequestToken
        val reusedPrefetch = if (!forceRefresh && prefetchedTrackId == track.id) prefetchedNextStream else null
        resolveJob?.cancel()
        prefetchJob?.cancel()
        cancelActiveCrossfade()
        prefetchedTrackId = null
        prefetchedNextIndex = -1
        prefetchedNextStream = null
        queuedGaplessTrackId = null
        queuedGaplessIndex = -1
        queuedGaplessStream = null
        exo.volume = 1f
        exo.stop()
        exo.clearMediaItems()
        val instantStream = if (!forceRefresh) (offlineStore.findLocalStream(track.id) ?: reusedPrefetch) else null
        _state.update {
            it.copy(
                currentIndex = index,
                isPlaying = false,
                isBuffering = instantStream != null,
                isResolving = instantStream == null,
                activeStream = instantStream,
                positionMs = resumePositionMs,
                durationMs = instantStream?.durationMs?.takeIf { ms -> ms > 0L }
                    ?: ((track.durationSeconds ?: 0) * 1000L),
                errorMessage = null,
                abLoopStartMs = null,
                abLoopEndMs = null
            )
        }
        OsmaWidgetProvider.updateWidgets(appContext, _state.value)

        if (instantStream != null) {
            applyStreamToPlayer(exo, factory, track, instantStream, resumePositionMs)
            return
        }

        resolveJob = scope.launch {
            try {
                var effectiveTrack = track
                if (!forceRefresh && sessionStore.isPreferTopicAudioEnabled() && !track.isTopicAudio && !DeviceAudioScanner.isDeviceTrack(track.id)) {
                    val upgraded = runCatching { repository.resolveTopicTrack(track) }.getOrDefault(track)
                    if (!isActive || requestToken != activeRequestToken) return@launch
                    if (upgraded.id != track.id && upgraded.isTopicAudio) {
                        effectiveTrack = upgraded
                        replaceQueueTrackIfSame(index, track.id, upgraded)
                        offlineStore.findLocalStream(upgraded.id)?.let { localStream ->
                            applyStreamToPlayer(exo, factory, upgraded, localStream, resumePositionMs)
                            return@launch
                        }
                    }
                }
                val streamInfo = repository.resolveTrackStream(
                    track = effectiveTrack,
                    quality = sessionStore.getPreferredQuality(),
                    forceRefresh = forceRefresh
                )
                if (!isActive || requestToken != activeRequestToken) return@launch
                applyStreamToPlayer(exo, factory, effectiveTrack, streamInfo, resumePositionMs)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                if (requestToken != activeRequestToken) return@launch
                Log.e(PlaybackConstants.LOG_TAG, "No se pudo resolver ${track.id}", error)
                _state.update {
                    it.copy(
                        isResolving = false,
                        isBuffering = false,
                        errorMessage = error.message ?: "No se pudo reproducir la canción"
                    )
                }
            }
        }
    }

    private fun replaceQueueTrackIfSame(index: Int, expectedOriginalId: String, replacement: Track) {
        if (index == queuedGaplessIndex || index == prefetchedNextIndex) return
        _state.update { current ->
            if (index !in current.queue.indices || current.queue[index].id != expectedOriginalId) {
                return@update current
            }
            if (current.queue.withIndex().any { (i, item) -> i != index && item.id == replacement.id }) {
                return@update current
            }
            val updatedQueue = current.queue.toMutableList()
            updatedQueue[index] = replacement
            val updatedDuration = if (index == current.currentIndex && replacement.durationSeconds != null) {
                replacement.durationSeconds * 1000L
            } else {
                current.durationMs
            }
            current.copy(queue = updatedQueue, durationMs = updatedDuration)
        }
        OsmaWidgetProvider.updateWidgets(appContext, _state.value)
    }

    private fun scheduleNeighborWarmup(centerIndex: Int) {
        neighborWarmupJob?.cancel()
        if (!networkMonitor.isOnline.value || centerIndex < 0) return
        val quality = sessionStore.getPreferredQuality()
        val preferTopic = sessionStore.isPreferTopicAudioEnabled()
        neighborWarmupJob = scope.launch {
            // Breve espera para cancelar rafagas al pasar canciones rapidamente.
            delay(250L)
            val queue = _state.value.queue
            val neighborIndices = listOf(centerIndex + 1, centerIndex + 2, centerIndex - 1)
                .filter { it in queue.indices && it != centerIndex }
                .distinct()
            val targets = neighborIndices
                .map { it to queue[it] }
                .distinctBy { it.second.id }
                .filter { (_, neighbor) ->
                    !DeviceAudioScanner.isDeviceTrack(neighbor.id) && offlineStore.findLocalStream(neighbor.id) == null
                }
            targets.forEach { (targetIndex, neighbor) ->
                launch(Dispatchers.IO) {
                    val effectiveNeighbor = if (preferTopic && !neighbor.isTopicAudio) {
                        val upgraded = runCatching { repository.resolveTopicTrack(neighbor) }.getOrDefault(neighbor)
                        if (upgraded.id != neighbor.id && upgraded.isTopicAudio) {
                            replaceQueueTrackIfSame(targetIndex, neighbor.id, upgraded)
                            upgraded
                        } else {
                            neighbor
                        }
                    } else {
                        neighbor
                    }
                    if (offlineStore.findLocalStream(effectiveNeighbor.id) == null) {
                        runCatching { repository.resolveTrackStream(effectiveNeighbor, quality, forceRefresh = false) }
                    }
                }
            }
        }
    }

    private fun buildMediaItem(track: Track, streamInfo: StreamInfo): MediaItem {
        headerRegistry.register(streamInfo)
        val metadata = MediaMetadata.Builder()
            .setTitle(track.title)
            .setArtist(track.artistDisplay)
            .setAlbumTitle(track.album?.name)
            .setArtworkUri(track.highResArtworkUrl?.let(android.net.Uri::parse))
            .build()
        val builder = MediaItem.Builder()
            .setMediaId(track.id)
            .setUri(streamInfo.url)
            .setMimeType(streamInfo.mimeType)
            .setMediaMetadata(metadata)
        if (!streamInfo.isHls && !streamInfo.url.startsWith("file://") && !streamInfo.url.startsWith("content://")) {
            builder.setCustomCacheKey("osma_prog_${track.id}_${streamInfo.itag}")
        }
        return builder.build()
    }

    private fun applyStreamToPlayer(
        exo: ExoPlayer,
        factory: AdaptiveMediaSourceFactory,
        track: Track,
        streamInfo: StreamInfo,
        resumePositionMs: Long
    ) {
        val mediaItem = buildMediaItem(track, streamInfo)
        val mediaSource = factory.create(mediaItem, streamInfo)
        applyAudioMemoryForTrack(track.id)
        equalizerController.applyTrackLoudness(streamInfo.loudnessDb)
        applyAudioTuningToPlayer(exo)
        exo.volume = 1f
        exo.setMediaSource(mediaSource, resumePositionMs)
        exo.prepare()
        exo.play()

        _state.update {
            it.copy(
                isResolving = false,
                activeStream = streamInfo,
                durationMs = streamInfo.durationMs.takeIf { ms -> ms > 0L } ?: it.durationMs,
                errorMessage = null
            )
        }
        persistCurrentSession()
        OsmaWidgetProvider.updateWidgets(appContext, _state.value)
        scheduleNeighborWarmup(_state.value.currentIndex)
    }

    private fun handleTrackEnded() {
        val snapshot = _state.value
        if (snapshot.repeatMode == RepeatModeState.ONE || (snapshot.isVideoPlayback && snapshot.videoLoopEnabled)) {
            seekTo(0L)
            player?.play()
            return
        }
        val nextIndex = computeNextIndex(snapshot)
        if (nextIndex != null) {
            failoverAttempts = 0
            if (snapshot.isVideoPlayback && nextIndex in videoQueueItems.indices) {
                playVideoAtIndex(nextIndex)
            } else {
                playAtIndex(nextIndex, resumePositionMs = 0L, forceRefresh = false)
            }
        } else {
            _state.update { it.copy(isPlaying = false, isBuffering = false) }
            lockManager?.setLocksActive(false)
            OsmaWidgetProvider.updateWidgets(appContext, _state.value)
        }
    }

    private fun handlePlayerError(error: PlaybackException) {
        val snapshot = _state.value
        val isRecoverableHttp = isRefusalOrExpiredError(error)
        if (snapshot.isVideoPlayback) {
            // Nunca degradar un video a audio-only (playAtIndex); reintentar como video HLS.
            val isDecoderError = error.errorCode == PlaybackException.ERROR_CODE_DECODER_INIT_FAILED ||
                error.errorCode == PlaybackException.ERROR_CODE_DECODING_FAILED ||
                error.errorCode == PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED
            val resumeMs = player?.currentPosition?.coerceAtLeast(0L) ?: snapshot.positionMs
            if (isDecoderError && !videoCodecFallbackAttempted && snapshot.currentIndex in videoQueueItems.indices) {
                videoCodecFallbackAttempted = true
                playVideoAtIndex(
                    index = snapshot.currentIndex,
                    resumePositionMs = resumeMs,
                    preferredAudioTrackIdOverride = snapshot.selectedVideoAudioTrackId,
                    codecOverride = VideoCodecPreference.AVC,
                    keepCaptions = true
                )
                return
            }
            if (isRecoverableHttp && failoverAttempts < PlaybackConstants.MAX_STREAM_FAILOVERS && snapshot.currentIndex in videoQueueItems.indices) {
                failoverAttempts += 1
                playVideoAtIndex(
                    index = snapshot.currentIndex,
                    resumePositionMs = resumeMs,
                    codecOverride = VideoCodecPreference.AUTO,
                    keepCaptions = true
                )
                return
            }
            _state.update {
                it.copy(
                    isPlaying = false,
                    isBuffering = false,
                    isResolving = false,
                    errorMessage = "Error de reproducción de video: ${error.errorCodeName}"
                )
            }
            lockManager?.setLocksActive(false)
            return
        }
        val currentTrack = snapshot.currentTrack ?: return
        val activeStream = snapshot.activeStream
        val isLocalActive = activeStream != null &&
            (activeStream.url.startsWith("file://") || activeStream.url.startsWith("content://"))
        if (!isLocalActive) {
            val localFallback = offlineStore.findLocalStream(currentTrack.id)
            val exo = player
            val factory = mediaSourceFactory
            if (localFallback != null && exo != null && factory != null) {
                val resumePositionMs = exo.currentPosition.coerceAtLeast(0L)
                applyStreamToPlayer(exo, factory, currentTrack, localFallback, resumePositionMs)
                return
            }
        }
        if (isRecoverableHttp && activeStream != null && failoverAttempts < PlaybackConstants.MAX_STREAM_FAILOVERS) {
            failoverAttempts += 1
            val resumePositionMs = player?.currentPosition?.coerceAtLeast(0L) ?: _state.value.positionMs
            repository.reportStreamRefused(currentTrack.id, activeStream.sourceType)
            playAtIndex(_state.value.currentIndex, resumePositionMs = resumePositionMs, forceRefresh = true)
            return
        }
        _state.update {
            it.copy(
                isPlaying = false,
                isBuffering = false,
                isResolving = false,
                errorMessage = "Error de reproducción: ${error.errorCodeName}"
            )
        }
        lockManager?.setLocksActive(false)
    }

    private fun isRefusalOrExpiredError(error: PlaybackException): Boolean {
        val cause = error.cause
        if (cause is HttpDataSource.InvalidResponseCodeException) {
            return cause.responseCode in listOf(
                PlaybackConstants.HTTP_UNAUTHORIZED,
                PlaybackConstants.HTTP_FORBIDDEN,
                PlaybackConstants.HTTP_GONE,
                PlaybackConstants.HTTP_RANGE_NOT_SATISFIABLE
            )
        }
        return error.errorCode == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS ||
            error.errorCode == PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE
    }

    private fun computeNextIndex(snapshot: PlaybackState): Int? =
        QueueOrderHelper.computeSequentialNextIndex(
            queueSize = snapshot.queue.size,
            currentIndex = snapshot.currentIndex,
            repeatMode = snapshot.repeatMode
        )

    companion object {
        private const val MAX_PLAYED_HISTORY = 100
    }

    private fun startPositionPolling() {
        pollJob?.cancel()
        pollJob = scope.launch {
            while (isActive) {
                val exo = player
                val snapshot = _state.value
                if (exo != null && snapshot.currentTrack != null && !isCrossfading) {
                    val position = exo.currentPosition.coerceAtLeast(0L)
                    val duration = exo.duration.takeIf { it > 0L } ?: snapshot.durationMs
                    _positionMs.value = position
                    _bufferedFraction.value = if (duration > 0L) {
                        (exo.bufferedPosition.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
                    } else {
                        0f
                    }
                    if (duration != snapshot.durationMs && duration > 0L) {
                        _state.update { it.copy(durationMs = duration) }
                    }
                    val loopStart = snapshot.abLoopStartMs
                    val loopEnd = snapshot.abLoopEndMs
                    if (loopStart != null && loopEnd != null && loopEnd > loopStart + 500L && position >= loopEnd) {
                        seekTo(loopStart)
                    } else if (!snapshot.isVideoPlayback) {
                        maybePrefetchNext(exo, snapshot, position, duration)
                        maybeStartOverlappingCrossfade(exo, snapshot, position, duration)
                        maybeInterleaveSmartShuffle(snapshot, force = false)
                        maybeExtendQueueWithAutoplay(snapshot)
                    }
                    if (snapshot.isVideoPlayback && snapshot.isPlaying && isAppInForeground && !firstVideoFrameRendered) {
                        if (position >= 2_000L && !videoSurfaceRecoveryTried) {
                            videoSurfaceRecoveryTried = true
                            activeVideoTextureView?.let { tv ->
                                exo.clearVideoSurface()
                                boundSurfaceTexture = null
                                exo.setVideoTextureView(tv)
                                boundVideoTextureView = tv
                                boundVideoPlayer = exo
                                boundSurfaceTexture = tv.surfaceTexture
                            }
                        } else if (position >= 4_500L && !videoCodecFallbackAttempted && snapshot.currentIndex in videoQueueItems.indices) {
                            videoCodecFallbackAttempted = true
                            if (snapshot.activeStream?.isHls == true) {
                                val lang = snapshot.selectedVideoAudioTrackId?.let { id ->
                                    snapshot.videoAudioTracks.firstOrNull { it.id == id }?.languageCode ?: id.substringBefore('.')
                                }
                                applyVideoTrackSelectorParams(sessionStore.getVideoQuality().maxHeight, VideoCodecPreference.AVC, lang)
                            } else {
                                playVideoAtIndex(
                                    index = snapshot.currentIndex,
                                    resumePositionMs = position,
                                    preferredAudioTrackIdOverride = snapshot.selectedVideoAudioTrackId,
                                    codecOverride = VideoCodecPreference.AVC,
                                    keepCaptions = true
                                )
                            }
                        }
                    }
                    if (snapshot.isPlaying && System.currentTimeMillis() - lastSavedAtMs >= 15_000L) {
                        persistCurrentSession()
                    }
                }
                val intervalMs = if (_state.value.crossfadeSeconds > 0) 150L else 250L
                delay(intervalMs)
            }
        }
    }

    private fun maybeInterleaveSmartShuffle(snapshot: PlaybackState, force: Boolean) {
        if (!snapshot.smartShuffleEnabled || !networkMonitor.isOnline.value) return
        if (smartShuffleJob?.isActive == true) return
        val seedTrack = snapshot.currentTrack ?: return
        if (DeviceAudioScanner.isDeviceTrack(seedTrack.id)) return
        val remaining = snapshot.queue.lastIndex - snapshot.currentIndex
        if (!force && remaining >= 5) return
        if (!force && lastSmartShuffleSeedId == seedTrack.id) return
        lastSmartShuffleSeedId = seedTrack.id

        smartShuffleJob = scope.launch {
            runCatching { repository.getRadioQueue(seedTrack.id) }
                .onSuccess { related ->
                    var added = false
                    _state.update { current ->
                        val picks = QueueOrderHelper.filterNewUniqueTracks(current.queue, related).take(5)
                        if (picks.isEmpty()) return@update current
                        added = true
                        val mutable = current.queue.toMutableList()
                        var insertPos = (current.currentIndex + 2).coerceAtMost(mutable.size)
                        picks.forEach { suggested ->
                            mutable.add(insertPos.coerceAtMost(mutable.size), suggested)
                            insertPos = (insertPos + 2).coerceAtMost(mutable.size)
                        }
                        current.copy(queue = mutable)
                    }
                    if (added) persistCurrentSession()
                }
        }
    }

    private fun maybeExtendQueueWithAutoplay(snapshot: PlaybackState) {
        if (!snapshot.autoplayEnabled || snapshot.repeatMode != RepeatModeState.OFF) return
        if (radioJob?.isActive == true || autoplayJob?.isActive == true || !networkMonitor.isOnline.value) return
        val remaining = snapshot.queue.lastIndex - snapshot.currentIndex
        if (remaining > 2) return
        val seedTrack = snapshot.queue.lastOrNull() ?: return
        if (DeviceAudioScanner.isDeviceTrack(seedTrack.id)) return
        if (lastAutoplaySeedId == seedTrack.id) return
        lastAutoplaySeedId = seedTrack.id

        autoplayJob = scope.launch {
            runCatching { repository.getRadioQueue(seedTrack.id) }
                .onSuccess { related ->
                    val additions = QueueOrderHelper.filterNewUniqueTracks(_state.value.queue, related).take(10)
                    if (additions.isNotEmpty()) {
                        _state.update { current -> current.copy(queue = current.queue + additions) }
                        persistCurrentSession()
                    }
                }
        }
    }

    private fun maybePrefetchNext(
        exo: ExoPlayer,
        snapshot: PlaybackState,
        positionMs: Long,
        durationMs: Long
    ) {
        if (durationMs <= 0L || snapshot.repeatMode == RepeatModeState.ONE) return
        val crossfadeMs = snapshot.crossfadeSeconds * 1000L
        val remaining = durationMs - positionMs
        val shouldPrefetch = if (crossfadeMs > 0L) {
            remaining <= crossfadeMs + 12_000L
        } else {
            positionMs.toFloat() / durationMs.toFloat() >= PlaybackConstants.PREFETCH_THRESHOLD_RATIO
        }
        if (!shouldPrefetch) return
        val nextIndex = computeNextIndex(snapshot) ?: return
        val nextTrack = snapshot.queue.getOrNull(nextIndex) ?: return
        if (prefetchedTrackId == nextTrack.id) return

        prefetchedTrackId = nextTrack.id
        prefetchedNextIndex = nextIndex
        prefetchedNextStream = null
        val factory = mediaSourceFactory ?: return
        prefetchJob?.cancel()
        prefetchJob = scope.launch {
            val local = offlineStore.findLocalStream(nextTrack.id)
            val stream = local ?: if (networkMonitor.isOnline.value) {
                runCatching { repository.resolveTrackStream(nextTrack, sessionStore.getPreferredQuality()) }.getOrNull()
            } else {
                null
            } ?: return@launch

            if (prefetchedTrackId != nextTrack.id || _state.value.repeatMode == RepeatModeState.ONE) return@launch
            prefetchedNextStream = stream
            // Solo encolar Gapless cuando Crossfade esta apagado; con Crossfade se solapan ambos ExoPlayer.
            if (_state.value.crossfadeSeconds == 0 && exo.currentMediaItemIndex == exo.mediaItemCount - 1) {
                val nextItem = buildMediaItem(nextTrack, stream)
                exo.addMediaSource(factory.create(nextItem, stream))
                queuedGaplessTrackId = nextTrack.id
                queuedGaplessIndex = nextIndex
                queuedGaplessStream = stream
            }
        }
    }

    private fun maybeStartOverlappingCrossfade(
        exo: ExoPlayer,
        snapshot: PlaybackState,
        positionMs: Long,
        durationMs: Long
    ) {
        val crossfadeMs = snapshot.crossfadeSeconds * 1000L
        if (crossfadeMs <= 0L || isCrossfading || !snapshot.isPlaying || snapshot.repeatMode == RepeatModeState.ONE) return
        if (durationMs <= crossfadeMs + 4_000L) return
        val remaining = durationMs - positionMs
        if (remaining > crossfadeMs || remaining < 300L) return

        val nextIndex = prefetchedNextIndex.takeIf { it in snapshot.queue.indices } ?: computeNextIndex(snapshot) ?: return
        val nextTrack = snapshot.queue.getOrNull(nextIndex) ?: return
        val nextStream = prefetchedNextStream ?: return
        val aux = auxPlayer ?: return
        val factory = mediaSourceFactory ?: return

        isCrossfading = true
        crossfadeJob = scope.launch {
            try {
                val nextItem = buildMediaItem(nextTrack, nextStream)
                aux.playbackParameters = PlaybackParameters(snapshot.playbackSpeed, snapshot.playbackPitch)
                aux.skipSilenceEnabled = snapshot.skipSilenceEnabled
                aux.volume = 0f
                aux.setMediaSource(factory.create(nextItem, nextStream), 0L)
                aux.prepare()
                aux.play()

                var waitedMs = 0L
                while (aux.playbackState != Player.STATE_READY && waitedMs < 900L && isActive) {
                    delay(50L)
                    waitedMs += 50L
                }
                if (!isActive || aux.playbackState == Player.STATE_IDLE) {
                    cancelActiveCrossfade()
                    return@launch
                }

                // Recalcula la duracion real del fundido tras preparar el stream entrante.
                val actualFadeMs = (durationMs - exo.currentPosition).coerceIn(600L, crossfadeMs)
                val stepMs = 50L
                val steps = (actualFadeMs / stepMs).toInt().coerceAtLeast(12)
                for (step in 1..steps) {
                    if (!isActive) return@launch
                    val progress = step.toFloat() / steps.toFloat()
                    val angle = progress * (PI / 2.0)
                    exo.volume = cos(angle).toFloat().coerceIn(0f, 1f)
                    aux.volume = sin(angle).toFloat().coerceIn(0f, 1f)
                    delay(stepMs)
                }

                // Intercambio A/B sin re-buffering: el reproductor entrante (aux) pasa a ser el activo.
                val oldActive = exo
                val newActive = aux
                val attrs = musicAudioAttributes
                oldActive.removeListener(playerListener)
                oldActive.volume = 0f
                oldActive.stop()
                oldActive.clearMediaItems()
                if (attrs != null) {
                    oldActive.setAudioAttributes(attrs, false)
                    newActive.setAudioAttributes(attrs, true)
                }
                newActive.volume = 1f
                newActive.addListener(playerListener)
                player = newActive
                auxPlayer = oldActive
                val oldSelector = trackSelector
                trackSelector = auxTrackSelector
                auxTrackSelector = oldSelector
                boundVideoPlayer = null
                boundVideoTextureView = null
                boundSurfaceTexture = null
                onActivePlayerChanged?.invoke(newActive, oldActive)
                applyAudioMemoryForTrack(nextTrack.id)
                equalizerController.applyTrackLoudness(nextStream.loudnessDb)

                val finalPosMs = newActive.currentPosition.coerceAtLeast(0L)
                prefetchedTrackId = null
                prefetchedNextIndex = -1
                prefetchedNextStream = null
                queuedGaplessTrackId = null
                queuedGaplessIndex = -1
                queuedGaplessStream = null
                failoverAttempts = 0
                isCrossfading = false
                _positionMs.value = finalPosMs
                _state.update {
                    it.copy(
                        currentIndex = nextIndex,
                        positionMs = finalPosMs,
                        durationMs = newActive.duration.takeIf { ms -> ms > 0L }
                            ?: nextStream.durationMs.takeIf { ms -> ms > 0L }
                            ?: ((nextTrack.durationSeconds ?: 0) * 1000L),
                        activeStream = nextStream,
                        isPlaying = true,
                        isBuffering = false,
                        isResolving = false,
                        abLoopStartMs = null,
                        abLoopEndMs = null
                    )
                }
                persistCurrentSession()
                OsmaWidgetProvider.updateWidgets(appContext, _state.value)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.w(PlaybackConstants.LOG_TAG, "Crossfade interrumpido", error)
                cancelActiveCrossfade()
            }
        }
    }
}
