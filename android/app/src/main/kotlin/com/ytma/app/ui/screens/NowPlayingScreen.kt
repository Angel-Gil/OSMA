package com.ytma.app.ui.screens

import android.content.Intent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.Lyrics
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.ytma.app.R
import com.ytma.app.domain.model.ActiveDownloadProgress
import com.ytma.app.domain.model.DeepLinkParser
import com.ytma.app.domain.model.PlaybackExtrasState
import com.ytma.app.domain.model.PlaybackState
import com.ytma.app.domain.model.PlayerBackdropStyle
import com.ytma.app.domain.model.Track
import com.ytma.app.media.AudioBeatMonitor
import com.ytma.app.media.DeviceAudioScanner
import com.ytma.app.ui.components.AudioWaveVisualizer
import com.ytma.app.ui.components.AuroraBackdrop
import com.ytma.app.ui.components.DownloadProgressBar
import com.ytma.app.ui.components.KaraokeLyricsView
import com.ytma.app.ui.components.NowPlayingControls
import com.ytma.app.ui.components.OfflineStatusBanner
import com.ytma.app.ui.components.ShareLyricsDialog
import com.ytma.app.ui.components.SwipeableCoverPager
import com.ytma.app.ui.theme.ArtworkThemePalette
import com.ytma.app.ui.theme.YtmaLocalBadge
import com.ytma.app.ui.theme.rememberYtmaWindowMetrics
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.roundToInt

