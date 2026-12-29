package com.osma.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.util.lerp
import com.osma.app.domain.model.Track
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlin.math.absoluteValue

/**
 * Carrusel horizontal acotado con reaccion fisica al Play/Pausa, pulso real al beat/bass
 * (configurable en Ajustes) y doble toque izquierda/derecha para saltar -10s / +10s.
 */
@Composable
fun SwipeableCoverPager(
    queue: List<Track>,
    currentIndex: Int,
    accentColor: Color,
    onSelectQueueIndex: (Int) -> Unit,
    isPlaying: Boolean = true,
    beatPulseEnabled: Boolean = true,
    bassEnergy: Float = 0f,
    onDoubleTapSeek: (Long) -> Unit = {},
    modifier: Modifier = Modifier
) {
    if (queue.isEmpty() || currentIndex !in queue.indices) return

    val haptics = LocalHapticFeedback.current
    val pagerState = rememberPagerState(initialPage = currentIndex, pageCount = { queue.size })
    val latestIndex by rememberUpdatedState(currentIndex)
    val latestQueueSize by rememberUpdatedState(queue.size)
    val latestOnSelect by rememberUpdatedState(onSelectQueueIndex)
    val latestOnDoubleTapSeek by rememberUpdatedState(onDoubleTapSeek)
    var seekBadgeText by remember { mutableStateOf<String?>(null) }
    var userInitiatedDrag by remember { mutableStateOf(false) }
    val activeTrackId = queue.getOrNull(currentIndex)?.id
    val coverBurst = remember { Animatable(0f) }

    LaunchedEffect(activeTrackId) {
        if (activeTrackId == null) return@LaunchedEffect
        coverBurst.snapTo(1f)
        coverBurst.animateTo(0f, tween(durationMillis = 680, easing = FastOutSlowInEasing))
    }

    LaunchedEffect(seekBadgeText) {
        if (seekBadgeText != null) {
            delay(650L)
            seekBadgeText = null
        }
    }

    LaunchedEffect(pagerState.interactionSource) {
        pagerState.interactionSource.interactions.collect { interaction ->
            if (interaction is DragInteraction.Start) {
                userInitiatedDrag = true
            }
        }
    }

    // No incluir queue.size en la key para que Smart Shuffle/Autoplay no cancelen la animacion.
    LaunchedEffect(currentIndex) {
        if (currentIndex in queue.indices && pagerState.settledPage != currentIndex && !pagerState.isScrollInProgress) {
            userInitiatedDrag = false
            if ((pagerState.currentPage - currentIndex).absoluteValue > 1) {
                pagerState.scrollToPage(currentIndex)
            } else {
                pagerState.animateScrollToPage(currentIndex)
            }
        }
    }

    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage to pagerState.isScrollInProgress }
            .distinctUntilChanged()
            .collect { (settled, scrolling) ->
                if (!scrolling && userInitiatedDrag && settled in 0 until latestQueueSize && settled != latestIndex) {
                    userInitiatedDrag = false
                    latestOnSelect(settled)
                } else if (!scrolling) {
                    userInitiatedDrag = false
                }
            }
    }

    val playPauseScale by animateFloatAsState(
        targetValue = if (isPlaying) 1f else 0.91f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMediumLow),
        label = "cover_play_pause_scale"
    )
    val activeBeat = if (beatPulseEnabled && isPlaying) bassEnergy.coerceIn(0f, 1f) else 0f
    val beatScale = 1f + (activeBeat * 0.085f)
    val dynamicElevation by animateDpAsState(
        targetValue = if (isPlaying) (16 + activeBeat * 18).dp else 8.dp,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "cover_elevation"
    )

    HorizontalPager(
        state = pagerState,
        modifier = modifier
            .fillMaxSize()
            .clipToBounds()
    ) { page ->
        val item = queue[page]
        val signedOffset = (pagerState.currentPage - page) + pagerState.currentPageOffsetFraction
        val pageOffset = signedOffset.absoluteValue.coerceIn(0f, 1f)
        val pagerScale = lerp(1f, 0.88f, pageOffset)
        val alpha = lerp(1f, 0.58f, pageOffset)
        val burstValue = if (page == currentIndex) coverBurst.value else 0f
        val popScale = 1f - (0.05f * burstValue)
        val tiltY = (signedOffset * -12f).coerceIn(-16f, 16f)
        val combinedScale = if (page == currentIndex) pagerScale * playPauseScale * beatScale * popScale else pagerScale

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTapGestures(
                        onDoubleTap = { offset ->
                            val isRight = offset.x >= size.width / 2f
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            if (isRight) {
                                latestOnDoubleTapSeek(10_000L)
                                seekBadgeText = "+10 s"
                            } else {
                                latestOnDoubleTapSeek(-10_000L)
                                seekBadgeText = "-10 s"
                            }
                        }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            val coverSize = min(maxWidth * 0.82f, maxHeight * 0.88f).coerceAtLeast(96.dp)
            if (page == currentIndex && (burstValue > 0.01f || activeBeat > 0.02f)) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val radius = (size.minDimension * (0.48f + 0.14f * (1f - burstValue) + 0.08f * activeBeat))
                    val glowAlpha = (0.42f * burstValue + 0.18f * activeBeat).coerceIn(0f, 0.55f)
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(accentColor.copy(alpha = glowAlpha), Color.Transparent),
                            center = center,
                            radius = radius
                        ),
                        radius = radius,
                        center = center
                    )
                }
            }
            ArtworkImage(
                candidates = item.artworkFor(1080),
                contentDescription = item.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(coverSize)
                    .graphicsLayer {
                        scaleX = combinedScale
                        scaleY = combinedScale
                        rotationY = tiltY
                        cameraDistance = 14f * density
                        this.alpha = alpha
                    }
                    .shadow(
                        elevation = dynamicElevation,
                        shape = RoundedCornerShape(22.dp),
                        ambientColor = accentColor,
                        spotColor = accentColor
                    )
                    .clip(RoundedCornerShape(22.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            )
            AnimatedVisibility(
                visible = seekBadgeText != null && page == currentIndex,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.Black.copy(alpha = 0.72f))
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = seekBadgeText.orEmpty(),
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White
                    )
                }
            }
        }
    }
}
