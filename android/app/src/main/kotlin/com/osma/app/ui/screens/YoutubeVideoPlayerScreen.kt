package com.osma.app.ui.screens

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.media.AudioManager
import android.os.Build
import android.view.TextureView
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.BrightnessHigh
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.ClosedCaptionOff
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.UnfoldLess
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material.icons.filled.WbTwilight
import androidx.compose.material.icons.filled.ZoomInMap
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.osma.app.domain.model.ActiveDownloadProgress
import com.osma.app.domain.model.ArtworkCandidates
import com.osma.app.domain.model.PlaybackState
import com.osma.app.domain.model.VideoCaptionTrack
import com.osma.app.domain.model.VideoCodecPreference
import com.osma.app.domain.model.VideoQuality
import com.osma.app.domain.model.VideoResizeMode
import com.osma.app.domain.model.YoutubeVideo
import com.osma.app.domain.model.findActiveSubtitleText
import com.osma.app.domain.model.formatMillis
import com.osma.app.ui.components.ArtworkImage
import com.osma.app.ui.components.DownloadProgressBar
import com.osma.app.ui.components.WavySlider
import com.osma.app.ui.components.YoutubeVideoControlsSheet
import com.osma.app.ui.components.OsmaPillActionButton
import com.osma.app.ui.theme.rememberArtworkPalette
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Reproductor dedicado exclusivamente a OSMA Video (estilo Flow):
 * expandir/contraer (pellizco y botón), códec AV1/VP9/H.264, subtítulos en vivo,
 * pista de audio, modo ambiente, bucle, gestos brillo/volumen, 2x y bloqueo táctil.
 */