@Composable
fun NowPlayingScreen(
    playbackState: PlaybackState,
    positionMsFlow: StateFlow<Long>,
    bufferedFractionFlow: StateFlow<Float>,
    extrasState: PlaybackExtrasState,
    palette: ArtworkThemePalette,
    backdropStyle: PlayerBackdropStyle,
    beatPulseEnabled: Boolean,
    visualizerEnabled: Boolean,
    beatMonitor: AudioBeatMonitor,
    equalizerEnabled: Boolean,
    activeDownloadProgress: ActiveDownloadProgress?,
    onCollapse: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSelectQueueIndex: (Int) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleLike: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    onDownloadTrack: (Track) -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenAudioTuning: () -> Unit = {},
    onOpenQueue: () -> Unit,
    onOpenArtist: (String) -> Unit = {},
    onOpenAlbum: (String) -> Unit = {},
    onAdjustLyricsOffset: (Long) -> Unit = {},
    onResetLyricsOffset: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val track = playbackState.currentTrack ?: return
    val isLiked = track.id in extrasState.likedTrackIds
    val isDownloaded = track.id in playbackState.downloadedTrackIds
    val metrics = rememberYtmaWindowMetrics()
    val haptics = LocalHapticFeedback.current
    val dismissThresholdPx = with(LocalDensity.current) { 140.dp.toPx() }
    val bassEnergy by beatMonitor.bassEnergy.collectAsState()
    val waveBands by beatMonitor.waveBands.collectAsState()

    var showLyrics by remember { mutableStateOf(false) }
    var shareLyricsIndex by remember { mutableStateOf<Int?>(null) }
    var dragDownOffset by remember { mutableFloatStateOf(0f) }
    val animatedDragY by animateFloatAsState(
        targetValue = dragDownOffset,
        animationSpec = spring(),
        label = "player_drag_dismiss"
    )

    val handleDoubleTapSeek: (Long) -> Unit = { deltaMs ->
        val next = (positionMsFlow.value + deltaMs).coerceIn(0L, playbackState.durationMs.coerceAtLeast(0L))
        onSeekTo(next)
    }

    val actionBarContent: @Composable () -> Unit = {
        PlayerActionBar(
            track = track,
            isLiked = isLiked,
            isDownloaded = isDownloaded,
            equalizerEnabled = equalizerEnabled,
            showLyrics = showLyrics,
            activeDownloadProgress = activeDownloadProgress,
            palette = palette,
            onToggleLike = {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onToggleLike(track)
            },
            onAddToPlaylist = { onAddToPlaylist(track) },
            onDownloadTrack = { onDownloadTrack(track) },
            onOpenAudioTuning = onOpenAudioTuning,
            onOpenEqualizer = onOpenEqualizer,
            onToggleLyrics = { showLyrics = !showLyrics }
        )
    }

    val controlsContent: @Composable () -> Unit = {
        NowPlayingControls(
            playbackState = playbackState,
            positionMsFlow = positionMsFlow,
            bufferedFractionFlow = bufferedFractionFlow,
            accentColor = palette.accent,
            onAccentColor = palette.onAccent,
            onTogglePlayPause = onTogglePlayPause,
            onSeekTo = onSeekTo,
            onSkipNext = onSkipNext,
            onSkipPrevious = onSkipPrevious,
            onToggleShuffle = onToggleShuffle,
            onCycleRepeat = onCycleRepeat
        )
    }

    val lyricsPanel: @Composable () -> Unit = {
        KaraokeLyricsView(
            lyrics = extrasState.lyrics,
            isLoading = extrasState.isLoadingLyrics,
            positionMsFlow = positionMsFlow,
            isPlaying = playbackState.isPlaying,
            accentColor = palette.accent,
            offsetMs = extrasState.lyricsOffsetMs,
            onAdjustOffset = onAdjustLyricsOffset,
            onResetOffset = onResetLyricsOffset,
            onShareLyrics = { idx -> shareLyricsIndex = idx },
            onSeekTo = onSeekTo
        )
    }

    val dragModifier = Modifier.pointerInput(Unit) {
        detectVerticalDragGestures(
            onDragEnd = {
                if (dragDownOffset >= dismissThresholdPx) {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onCollapse()
                }
                dragDownOffset = 0f
            },
            onDragCancel = { dragDownOffset = 0f },
            onVerticalDrag = { _, dragAmount ->
                if (dragAmount > 0f || dragDownOffset > 0f) {
                    dragDownOffset = (dragDownOffset + dragAmount).coerceAtLeast(0f)
                }
            }
        )
    }

    Surface(
        modifier = modifier
            .fillMaxSize()
            .offset { IntOffset(0, animatedDragY.roundToInt()) },
        color = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            AuroraBackdrop(
                palette = palette,
                style = backdropStyle,
                isPlaying = playbackState.isPlaying,
                bassEnergy = if (beatPulseEnabled) bassEnergy else 0f
            )

            if (metrics.useTwoPanePlayer) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .systemBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(20.dp)
                ) {
                    Column(
                        modifier = Modifier.weight(0.50f).fillMaxHeight(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().then(dragModifier),
                            horizontalArrangement = Arrangement.Start,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = onCollapse) {
                                Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Cerrar", modifier = Modifier.size(30.dp))
                            }
                            Text(
                                text = if (showLyrics) "Letra" else stringResource(R.string.now_playing_label),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Crossfade(
                            targetState = showLyrics,
                            label = "landscape_left_panel",
                            modifier = Modifier.weight(1f).fillMaxWidth()
                        ) { lyricsVisible ->
                            if (lyricsVisible) {
                                lyricsPanel()
                            } else {
                                Column(
                                    modifier = Modifier.fillMaxSize(),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                                        SwipeableCoverPager(
                                            queue = playbackState.queue,
                                            currentIndex = playbackState.currentIndex,
                                            accentColor = palette.accent,
                                            isPlaying = playbackState.isPlaying,
                                            beatPulseEnabled = beatPulseEnabled,
                                            bassEnergy = bassEnergy,
                                            onDoubleTapSeek = handleDoubleTapSeek,
                                            onSelectQueueIndex = onSelectQueueIndex
                                        )
                                    }
                                    if (visualizerEnabled) {
                                        AudioWaveVisualizer(bands = waveBands, accentColor = palette.accent, isPlaying = playbackState.isPlaying)
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    TrackMetaHeader(track = track, onOpenArtist = onOpenArtist, onOpenAlbum = onOpenAlbum)
                                }
                            }
                        }
                    }

                    Column(
                        modifier = Modifier.weight(0.50f).fillMaxHeight(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (showLyrics) {
                                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                    Text(track.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(track.artistDisplay, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            } else {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TrackShareMenuButton(track = track)
                                IconButton(onClick = onOpenQueue) {
                                    Icon(Icons.AutoMirrored.Filled.QueueMusic, contentDescription = "Cola de reproducción")
                                }
                            }
                        }
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            OfflineStatusBanner(banner = playbackState.connectivityBanner)
                            DownloadProgressBar(progress = activeDownloadProgress, accentColor = palette.accent)
                            Spacer(modifier = Modifier.height(10.dp))
                            actionBarContent()
                            Spacer(modifier = Modifier.height(14.dp))
                            controlsContent()
                        }
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .systemBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().then(dragModifier),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onCollapse) {
                            Icon(Icons.Filled.KeyboardArrowDown, contentDescription = null, modifier = Modifier.size(32.dp))
                        }
                        Text(stringResource(R.string.now_playing_label), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TrackShareMenuButton(track = track)
                            IconButton(onClick = onOpenQueue) {
                                Icon(Icons.AutoMirrored.Filled.QueueMusic, contentDescription = "Cola de reproducción")
                            }
                        }
                    }
                    OfflineStatusBanner(banner = playbackState.connectivityBanner)
                    DownloadProgressBar(progress = activeDownloadProgress, accentColor = palette.accent)

                    Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                        Crossfade(targetState = showLyrics, label = "cover_lyrics_toggle") { lyricsVisible ->
                            if (lyricsVisible) {
                                lyricsPanel()
                            } else {
                                SwipeableCoverPager(
                                    queue = playbackState.queue,
                                    currentIndex = playbackState.currentIndex,
                                    accentColor = palette.accent,
                                    isPlaying = playbackState.isPlaying,
                                    beatPulseEnabled = beatPulseEnabled,
                                    bassEnergy = bassEnergy,
                                    onDoubleTapSeek = handleDoubleTapSeek,
                                    onSelectQueueIndex = onSelectQueueIndex
                                )
                            }
                        }
                    }

                    if (!showLyrics && visualizerEnabled) {
                        AudioWaveVisualizer(bands = waveBands, accentColor = palette.accent, isPlaying = playbackState.isPlaying)
                        Spacer(modifier = Modifier.height(6.dp))
                    } else if (!showLyrics && playbackState.queue.size > 1 && !metrics.isCompactHeight) {
                        Text(
                            text = stringResource(R.string.swipe_cover_hint),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                    }
                    TrackMetaHeader(track = track, onOpenArtist = onOpenArtist, onOpenAlbum = onOpenAlbum)
                    Spacer(modifier = Modifier.height(8.dp))
                    actionBarContent()
                    Spacer(modifier = Modifier.height(10.dp))
                    controlsContent()
                    Spacer(modifier = Modifier.height(10.dp))
                }
            }
        }
    }

    val chosenShareIdx = shareLyricsIndex
    if (chosenShareIdx != null) {
        ShareLyricsDialog(
            track = track,
            lines = extrasState.lyrics.lines,
            initialActiveIndex = chosenShareIdx,
            palette = palette,
            onDismiss = { shareLyricsIndex = null }
        )
    }
}

