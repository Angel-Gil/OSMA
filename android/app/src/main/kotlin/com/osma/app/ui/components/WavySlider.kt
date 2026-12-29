package com.osma.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.sin

private const val TWO_PI = (2.0 * PI).toFloat()
private const val DEFAULT_WAVE_SPEED_RAD_PER_SEC = 5.4f
private const val SAMPLE_STEP_PX = 3f
private const val END_TAPER_MIN_PX = 16f

/**
 * Slider interactivo con progreso senoidal animado solo mientras se reproduce audio.
 */
@Composable
fun WavySlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    isPlaying: Boolean,
    accentColor: Color,
    modifier: Modifier = Modifier,
    bufferedFraction: Float = 0f,
    inactiveTrackColor: Color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.16f),
    waveAmplitude: Dp = 3.2.dp,
    waveLength: Dp = 22.dp,
    trackHeight: Dp = 3.5.dp,
    thumbRadius: Dp = 7.dp,
    enabled: Boolean = true
) {
    val clampedValue = value.coerceIn(0f, 1f)
    val clampedBuffered = bufferedFraction.coerceIn(0f, 1f)
    val waveScale by animateFloatAsState(
        targetValue = if (isPlaying && enabled) 1f else 0f,
        animationSpec = tween(durationMillis = 350),
        label = "wavy_slider_scale"
    )
    var phaseRad by remember { mutableFloatStateOf(0f) }
    var isDragging by remember { mutableStateOf(false) }
    val thumbScale by animateFloatAsState(
        targetValue = if (isDragging) 1.28f else 1f,
        animationSpec = tween(durationMillis = 150),
        label = "wavy_thumb_scale"
    )
    val latestOnValueChange by rememberUpdatedState(onValueChange)
    val latestOnFinished by rememberUpdatedState(onValueChangeFinished)

    LaunchedEffect(isPlaying, enabled) {
        if (!isPlaying || !enabled) return@LaunchedEffect
        var lastNanos = 0L
        while (true) {
            withFrameNanos { frameNanos ->
                if (lastNanos != 0L) {
                    val deltaSec = ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                    phaseRad = (phaseRad + deltaSec * DEFAULT_WAVE_SPEED_RAD_PER_SEC) % TWO_PI
                }
                lastNanos = frameNanos
            }
        }
    }

    val wavePath = remember { Path() }
    val bufferedColor = accentColor.copy(alpha = 0.35f)
    val thumbRingColor = Color.White.copy(alpha = 0.25f)

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(34.dp)
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectTapGestures { offset ->
                    val padPx = thumbRadius.toPx()
                    val usableWidth = (size.width - padPx * 2f).coerceAtLeast(1f)
                    val fraction = ((offset.x - padPx) / usableWidth).coerceIn(0f, 1f)
                    latestOnValueChange(fraction)
                    latestOnFinished()
                }
            }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        isDragging = true
                        val padPx = thumbRadius.toPx()
                        val usableWidth = (size.width - padPx * 2f).coerceAtLeast(1f)
                        latestOnValueChange(((offset.x - padPx) / usableWidth).coerceIn(0f, 1f))
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        val padPx = thumbRadius.toPx()
                        val usableWidth = (size.width - padPx * 2f).coerceAtLeast(1f)
                        latestOnValueChange(((change.position.x - padPx) / usableWidth).coerceIn(0f, 1f))
                    },
                    onDragEnd = {
                        isDragging = false
                        latestOnFinished()
                    },
                    onDragCancel = {
                        isDragging = false
                        latestOnFinished()
                    }
                )
            }
    ) {
        val padPx = thumbRadius.toPx()
        val startX = padPx
        val endX = (size.width - padPx).coerceAtLeast(startX)
        val usableWidth = (endX - startX).coerceAtLeast(1f)
        val centerY = size.height / 2f
        val strokePx = trackHeight.toPx()
        val activeEndX = startX + usableWidth * clampedValue
        val bufferedEndX = startX + usableWidth * clampedBuffered

        drawLine(
            color = inactiveTrackColor,
            start = Offset(startX, centerY),
            end = Offset(endX, centerY),
            strokeWidth = strokePx,
            cap = StrokeCap.Round
        )

        if (clampedBuffered > clampedValue) {
            drawLine(
                color = bufferedColor,
                start = Offset(activeEndX, centerY),
                end = Offset(bufferedEndX, centerY),
                strokeWidth = strokePx,
                cap = StrokeCap.Round
            )
        }

        if (activeEndX > startX) {
            drawWavySegment(
                path = wavePath,
                startX = startX,
                endX = activeEndX,
                centerY = centerY,
                amplitudePx = waveAmplitude.toPx() * waveScale,
                wavelengthPx = waveLength.toPx().coerceAtLeast(4f),
                phaseRad = phaseRad,
                strokeWidthPx = strokePx,
                color = accentColor,
                taperEnd = true
            )
        }

        val currentThumbRadius = padPx * thumbScale
        drawCircle(
            color = accentColor,
            radius = currentThumbRadius,
            center = Offset(activeEndX, centerY)
        )
        drawCircle(
            color = thumbRingColor,
            radius = currentThumbRadius,
            center = Offset(activeEndX, centerY),
            style = Stroke(width = 1.dp.toPx())
        )
    }
}