@Composable
fun YoutubeVideoPlayerScreen(
    playbackState: PlaybackState,
    positionMsFlow: StateFlow<Long>,
    bufferedFractionFlow: StateFlow<Float>,
    relatedVideos: List<YoutubeVideo>,
    currentQuality: VideoQuality,
    ambientModeEnabled: Boolean,
    accentColor: Color,
    activeDownloadProgress: ActiveDownloadProgress?,
    skipNotice: String? = null,
    isChannelFollowed: Boolean = false,
    onToggleFollowChannel: (YoutubeVideo) -> Unit = {},
    onSaveWatchProgress: (YoutubeVideo, Long, Long) -> Unit = { _, _, _ -> },
    onAttachTextureView: (TextureView?) -> Unit,
    onSelectQuality: (VideoQuality) -> Unit,
    onSelectCodec: (VideoCodecPreference) -> Unit = {},
    onSelectCaption: (VideoCaptionTrack?) -> Unit = {},
    onSelectAudioTrack: (String?) -> Unit = {},
    onToggleAmbientMode: (Boolean) -> Unit = {},
    onToggleLoop: (Boolean) -> Unit = {},
    onSetPlaybackSpeed: (Float) -> Unit = {},
    onTogglePlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onSkipPrevious: () -> Unit = {},
    onSkipNext: () -> Unit = {},
    onPlayRelated: (YoutubeVideo, List<YoutubeVideo>) -> Unit,
    onDownloadVideo: (YoutubeVideo) -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenAudioTuning: () -> Unit,
    onCollapse: () -> Unit,
    modifier: Modifier = Modifier
) {
    val track = playbackState.currentTrack ?: return
    val context = LocalContext.current
    val activity = context as? Activity
    val audioManager = remember(context) {
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }
    val posMs by positionMsFlow.collectAsState()
    val buffered by bufferedFractionFlow.collectAsState()

    var isFullscreen by remember { mutableStateOf(false) }
    var isExpandedPortrait by remember { mutableStateOf(false) }
    var resizeMode by remember { mutableStateOf(VideoResizeMode.FIT) }
    var isControlsLocked by remember { mutableStateOf(false) }
    var showControls by remember { mutableStateOf(true) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var showDetailsExpanded by remember { mutableStateOf(false) }
    var isDraggingSlider by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }

    var isBoost2x by remember { mutableStateOf(false) }
    var speedBeforeBoost by remember { mutableFloatStateOf(playbackState.playbackSpeed) }
    var seekBadgeText by remember { mutableStateOf<String?>(null) }
    var seekBadgeIsForward by remember { mutableStateOf(true) }
    var resizeNotice by remember { mutableStateOf<String?>(null) }
    var hudLabel by remember { mutableStateOf<String?>(null) }
    var hudIsBrightness by remember { mutableStateOf(true) }

    val originalBrightness = remember(activity) {
        activity?.window?.attributes?.screenBrightness ?: -1f
    }
    var adjustedBrightness by remember { mutableFloatStateOf(0.6f) }
    val videoTextureView = remember(context) { TextureView(context) }

    LaunchedEffect(videoTextureView, track.id) {
        onAttachTextureView(videoTextureView)
    }

    val latestSpeed by rememberUpdatedState(playbackState.playbackSpeed)
    val latestOnSetSpeed by rememberUpdatedState(onSetPlaybackSpeed)
    val latestPosMs by rememberUpdatedState(posMs)
    val latestDurationMs by rememberUpdatedState(playbackState.durationMs)
    val latestOnSaveProgress by rememberUpdatedState(onSaveWatchProgress)

    val activeYoutubeVideo = remember(track.id, relatedVideos) {
        relatedVideos.firstOrNull { it.id == track.id } ?: YoutubeVideo(
            id = track.id,
            title = track.title,
            channelName = track.artistDisplay,
            channelId = track.artists.firstOrNull()?.browseId,
            viewsText = "",
            publishedText = "",
            durationSeconds = track.durationSeconds,
            durationText = track.durationSeconds?.let { formatMillis(it * 1000L) }.orEmpty(),
            thumbnails = track.thumbnails
        )
    }

    val ambientPalette = rememberArtworkPalette(if (ambientModeEnabled) activeYoutubeVideo.bestThumbnailUrl else null)
    val ambientGlowPrimary by animateColorAsState(
        targetValue = if (ambientModeEnabled) ambientPalette.accent else Color.Transparent,
        animationSpec = tween(durationMillis = 700),
        label = "video_ambient_primary"
    )
    val ambientGlowSecondary by animateColorAsState(
        targetValue = if (ambientModeEnabled) ambientPalette.secondaryAccent else Color.Transparent,
        animationSpec = tween(durationMillis = 700),
        label = "video_ambient_secondary"
    )

    val activeCaptionText = remember(playbackState.activeSubtitles, posMs) {
        findActiveSubtitleText(playbackState.activeSubtitles, posMs)
    }

    LaunchedEffect(activeYoutubeVideo.id) {
        while (true) {
            delay(5_000L)
            if (latestDurationMs > 0L || latestPosMs >= 5_000L) {
                latestOnSaveProgress(activeYoutubeVideo, latestPosMs, latestDurationMs)
            }
        }
    }

    LaunchedEffect(showControls, playbackState.isPlaying, showSettingsSheet) {
        if (showControls && playbackState.isPlaying && !showSettingsSheet) {
            delay(3_500L)
            showControls = false
        }
    }

    LaunchedEffect(seekBadgeText) {
        if (seekBadgeText != null) {
            delay(750L)
            seekBadgeText = null
        }
    }

    LaunchedEffect(resizeNotice) {
        if (resizeNotice != null) {
            delay(1_100L)
            resizeNotice = null
        }
    }

    DisposableEffect(isFullscreen) {
        val window = activity?.window
        if (activity != null && window != null) {
            val controller = WindowCompat.getInsetsController(window, window.decorView)
            if (isFullscreen) {
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                controller.hide(WindowInsetsCompat.Type.systemBars())
            } else {
                isControlsLocked = false
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                controller.show(WindowInsetsCompat.Type.systemBars())
            }
        }
        onDispose {}
    }

    DisposableEffect(Unit) {
        onDispose {
            latestOnSaveProgress(activeYoutubeVideo, latestPosMs, latestDurationMs)
            if (isBoost2x) latestOnSetSpeed(speedBeforeBoost)
            onAttachTextureView(null)
            activity?.let { act ->
                val attrs = act.window.attributes
                attrs.screenBrightness = originalBrightness
                act.window.attributes = attrs
                act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                WindowCompat.getInsetsController(act.window, act.window.decorView)
                    .show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    BackHandler {
        when {
            isControlsLocked -> showControls = true
            isFullscreen -> isFullscreen = false
            isExpandedPortrait -> isExpandedPortrait = false
            else -> onCollapse()
        }
    }

    val progress = if (playbackState.durationMs > 0L) {
        (posMs.toFloat() / playbackState.durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    val videoContainer: @Composable (Modifier) -> Unit = { boxModifier ->
        BoxWithConstraints(
            modifier = boxModifier
                .background(Color.Black)
                .clipToBounds()
                .pointerInput(isControlsLocked, isFullscreen) {
                    if (isControlsLocked) return@pointerInput
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        var cumulativeZoom = 1f
                        var changedMode = false
                        do {
                            val event = awaitPointerEvent()
                            val pressedCount = event.changes.count { it.pressed }
                            if (pressedCount >= 2) {
                                val zoomChange = event.calculateZoom()
                                cumulativeZoom *= zoomChange
                                if (!changedMode && cumulativeZoom > 1.12f) {
                                    resizeMode = VideoResizeMode.EXPAND
                                    resizeNotice = "Expandido"
                                    changedMode = true
                                } else if (!changedMode && cumulativeZoom < 0.88f) {
                                    resizeMode = VideoResizeMode.FIT
                                    resizeNotice = "Ajustado"
                                    changedMode = true
                                }
                                event.changes.forEach { it.consume() }
                            }
                        } while (event.changes.any { it.pressed })
                    }
                }
                .pointerInput(isControlsLocked, playbackState.durationMs) {
                    detectTapGestures(
                        onTap = { showControls = !showControls },
                        onDoubleTap = { offset ->
                            if (isControlsLocked) {
                                showControls = true
                                return@detectTapGestures
                            }
                            val forward = offset.x >= size.width / 2f
                            val delta = if (forward) 10_000L else -10_000L
                            val target = (latestPosMs + delta).coerceIn(0L, latestDurationMs.coerceAtLeast(0L))
                            onSeekTo(target)
                            seekBadgeIsForward = forward
                            seekBadgeText = if (forward) "+10 s" else "-10 s"
                        },
                        onLongPress = {
                            if (isControlsLocked) return@detectTapGestures
                            speedBeforeBoost = latestSpeed
                            isBoost2x = true
                            latestOnSetSpeed(2.0f)
                        },
                        onPress = {
                            tryAwaitRelease()
                            if (isBoost2x) {
                                isBoost2x = false
                                latestOnSetSpeed(speedBeforeBoost)
                            }
                        }
                    )
                }
                .pointerInput(isControlsLocked, activity, audioManager) {
                    if (isControlsLocked) return@pointerInput
                    var dragIsLeft = true
                    var startBrightness = adjustedBrightness
                    var startVolume = 0f
                    var accumulatedDelta = 0f
                    val maxVol = (audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 15).coerceAtLeast(1)

                    detectVerticalDragGestures(
                        onDragStart = { offset ->
                            dragIsLeft = offset.x < size.width / 2f
                            accumulatedDelta = 0f
                            val winAttrs = activity?.window?.attributes
                            startBrightness = if (winAttrs != null && winAttrs.screenBrightness > 0f) {
                                winAttrs.screenBrightness
                            } else {
                                adjustedBrightness
                            }
                            startVolume = (audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 0).toFloat() / maxVol.toFloat()
                        },
                        onDragEnd = { hudLabel = null },
                        onDragCancel = { hudLabel = null },
                        onVerticalDrag = { change, dragAmount ->
                            change.consume()
                            accumulatedDelta -= dragAmount
                            val fractionDelta = accumulatedDelta / (size.height.coerceAtLeast(1) * 0.85f)
                            if (dragIsLeft && activity != null) {
                                val next = (startBrightness + fractionDelta).coerceIn(0.05f, 1.0f)
                                adjustedBrightness = next
                                val attrs = activity.window.attributes
                                attrs.screenBrightness = next
                                activity.window.attributes = attrs
                                hudIsBrightness = true
                                hudLabel = "${(next * 100f).roundToInt()}%"
                            } else if (audioManager != null) {
                                val next = (startVolume + fractionDelta).coerceIn(0f, 1f)
                                val targetStep = (next * maxVol).roundToInt().coerceIn(0, maxVol)
                                audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetStep, 0)
                                hudIsBrightness = false
                                hudLabel = "${(next * 100f).roundToInt()}%"
                            }
                        }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            // Halo ambiental real detrás de las franjas en pantalla completa.
            if (isFullscreen && ambientModeEnabled) {
                val blurMod = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Modifier.blur(64.dp) else Modifier
                ArtworkImage(
                    candidates = ArtworkCandidates(primaryUrl = activeYoutubeVideo.bestThumbnailUrl, fallbackUrl = null),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .then(blurMod)
                        .graphicsLayer { alpha = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) 0.58f else 0.35f }
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.horizontalGradient(
                                0f to Color.Black.copy(alpha = 0.25f),
                                0.25f to ambientGlowPrimary.copy(alpha = 0.14f),
                                0.5f to Color.Black.copy(alpha = 0.28f),
                                0.75f to ambientGlowSecondary.copy(alpha = 0.14f),
                                1f to Color.Black.copy(alpha = 0.25f)
                            )
                        )
                )
            }

            val videoRatio = playbackState.videoAspectRatio.coerceIn(0.55f, 2.4f)
            val boxRatio = if (maxHeight.value > 0f) maxWidth.value / maxHeight.value else 16f / 9f
            val expandScale = if (resizeMode == VideoResizeMode.EXPAND) {
                max(boxRatio / videoRatio, videoRatio / boxRatio).coerceIn(1f, 2.2f)
            } else {
                1f
            }

            AndroidView(
                factory = {
                    (videoTextureView.parent as? ViewGroup)?.removeView(videoTextureView)
                    videoTextureView
                },
                update = { },
                modifier = Modifier
                    .then(
                        if (isFullscreen) {
                            Modifier.aspectRatio(videoRatio)
                        } else {
                            Modifier.fillMaxWidth().aspectRatio(videoRatio)
                        }
                    )
                    .graphicsLayer {
                        scaleX = expandScale
                        scaleY = expandScale
                    }
            )

            // Subtítulos en vivo sobre el video.
            if (!activeCaptionText.isNullOrBlank()) {
                Text(
                    text = activeCaptionText,
                    style = if (isFullscreen) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(
                            start = 18.dp,
                            end = 18.dp,
                            bottom = if (showControls) 66.dp else 14.dp
                        )
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.Black.copy(alpha = 0.72f))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }

            if (playbackState.isResolving || playbackState.isBuffering) {
                CircularProgressIndicator(color = accentColor, strokeWidth = 3.dp, modifier = Modifier.size(38.dp))
            }

            AnimatedVisibility(
                visible = isBoost2x,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 12.dp)
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.Black.copy(alpha = 0.72f))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text("2.0x", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = Color.White)
                    Icon(Icons.Filled.FastForward, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                }
            }

            val activeResizeNotice = resizeNotice
            if (activeResizeNotice != null) {
                Text(
                    text = activeResizeNotice,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 14.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.Black.copy(alpha = 0.74f))
                        .padding(horizontal = 14.dp, vertical = 6.dp)
                )
            }

            val activeHud = hudLabel
            if (activeHud != null) {
                Row(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color.Black.copy(alpha = 0.72f))
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (hudIsBrightness) Icons.Filled.BrightnessHigh else Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(activeHud, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Color.White)
                }
            }

            val activeSeekBadge = seekBadgeText
            if (activeSeekBadge != null) {
                Box(
                    modifier = Modifier
                        .align(if (seekBadgeIsForward) Alignment.CenterEnd else Alignment.CenterStart)
                        .padding(horizontal = 36.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.Black.copy(alpha = 0.68f))
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Text(activeSeekBadge, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Color.White)
                }
            }

            if (!skipNotice.isNullOrBlank()) {
                Text(
                    text = skipNotice,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(start = 12.dp, top = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(accentColor.copy(alpha = 0.88f))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }

            AnimatedVisibility(
                visible = showControls,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.fillMaxSize()
            ) {
                if (isControlsLocked) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        Row(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 18.dp)
                                .clip(RoundedCornerShape(22.dp))
                                .background(Color.Black.copy(alpha = 0.72f))
                                .clickable { isControlsLocked = false }
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Filled.LockOpen, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                            Text("Desbloquear", style = MaterialTheme.typography.labelMedium, color = Color.White)
                        }
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    0f to Color.Black.copy(alpha = 0.65f),
                                    0.35f to Color.Black.copy(alpha = 0.16f),
                                    0.65f to Color.Black.copy(alpha = 0.16f),
                                    1f to Color.Black.copy(alpha = 0.80f)
                                )
                            )
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().align(Alignment.TopCenter),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = { if (isFullscreen) isFullscreen = false else onCollapse() },
                                modifier = Modifier.size(44.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.45f))
                            ) {
                                Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Minimizar", tint = Color.White, modifier = Modifier.size(26.dp))
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (isFullscreen) {
                                    IconButton(
                                        onClick = { isControlsLocked = true },
                                        modifier = Modifier.size(44.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.45f))
                                    ) {
                                        Icon(Icons.Filled.Lock, contentDescription = "Bloquear pantalla", tint = Color.White, modifier = Modifier.size(23.dp))
                                    }
                                }
                                IconButton(
                                    onClick = {
                                        val nextMode = if (resizeMode == VideoResizeMode.FIT) VideoResizeMode.EXPAND else VideoResizeMode.FIT
                                        resizeMode = nextMode
                                        resizeNotice = if (nextMode == VideoResizeMode.EXPAND) "Expandido" else "Ajustado"
                                    },
                                    modifier = Modifier.size(44.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.45f))
                                ) {
                                    Icon(
                                        imageVector = if (resizeMode == VideoResizeMode.EXPAND) Icons.Filled.ZoomInMap else Icons.Filled.UnfoldMore,
                                        contentDescription = "Expandir o contraer video",
                                        tint = Color.White,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                                if (playbackState.videoCaptionTracks.isNotEmpty()) {
                                    val ccOn = playbackState.selectedCaptionLanguage != null
                                    IconButton(
                                        onClick = {
                                            if (ccOn) {
                                                onSelectCaption(null)
                                            } else {
                                                val preferred = playbackState.videoCaptionTracks.firstOrNull { it.languageCode.startsWith("es") }
                                                    ?: playbackState.videoCaptionTracks.firstOrNull { it.languageCode.startsWith("en") }
                                                    ?: playbackState.videoCaptionTracks.first()
                                                onSelectCaption(preferred)
                                            }
                                        },
                                        modifier = Modifier.size(44.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.45f))
                                    ) {
                                        Icon(
                                            imageVector = if (ccOn) Icons.Filled.ClosedCaption else Icons.Filled.ClosedCaptionOff,
                                            contentDescription = "Subtítulos",
                                            tint = if (ccOn) accentColor else Color.White,
                                            modifier = Modifier.size(25.dp)
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = { showSettingsSheet = true },
                                    modifier = Modifier.size(44.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.45f))
                                ) {
                                    Icon(Icons.Filled.Settings, contentDescription = "Ajustes de video", tint = Color.White, modifier = Modifier.size(24.dp))
                                }
                            }
                        }

                        // Controles centrales: anterior / play-pausa / siguiente.
                        Row(
                            modifier = Modifier.align(Alignment.Center),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(20.dp)
                        ) {
                            IconButton(
                                onClick = onSkipPrevious,
                                modifier = Modifier.size(42.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.42f))
                            ) {
                                Icon(Icons.Filled.SkipPrevious, contentDescription = "Anterior", tint = Color.White, modifier = Modifier.size(24.dp))
                            }
                            IconButton(
                                onClick = onTogglePlayPause,
                                modifier = Modifier.size(58.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.56f))
                            ) {
                                Icon(
                                    imageVector = if (playbackState.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                    contentDescription = if (playbackState.isPlaying) "Pausar" else "Reproducir",
                                    tint = Color.White,
                                    modifier = Modifier.size(34.dp)
                                )
                            }
                            IconButton(
                                onClick = onSkipNext,
                                modifier = Modifier.size(42.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.42f))
                            ) {
                                Icon(Icons.Filled.SkipNext, contentDescription = "Siguiente", tint = Color.White, modifier = Modifier.size(24.dp))
                            }
                        }

                        Column(modifier = Modifier.fillMaxWidth().align(Alignment.BottomCenter)) {
                            WavySlider(
                                value = if (isDraggingSlider) dragFraction else progress,
                                onValueChange = { isDraggingSlider = true; dragFraction = it },
                                onValueChangeFinished = {
                                    onSeekTo((dragFraction * playbackState.durationMs).toLong())
                                    isDraggingSlider = false
                                },
                                isPlaying = playbackState.isPlaying,
                                bufferedFraction = buffered,
                                accentColor = accentColor,
                                waveAmplitude = 2.4.dp,
                                waveLength = 18.dp,
                                trackHeight = 3.dp,
                                thumbRadius = 6.dp,
                                inactiveTrackColor = Color.White.copy(alpha = 0.30f)
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val resCodecTag = buildString {
                                    if (playbackState.activeVideoHeight > 0) append(" · ${playbackState.activeVideoHeight}p")
                                    if (playbackState.activeVideoCodec.isNotBlank()) append(" · ${playbackState.activeVideoCodec}")
                                }
                                Text(
                                    text = "${formatMillis(if (isDraggingSlider) (dragFraction * playbackState.durationMs).toLong() else posMs)} / ${formatMillis(playbackState.durationMs)}$resCodecTag",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (!isFullscreen) {
                                        IconButton(
                                            onClick = { isExpandedPortrait = !isExpandedPortrait },
                                            modifier = Modifier.size(44.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.45f))
                                        ) {
                                            Icon(
                                                imageVector = if (isExpandedPortrait) Icons.Filled.UnfoldLess else Icons.Filled.UnfoldMore,
                                                contentDescription = if (isExpandedPortrait) "Contraer reproductor" else "Expandir reproductor",
                                                tint = Color.White,
                                                modifier = Modifier.size(24.dp)
                                            )
                                        }
                                    }
                                    IconButton(
                                        onClick = { isFullscreen = !isFullscreen },
                                        modifier = Modifier.size(44.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.45f))
                                    ) {
                                        Icon(
                                            imageVector = if (isFullscreen) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
                                            contentDescription = "Pantalla completa",
                                            tint = Color.White,
                                            modifier = Modifier.size(26.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    val portraitVideoAspect = if (isExpandedPortrait) 4f / 3f else 16f / 9f
    val bgColor = MaterialTheme.colorScheme.background

    // Slot único para videoContainer: evita desmontar el TextureView al alternar pantalla completa.
    Surface(
        modifier = modifier.fillMaxSize(),
        color = if (isFullscreen) Color.Black else bgColor
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (!isFullscreen && ambientModeEnabled) {
                val portraitBlur = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Modifier.blur(56.dp) else Modifier
                Box(modifier = Modifier.fillMaxWidth().height(360.dp)) {
                    ArtworkImage(
                        candidates = ArtworkCandidates(primaryUrl = activeYoutubeVideo.bestThumbnailUrl, fallbackUrl = null),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .then(portraitBlur)
                            .graphicsLayer { alpha = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) 0.65f else 0.35f }
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    0f to ambientGlowPrimary.copy(alpha = 0.22f),
                                    0.45f to ambientGlowSecondary.copy(alpha = 0.18f),
                                    1f to bgColor
                                )
                            )
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (!isFullscreen) Modifier.systemBarsPadding() else Modifier)
            ) {
                videoContainer(
                    if (isFullscreen) Modifier.fillMaxSize() else Modifier.fillMaxWidth().aspectRatio(portraitVideoAspect)
                )
                if (!isFullscreen) {
                    DownloadProgressBar(progress = activeDownloadProgress, accentColor = accentColor)
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item(key = "video_meta") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { showDetailsExpanded = !showDetailsExpanded },
                                verticalAlignment = Alignment.Top
                            ) {
                                Text(
                                    text = track.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    maxLines = if (showDetailsExpanded) 6 else 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Icon(
                                    imageVector = if (showDetailsExpanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                                    contentDescription = "Ver detalles",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(start = 6.dp).size(22.dp)
                                )
                            }
                            AnimatedVisibility(visible = showDetailsExpanded) {
                                Column(
                                    modifier = Modifier.padding(top = 6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    val metaParts = buildList {
                                        if (activeYoutubeVideo.viewsText.isNotBlank()) add(activeYoutubeVideo.viewsText)
                                        if (activeYoutubeVideo.publishedText.isNotBlank()) add(activeYoutubeVideo.publishedText)
                                        if (playbackState.activeVideoHeight > 0) add("${playbackState.activeVideoHeight}p")
                                        if (playbackState.activeVideoCodec.isNotBlank()) add(playbackState.activeVideoCodec)
                                    }
                                    if (metaParts.isNotEmpty()) {
                                        Text(
                                            text = metaParts.joinToString(" · "),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = track.artistDisplay,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                                )
                                FilterChip(
                                    selected = isChannelFollowed,
                                    onClick = { onToggleFollowChannel(activeYoutubeVideo) },
                                    label = { Text(if (isChannelFollowed) "Siguiendo" else "Seguir") },
                                    leadingIcon = if (isChannelFollowed) {
                                        { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                    } else null
                                )
                            }
                            playbackState.errorMessage?.let { err ->
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(text = err, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            LazyRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                item {
                                    OsmaPillActionButton(
                                        label = "Descargar",
                                        icon = Icons.Filled.Download,
                                        onClick = { onDownloadVideo(activeYoutubeVideo) }
                                    )
                                }
                                item {
                                    OsmaPillActionButton(
                                        label = "Ambiente",
                                        icon = Icons.Filled.WbTwilight,
                                        isHighlighted = ambientModeEnabled,
                                        accentColor = accentColor,
                                        onClick = { onToggleAmbientMode(!ambientModeEnabled) }
                                    )
                                }
                                item {
                                    OsmaPillActionButton(
                                        label = "Repetir",
                                        icon = Icons.Filled.RepeatOne,
                                        isHighlighted = playbackState.videoLoopEnabled,
                                        accentColor = accentColor,
                                        onClick = { onToggleLoop(!playbackState.videoLoopEnabled) }
                                    )
                                }
                                item {
                                    OsmaPillActionButton(
                                        label = "EQ",
                                        icon = Icons.Filled.Equalizer,
                                        onClick = onOpenEqualizer
                                    )
                                }
                                item {
                                    OsmaPillActionButton(
                                        label = "Compartir",
                                        icon = Icons.Filled.Share,
                                        onClick = {
                                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                                type = "text/plain"
                                                putExtra(Intent.EXTRA_TEXT, "https://www.youtube.com/watch?v=${track.id}")
                                            }
                                            runCatching { context.startActivity(Intent.createChooser(shareIntent, "Compartir video")) }
                                        }
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "A continuación",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        }
                        items(relatedVideos, key = { it.id }) { related ->
                            YoutubeVideoCard(
                                video = related,
                                onClick = {
                                    latestOnSaveProgress(activeYoutubeVideo, latestPosMs, latestDurationMs)
                                    onPlayRelated(related, relatedVideos)
                                },
                                onDownloadClick = { onDownloadVideo(related) }
                            )
                        }
                        item { Spacer(modifier = Modifier.height(24.dp)) }
                    }
                }
            }
        }
    }

    if (showSettingsSheet) {
        YoutubeVideoControlsSheet(
            playbackState = playbackState,
            currentQuality = currentQuality,
            resizeMode = resizeMode,
            ambientModeEnabled = ambientModeEnabled,
            accentColor = accentColor,
            onSelectQuality = onSelectQuality,
            onSelectCodec = onSelectCodec,
            onSelectCaption = onSelectCaption,
            onSelectAudioTrack = onSelectAudioTrack,
            onSetPlaybackSpeed = onSetPlaybackSpeed,
            onSelectResizeMode = { mode ->
                resizeMode = mode
                resizeNotice = if (mode == VideoResizeMode.EXPAND) "Expandido" else "Ajustado"
            },
            onToggleAmbientMode = onToggleAmbientMode,
            onToggleLoop = onToggleLoop,
            onDismiss = { showSettingsSheet = false }
        )
    }
}
