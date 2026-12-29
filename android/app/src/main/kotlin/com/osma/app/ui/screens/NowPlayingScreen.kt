package com.osma.app.ui.screens

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.CastConnected
import androidx.compose.material.icons.filled.CloseFullscreen
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.osma.app.domain.model.ActiveDownloadProgress
import com.osma.app.domain.model.AudioQualityFormatter
import com.osma.app.domain.model.LyricsAlignmentPref
import com.osma.app.domain.model.LyricsFontSizePref
import com.osma.app.domain.model.LyricsFontWeightPref
import com.osma.app.domain.model.LyricsSyncType
import com.osma.app.domain.model.PlaybackExtrasState
import com.osma.app.domain.model.PlaybackState
import com.osma.app.domain.model.PlayerBackdropStyle
import com.osma.app.domain.model.ThemeSurfaceMode
import com.osma.app.domain.model.Track
import com.osma.app.domain.model.formatMillis
import com.osma.app.media.AudioBeatMonitor
import com.osma.app.media.DeviceAudioScanner
import com.osma.app.ui.components.ArtworkImage
import com.osma.app.ui.components.AudioWaveVisualizer
import com.osma.app.ui.components.AuroraBackdrop
import com.osma.app.ui.components.DownloadProgressBar
import com.osma.app.ui.components.KaraokeLyricsView
import com.osma.app.ui.components.LyricsOptionsSheet
import com.osma.app.ui.components.NowPlayingControls
import com.osma.app.ui.components.NowPlayingOptionsSheet
import com.osma.app.ui.components.OfflineStatusBanner
import com.osma.app.ui.components.ShareLyricsDialog
import com.osma.app.ui.components.SwipeableCoverPager
import com.osma.app.ui.components.WavySlider
import com.osma.app.ui.components.OsmaCircleIconButton
import com.osma.app.ui.components.OsmaPillActionButton
import com.osma.app.ui.components.isOsmaLightSurface
import com.osma.app.ui.components.osmaGlassBorderColor
import com.osma.app.ui.components.osmaGlassContainerColor
import com.osma.app.ui.theme.ArtworkThemePalette
import com.osma.app.ui.theme.LocalLiquidGlassBackdrop
import com.osma.app.ui.theme.LocalLiquidGlassEnabled
import com.osma.app.ui.theme.LocalThemeSurfaceMode
import com.osma.app.ui.theme.rememberOsmaWindowMetrics
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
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
    onOpenTrackDetails: () -> Unit = {},
    onOpenCastSheet: () -> Unit = {},
    isCasting: Boolean = false,
    castDeviceName: String? = null,
    onPlayNext: (Track) -> Unit = {},
    onAddToQueue: (Track) -> Unit = {},
    onStartRadio: (Track) -> Unit = {},
    onTogglePinSpeedDial: (Track) -> Unit = {},
    isPinnedToSpeedDial: Boolean = false,
    onOpenArtist: (String) -> Unit = {},
    onOpenAlbum: (String) -> Unit = {},
    onAdjustLyricsOffset: (Long) -> Unit = {},
    onResetLyricsOffset: () -> Unit = {},
    onTogglePerTrackLyricsOffset: (Boolean) -> Unit = {},
    onToggleLyricsRomanization: (Boolean) -> Unit = {},
    onToggleLyricsTranslation: (Boolean) -> Unit = {},
    onSelectLyricsTranslationLang: (String) -> Unit = {},
    onSelectLyricsFontSize: (LyricsFontSizePref) -> Unit = {},
    onSelectLyricsFontWeight: (LyricsFontWeightPref) -> Unit = {},
    onSelectLyricsAlignment: (LyricsAlignmentPref) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val track = playbackState.currentTrack ?: return
    val isLiked = track.id in extrasState.likedTrackIds
    val isDownloaded = track.id in playbackState.downloadedTrackIds
    val localItem = remember(track.id) { DeviceAudioScanner.findLocalItem(track.id) }
    val qualityBadge = remember(playbackState.activeStream, localItem) {
        AudioQualityFormatter.formatCompactBadge(playbackState.activeStream, localItem)
    }
    val isLosslessBadge = localItem?.isLossless == true
    val metrics = rememberOsmaWindowMetrics()
    val haptics = LocalHapticFeedback.current
    val view = LocalView.current
    val dismissThresholdPx = with(LocalDensity.current) { 140.dp.toPx() }
    val bassEnergy by beatMonitor.bassEnergy.collectAsState()
    val waveBands by beatMonitor.waveBands.collectAsState()

    var showLyrics by remember { mutableStateOf(false) }
    var showOptionsSheet by remember { mutableStateOf(false) }
    var showLyricsOptionsSheet by remember { mutableStateOf(false) }
    var keepScreenOnInLyrics by remember { mutableStateOf(false) }
    var shareLyricsIndex by remember { mutableStateOf<Int?>(null) }
    var dragDownOffset by remember { mutableFloatStateOf(0f) }
    val animatedDragY by animateFloatAsState(targetValue = dragDownOffset, animationSpec = spring(), label = "player_drag_dismiss")

    DisposableEffect(showLyrics, keepScreenOnInLyrics) {
        if (showLyrics && keepScreenOnInLyrics) {
            view.keepScreenOn = true
        }
        onDispose { view.keepScreenOn = false }
    }

    val handleDoubleTapSeek: (Long) -> Unit = { deltaMs ->
        val next = (positionMsFlow.value + deltaMs).coerceIn(0L, playbackState.durationMs.coerceAtLeast(0L))
        onSeekTo(next)
    }

    val dragModifier = Modifier.pointerInput(Unit) {
        detectVerticalDragGestures(
            onDragEnd = {
                if (dragDownOffset >= dismissThresholdPx) {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    if (showLyrics) showLyrics = false else onCollapse()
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

    val lyricsPanel: @Composable () -> Unit = {
        KaraokeLyricsView(
            lyrics = extrasState.lyrics,
            isLoading = extrasState.isLoadingLyrics,
            positionMsFlow = positionMsFlow,
            isPlaying = playbackState.isPlaying,
            accentColor = palette.accent,
            offsetMs = extrasState.lyricsOffsetMs,
            isPerTrackOffset = extrasState.isPerTrackLyricsOffset,
            lyricsAppearance = extrasState.lyricsAppearance,
            translatedLines = extrasState.translatedLines,
            isTranslatingLyrics = extrasState.isTranslatingLyrics,
            showBuiltInHeader = false,
            onAdjustOffset = onAdjustLyricsOffset,
            onResetOffset = onResetLyricsOffset,
            onTogglePerTrackOffset = onTogglePerTrackLyricsOffset,
            onToggleRomanization = onToggleLyricsRomanization,
            onToggleTranslation = onToggleLyricsTranslation,
            onSelectTranslationLang = onSelectLyricsTranslationLang,
            onSelectFontSize = onSelectLyricsFontSize,
            onSelectFontWeight = onSelectLyricsFontWeight,
            onSelectAlignment = onSelectLyricsAlignment,
            onShareLyrics = { idx -> shareLyricsIndex = idx },
            onSeekTo = onSeekTo
        )
    }

    val controlsContent: @Composable () -> Unit = {
        NowPlayingControls(
            playbackState = playbackState,
            positionMsFlow = positionMsFlow,
            bufferedFractionFlow = bufferedFractionFlow,
            accentColor = palette.accent,
            onAccentColor = palette.onAccent,
            qualityBadge = qualityBadge,
            isLosslessBadge = isLosslessBadge,
            onQualityBadgeClick = onOpenTrackDetails,
            onTogglePlayPause = onTogglePlayPause,
            onSeekTo = onSeekTo,
            onSkipNext = onSkipNext,
            onSkipPrevious = onSkipPrevious,
            onToggleShuffle = onToggleShuffle,
            onCycleRepeat = onCycleRepeat
        )
    }

    val outputLabel = when {
        isCasting && !castDeviceName.isNullOrBlank() -> castDeviceName
        isCasting -> "Transmitiendo"
        else -> "Este teléfono"
    }

    val bottomPillsBar: @Composable () -> Unit = {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OsmaPillActionButton(
                label = "Letras",
                icon = Icons.Filled.Lyrics,
                isHighlighted = showLyrics,
                accentColor = palette.accent,
                onClick = { showLyrics = !showLyrics },
                modifier = Modifier.weight(1f)
            )
            OsmaPillActionButton(
                label = "Siguiente",
                icon = Icons.AutoMirrored.Filled.QueueMusic,
                onClick = onOpenQueue,
                modifier = Modifier.weight(1f)
            )
            OsmaPillActionButton(
                label = outputLabel,
                icon = if (isCasting) Icons.Filled.CastConnected else Icons.Filled.Headphones,
                isHighlighted = isCasting,
                accentColor = palette.accent,
                onClick = onOpenCastSheet,
                modifier = Modifier.weight(1f)
            )
        }
    }

    val syncBadgeText = when (extrasState.lyrics.syncType) {
        LyricsSyncType.SYLLABLE -> "Sílaba"
        LyricsSyncType.WORD -> "Palabra"
        LyricsSyncType.LINE -> "Sincronizada"
        LyricsSyncType.PLAIN -> "Sin sincr."
        LyricsSyncType.UNAVAILABLE -> null
    }

    Surface(
        modifier = modifier
            .fillMaxSize()
            .offset { IntOffset(0, animatedDragY.roundToInt()) },
        color = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            val isLiquidGlass = LocalLiquidGlassEnabled.current
            val isLightMode = isOsmaLightSurface()
            val isAmoledMode = LocalThemeSurfaceMode.current == ThemeSurfaceMode.AMOLED
            val playerBackdrop = rememberLayerBackdrop()
            AuroraBackdrop(
                palette = palette,
                style = backdropStyle,
                isPlaying = playbackState.isPlaying,
                bassEnergy = if (beatPulseEnabled) bassEnergy else 0f,
                isLightMode = isLightMode,
                isAmoledMode = isAmoledMode,
                baseBackgroundColor = MaterialTheme.colorScheme.background,
                modifier = if (isLiquidGlass) Modifier.layerBackdrop(playerBackdrop) else Modifier
            )

            CompositionLocalProvider(
                LocalLiquidGlassBackdrop provides if (isLiquidGlass) playerBackdrop else null
            ) {
            Crossfade(targetState = showLyrics, label = "player_vs_lyrics") { lyricsVisible ->
                if (metrics.useTwoPanePlayer && lyricsVisible) {
                    // Horizontal / Tablet con Letras (referencia imagen 3).
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .systemBarsPadding()
                            .padding(horizontal = 24.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(24.dp)
                    ) {
                        Column(
                            modifier = Modifier.weight(0.42f).fillMaxHeight(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                OsmaCircleIconButton(Icons.Filled.CloseFullscreen, "Volver al reproductor", { showLyrics = false }, size = 40.dp)
                                OsmaCircleIconButton(Icons.Filled.Tune, "Opciones de letra", { showLyricsOptionsSheet = true }, size = 40.dp)
                            }
                            ArtworkImage(
                                candidates = track.artworkFor(720),
                                contentDescription = track.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(210.dp)
                                    .clip(RoundedCornerShape(22.dp))
                                    .border(1.dp, osmaGlassBorderColor(), RoundedCornerShape(22.dp))
                            )
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(track.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(track.artistDisplay, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Spacer(modifier = Modifier.height(8.dp))
                                CompactTransportBar(
                                    playbackState = playbackState,
                                    positionMsFlow = positionMsFlow,
                                    accentColor = palette.accent,
                                    onAccentColor = palette.onAccent,
                                    onTogglePlayPause = onTogglePlayPause,
                                    onSeekTo = onSeekTo,
                                    onSkipNext = onSkipNext
                                )
                            }
                        }
                        Box(modifier = Modifier.weight(0.58f).fillMaxHeight()) {
                            lyricsPanel()
                        }
                    }
                } else if (lyricsVisible) {
                    // Vertical con Letras a pantalla completa (referencia imágenes 2 y 9).
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .systemBarsPadding()
                            .padding(horizontal = 18.dp, vertical = 10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().then(dragModifier),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OsmaCircleIconButton(Icons.Filled.KeyboardArrowDown, "Volver al reproductor", { showLyrics = false }, size = 40.dp)
                            ArtworkImage(
                                candidates = track.artworkFor(240),
                                contentDescription = track.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.size(38.dp).clip(RoundedCornerShape(9.dp))
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(track.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = track.artistDisplay,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    if (syncBadgeText != null) {
                                        Text(
                                            text = syncBadgeText,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(osmaGlassContainerColor())
                                                .padding(horizontal = 6.dp, vertical = 1.dp)
                                        )
                                    }
                                }
                            }
                            OsmaCircleIconButton(Icons.Filled.Tune, "Opciones de letra", { showLyricsOptionsSheet = true }, size = 40.dp)
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                            lyricsPanel()
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        CompactTransportBar(
                            playbackState = playbackState,
                            positionMsFlow = positionMsFlow,
                            accentColor = palette.accent,
                            onAccentColor = palette.onAccent,
                            onTogglePlayPause = onTogglePlayPause,
                            onSeekTo = onSeekTo,
                            onSkipNext = onSkipNext
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                    }
                } else if (metrics.useTwoPanePlayer) {
                    // Horizontal / Tablet Reproductor principal.
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .systemBarsPadding()
                            .padding(horizontal = 22.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(24.dp)
                    ) {
                        Column(
                            modifier = Modifier.weight(0.48f).fillMaxHeight(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().then(dragModifier),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OsmaCircleIconButton(Icons.Filled.KeyboardArrowDown, "Cerrar", onCollapse, size = 40.dp)
                                Spacer(modifier = Modifier.width(10.dp))
                                PlayerTopSubtitle(track = track, isLocal = localItem != null, modifier = Modifier.weight(1f))
                            }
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
                        }
                        Column(
                            modifier = Modifier.weight(0.52f).fillMaxHeight(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                OsmaCircleIconButton(Icons.Filled.MoreHoriz, "Más opciones", { showOptionsSheet = true }, size = 40.dp)
                            }
                            Column(
                                modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.Center
                            ) {
                                OfflineStatusBanner(banner = playbackState.connectivityBanner)
                                DownloadProgressBar(progress = activeDownloadProgress, accentColor = palette.accent)
                                TrackTitleHeartRow(
                                    track = track,
                                    isLiked = isLiked,
                                    accentColor = palette.accent,
                                    onToggleLike = { onToggleLike(track) },
                                    onOpenArtist = onOpenArtist
                                )
                                LiveLyricsPreviewLine(
                                    extrasState = extrasState,
                                    positionMsFlow = positionMsFlow,
                                    accentColor = palette.accent,
                                    onClick = { showLyrics = true }
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                controlsContent()
                                Spacer(modifier = Modifier.height(14.dp))
                                bottomPillsBar()
                            }
                        }
                    }
                } else {
                    // Vertical Reproductor principal (referencia imagen 6).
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
                            OsmaCircleIconButton(Icons.Filled.KeyboardArrowDown, "Cerrar", onCollapse, size = 42.dp)
                            PlayerTopSubtitle(track = track, isLocal = localItem != null, modifier = Modifier.weight(1f).padding(horizontal = 8.dp))
                            OsmaCircleIconButton(Icons.Filled.MoreHoriz, "Más opciones", { showOptionsSheet = true }, size = 42.dp)
                        }
                        OfflineStatusBanner(banner = playbackState.connectivityBanner)
                        DownloadProgressBar(progress = activeDownloadProgress, accentColor = palette.accent)

                        Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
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
                            Spacer(modifier = Modifier.height(6.dp))
                        }

                        TrackTitleHeartRow(
                            track = track,
                            isLiked = isLiked,
                            accentColor = palette.accent,
                            onToggleLike = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onToggleLike(track)
                            },
                            onOpenArtist = onOpenArtist
                        )
                        LiveLyricsPreviewLine(
                            extrasState = extrasState,
                            positionMsFlow = positionMsFlow,
                            accentColor = palette.accent,
                            onClick = { showLyrics = true }
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        controlsContent()
                        Spacer(modifier = Modifier.height(14.dp))
                        bottomPillsBar()
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                }
            }
            }
        }
    }

    if (showOptionsSheet) {
        NowPlayingOptionsSheet(
            track = track,
            isLiked = isLiked,
            isDownloaded = isDownloaded,
            equalizerEnabled = equalizerEnabled,
            isPinnedToSpeedDial = isPinnedToSpeedDial,
            accentColor = palette.accent,
            onDismiss = { showOptionsSheet = false },
            onPlayNext = { onPlayNext(track) },
            onAddToQueue = { onAddToQueue(track) },
            onAddToPlaylist = { onAddToPlaylist(track) },
            onToggleLike = { onToggleLike(track) },
            onOpenEqualizer = onOpenEqualizer,
            onOpenAudioTuning = onOpenAudioTuning,
            onOpenCastSheet = onOpenCastSheet,
            onOpenAlbum = track.album?.browseId?.let { { id -> onOpenAlbum(id) } },
            onOpenArtist = track.artists.firstOrNull()?.browseId?.let { { id -> onOpenArtist(id) } },
            onStartRadio = { onStartRadio(track) },
            onDownloadTrack = { onDownloadTrack(track) },
            onTogglePinSpeedDial = { onTogglePinSpeedDial(track) },
            onOpenTrackDetails = onOpenTrackDetails
        )
    }

    if (showLyricsOptionsSheet) {
        LyricsOptionsSheet(
            lyrics = extrasState.lyrics,
            appearance = extrasState.lyricsAppearance,
            offsetMs = extrasState.lyricsOffsetMs,
            isPerTrackOffset = extrasState.isPerTrackLyricsOffset,
            keepScreenOn = keepScreenOnInLyrics,
            accentColor = palette.accent,
            onToggleKeepScreenOn = { keepScreenOnInLyrics = it },
            onAdjustOffset = onAdjustLyricsOffset,
            onResetOffset = onResetLyricsOffset,
            onTogglePerTrackOffset = onTogglePerTrackLyricsOffset,
            onToggleRomanization = onToggleLyricsRomanization,
            onToggleTranslation = onToggleLyricsTranslation,
            onSelectTranslationLang = onSelectLyricsTranslationLang,
            onSelectFontSize = onSelectLyricsFontSize,
            onSelectFontWeight = onSelectLyricsFontWeight,
            onSelectAlignment = onSelectLyricsAlignment,
            onShareLyrics = { shareLyricsIndex = 0 },
            onDismiss = { showLyricsOptionsSheet = false }
        )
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
private fun PlayerTopSubtitle(track: Track, isLocal: Boolean, modifier: Modifier = Modifier) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = if (isLocal) "BIBLIOTECA LOCAL" else "REPRODUCIENDO DESDE",
            style = MaterialTheme.typography.labelSmall,
            letterSpacing = 1.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
        Text(
            text = track.album?.name?.takeIf { it.isNotBlank() } ?: track.artistDisplay,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun TrackTitleHeartRow(
    track: Track,
    isLiked: Boolean,
    accentColor: Color,
    onToggleLike: () -> Unit,
    onOpenArtist: (String) -> Unit
) {
    val artistBrowseId = track.artists.firstOrNull()?.browseId
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = track.artistDisplay,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = if (!artistBrowseId.isNullOrBlank()) Modifier.clickable { onOpenArtist(artistBrowseId) } else Modifier
            )
        }
        OsmaCircleIconButton(
            icon = if (isLiked) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
            contentDescription = "Me gusta",
            onClick = onToggleLike,
            size = 44.dp,
            iconSize = 22.dp,
            isHighlighted = isLiked,
            accentColor = accentColor
        )
    }
}

@Composable
private fun LiveLyricsPreviewLine(
    extrasState: PlaybackExtrasState,
    positionMsFlow: StateFlow<Long>,
    accentColor: Color,
    onClick: () -> Unit
) {
    val lines = extrasState.lyrics.lines
    if (lines.isEmpty()) return
    val posMs by positionMsFlow.collectAsState()
    val effectiveMs = (posMs + extrasState.lyricsOffsetMs).coerceAtLeast(0L)
    val previewLine = lines.lastOrNull { it.startMs >= 0L && effectiveMs >= it.startMs }?.text
        ?: lines.firstOrNull()?.text.orEmpty()
    if (previewLine.isBlank()) return

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Filled.Mic, contentDescription = null, tint = accentColor.copy(alpha = 0.85f), modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = previewLine,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun CompactTransportBar(
    playbackState: PlaybackState,
    positionMsFlow: StateFlow<Long>,
    accentColor: Color,
    onAccentColor: Color,
    onTogglePlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onSkipNext: () -> Unit
) {
    val posMs by positionMsFlow.collectAsState()
    val progress = if (playbackState.durationMs > 0L) (posMs.toFloat() / playbackState.durationMs.toFloat()).coerceIn(0f, 1f) else 0f
    var dragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }

    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        FilledIconButton(
            onClick = onTogglePlayPause,
            shape = CircleShape,
            colors = IconButtonDefaults.filledIconButtonColors(containerColor = accentColor, contentColor = onAccentColor),
            modifier = Modifier.size(48.dp)
        ) {
            if (playbackState.isResolving || playbackState.isBuffering) {
                CircularProgressIndicator(color = onAccentColor, strokeWidth = 2.5.dp, modifier = Modifier.size(20.dp))
            } else {
                Icon(if (playbackState.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(26.dp))
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            WavySlider(
                value = if (dragging) dragFraction else progress,
                onValueChange = { dragging = true; dragFraction = it },
                onValueChangeFinished = {
                    onSeekTo((dragFraction * playbackState.durationMs).toLong())
                    dragging = false
                },
                isPlaying = playbackState.isPlaying,
                accentColor = accentColor,
                waveAmplitude = 2.6.dp,
                waveLength = 18.dp,
                trackHeight = 3.dp,
                thumbRadius = 6.dp,
                modifier = Modifier.fillMaxWidth().height(26.dp)
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(formatMillis(if (dragging) (dragFraction * playbackState.durationMs).toLong() else posMs), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(formatMillis(playbackState.durationMs), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        OsmaCircleIconButton(Icons.Filled.SkipNext, "Siguiente", onSkipNext, size = 42.dp, iconSize = 22.dp)
    }
}