/**
 * Barra de progreso compacta con onda animada para el mini reproductor.
 */
@Composable
fun WavyProgressBar(
    progress: Float,
    isPlaying: Boolean,
    accentColor: Color,
    modifier: Modifier = Modifier,
    inactiveTrackColor: Color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f),
    waveAmplitude: Dp = 1.8.dp,
    waveLength: Dp = 16.dp,
    trackHeight: Dp = 2.2.dp
) {
    val clampedProgress = progress.coerceIn(0f, 1f)
    val waveScale by animateFloatAsState(
        targetValue = if (isPlaying) 1f else 0f,
        animationSpec = tween(durationMillis = 350),
        label = "wavy_progress_scale"
    )
    var phaseRad by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(isPlaying) {
        if (!isPlaying) return@LaunchedEffect
        var lastNanos = 0L
        while (true) {
            withFrameNanos { frameNanos ->
                if (lastNanos != 0L) {
                    val deltaSec = ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                    phaseRad = (phaseRad + deltaSec * DEFAULT_WAVE_SPEED_RAD_PER_SEC) % TWO_PI
                }
                lastNanos = frameNanos
            }
        }
    }

    val wavePath = remember { Path() }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(7.dp)
    ) {
        val centerY = size.height / 2f
        val strokePx = trackHeight.toPx()
        val startX = strokePx / 2f
        val endX = (size.width - strokePx / 2f).coerceAtLeast(startX)
        val activeEndX = startX + (endX - startX) * clampedProgress

        drawLine(
            color = inactiveTrackColor,
            start = Offset(startX, centerY),
            end = Offset(endX, centerY),
            strokeWidth = strokePx,
            cap = StrokeCap.Round
        )

        if (activeEndX > startX) {
            drawWavySegment(
                path = wavePath,
                startX = startX,
                endX = activeEndX,
                centerY = centerY,
                amplitudePx = waveAmplitude.toPx() * waveScale,
                wavelengthPx = waveLength.toPx().coerceAtLeast(4f),
                phaseRad = phaseRad,
                strokeWidthPx = strokePx,
                color = accentColor,
                taperEnd = true
            )
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawWavySegment(
    path: Path,
    startX: Float,
    endX: Float,
    centerY: Float,
    amplitudePx: Float,
    wavelengthPx: Float,
    phaseRad: Float,
    strokeWidthPx: Float,
    color: Color,
    taperEnd: Boolean
) {
    if (amplitudePx <= 0.15f) {
        drawLine(
            color = color,
            start = Offset(startX, centerY),
            end = Offset(endX, centerY),
            strokeWidth = strokeWidthPx,
            cap = StrokeCap.Round
        )
        return
    }

    val length = endX - startX
    val taperWindow = (wavelengthPx * 0.55f).coerceAtLeast(END_TAPER_MIN_PX).coerceAtMost(length * 0.5f)
    path.reset()
    path.moveTo(startX, centerY)

    var x = startX + SAMPLE_STEP_PX
    while (x < endX) {
        val distStart = x - startX
        val distEnd = endX - x
        val startTaper = if (taperWindow > 0f) (distStart / taperWindow).coerceIn(0f, 1f) else 1f
        val endTaper = if (taperEnd && taperWindow > 0f) (distEnd / taperWindow).coerceIn(0f, 1f) else 1f
        val y = centerY + sin((distStart / wavelengthPx) * TWO_PI - phaseRad) * amplitudePx * startTaper * endTaper
        path.lineTo(x, y)
        x += SAMPLE_STEP_PX
    }
    path.lineTo(endX, centerY)

    drawPath(
        path = path,
        color = color,
        style = Stroke(
            width = strokeWidthPx,
            cap = StrokeCap.Round,
            join = StrokeJoin.Round
        )
    )
}