@Composable
private fun TrackMetaHeader(
    track: Track,
    onOpenArtist: (String) -> Unit,
    onOpenAlbum: (String) -> Unit
) {
    val artistBrowseId = track.artists.firstOrNull()?.browseId
    val albumBrowseId = track.album?.browseId
    Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = track.title,
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = track.artistDisplay,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = if (!artistBrowseId.isNullOrBlank()) {
                Modifier.clickable { onOpenArtist(artistBrowseId) }.padding(horizontal = 6.dp, vertical = 2.dp)
            } else {
                Modifier
            }
        )
        val albumName = track.album?.name
        if (!albumName.isNullOrBlank() && !albumBrowseId.isNullOrBlank()) {
            Text(
                text = albumName,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.clickable { onOpenAlbum(albumBrowseId) }.padding(horizontal = 6.dp, vertical = 1.dp)
            )
        }
    }
}

@Composable
private fun PlayerActionBar(
    track: Track,
    isLiked: Boolean,
    isDownloaded: Boolean,
    equalizerEnabled: Boolean,
    showLyrics: Boolean,
    activeDownloadProgress: ActiveDownloadProgress?,
    palette: ArtworkThemePalette,
    onToggleLike: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onDownloadTrack: () -> Unit,
    onOpenAudioTuning: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onToggleLyrics: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(palette.surfaceTint.copy(alpha = 0.65f))
            .padding(horizontal = 4.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onToggleLike) {
            Icon(
                imageVector = if (isLiked) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                contentDescription = null,
                tint = if (isLiked) palette.accent else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        IconButton(onClick = onAddToPlaylist) {
            Icon(Icons.AutoMirrored.Filled.PlaylistAdd, contentDescription = stringResource(R.string.add_to_playlist))
        }
        val isDownloadingThis = activeDownloadProgress?.currentTrackId == track.id
        IconButton(onClick = { if (!isDownloaded && !isDownloadingThis) onDownloadTrack() }) {
            if (isDownloadingThis) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = palette.accent)
            } else {
                Icon(
                    imageVector = if (isDownloaded) Icons.Filled.DownloadDone else Icons.Filled.Download,
                    contentDescription = stringResource(R.string.download_track),
                    tint = if (isDownloaded) YtmaLocalBadge else MaterialTheme.colorScheme.onBackground
                )
            }
        }
        IconButton(onClick = onOpenAudioTuning) {
            Icon(Icons.Filled.Tune, contentDescription = "Velocidad y Crossfade")
        }
        IconButton(onClick = onOpenEqualizer) {
            Icon(
                imageVector = Icons.Filled.GraphicEq,
                contentDescription = stringResource(R.string.equalizer_title),
                tint = if (equalizerEnabled) palette.accent else MaterialTheme.colorScheme.onBackground
            )
        }
        IconButton(onClick = onToggleLyrics) {
            Icon(
                imageVector = if (showLyrics) Icons.Filled.Lyrics else Icons.Outlined.Lyrics,
                contentDescription = null,
                tint = if (showLyrics) palette.accent else MaterialTheme.colorScheme.onBackground
            )
        }
    }
}

@Composable
private fun TrackShareMenuButton(track: Track) {
    if (DeviceAudioScanner.isDeviceTrack(track.id)) return
    val context = LocalContext.current
    var expanded by remember { mutableStateOf(false) }

    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(
                imageVector = Icons.Filled.Share,
                contentDescription = "Compartir canción",
                tint = MaterialTheme.colorScheme.onBackground
            )
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text("Enlace original de YouTube") },
                onClick = {
                    expanded = false
                    val url = DeepLinkParser.buildYoutubeMusicUrl(track.id)
                    sharePlainText(context, "${track.title} — ${track.artistDisplay}\n$url")
                }
            )
            DropdownMenuItem(
                text = { Text("Abrir en YTMA") },
                onClick = {
                    expanded = false
                    val deepLink = DeepLinkParser.buildYtmaDeepLink(track)
                    sharePlainText(context, "${track.title} — ${track.artistDisplay}\n$deepLink")
                }
            )
        }
    }
}

private fun sharePlainText(context: android.content.Context, content: String) {
    val sendIntent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, content)
    }
    context.startActivity(Intent.createChooser(sendIntent, "Compartir canción"))
}
