package com.osma.app.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.osma.app.domain.model.PlayerBackdropStyle
import com.osma.app.ui.theme.ArtworkThemePalette
import com.osma.app.ui.theme.OsmaBackground
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Fondo animado acelerado por GPU (cero recomposiciones de layout) con 3 orbes derivados
 * de la paleta de portada que respiran sutilmente con la energia del bajo.
 */
@Composable
fun AuroraBackdrop(
    palette: ArtworkThemePalette,
    style: PlayerBackdropStyle,
    isPlaying: Boolean,
    bassEnergy: Float,
    modifier: Modifier = Modifier,
    isLightMode: Boolean = false,
    isAmoledMode: Boolean = false,
    baseBackgroundColor: Color = OsmaBackground
) {
    if (style == PlayerBackdropStyle.PURE_AMOLED || (isAmoledMode && style == PlayerBackdropStyle.STATIC_GRADIENT)) {
        Canvas(modifier = modifier.fillMaxSize()) {
            drawRect(if (isLightMode) baseBackgroundColor else Color.Black)
        }
        return
    }
    if (style == PlayerBackdropStyle.STATIC_GRADIENT) {
        Canvas(modifier = modifier.fillMaxSize()) {
            drawRect(
                brush = Brush.verticalGradient(
                    colors = if (isLightMode) {
                        listOf(
                            palette.accent.copy(alpha = 0.20f),
                            palette.secondaryAccent.copy(alpha = 0.10f),
                            baseBackgroundColor
                        )
                    } else {
                        listOf(
                            palette.accent.copy(alpha = 0.38f),
                            palette.secondaryAccent.copy(alpha = 0.16f),
                            palette.deepAmbient,
                            baseBackgroundColor
                        )
                    }
                )
            )
        }
        return
    }

    val transition = rememberInfiniteTransition(label = "aurora_orbs")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 16_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "aurora_phase"
    )
    val pulse = if (isPlaying) bassEnergy * (if (isLightMode) 0.08f else 0.14f) else 0f
    val canvasBase = when {
        isLightMode -> baseBackgroundColor
        isAmoledMode -> Color.Black
        else -> palette.deepAmbient.copy(alpha = 0.96f)
    }
    val orb1Alpha = when {
        isLightMode -> 0.22f
        isAmoledMode -> 0.28f
        else -> 0.46f
    }
    val orb2Alpha = when {
        isLightMode -> 0.15f
        isAmoledMode -> 0.20f
        else -> 0.34f
    }
    val orb3Alpha = when {
        isLightMode -> 0.10f
        isAmoledMode -> 0.10f
        else -> 0.22f
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        drawRect(canvasBase)
        val w = size.width
        val h = size.height
        val baseR = maxOf(w, h) * (0.58f + pulse)

        val orb1 = Offset(w * (0.28f + 0.16f * sin(phase)), h * (0.22f + 0.10f * cos(phase)))
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(palette.accent.copy(alpha = orb1Alpha + pulse), Color.Transparent),
                center = orb1,
                radius = baseR
            ),
            radius = baseR,
            center = orb1
        )

        val orb2 = Offset(w * (0.76f + 0.14f * cos(phase * 1.2f)), h * (0.48f + 0.14f * sin(phase)))
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(palette.secondaryAccent.copy(alpha = orb2Alpha + pulse * 0.6f), Color.Transparent),
                center = orb2,
                radius = baseR * 0.92f
            ),
            radius = baseR * 0.92f,
            center = orb2
        )

        val orb3 = Offset(w * (0.42f + 0.18f * sin(phase * 0.7f)), h * (0.85f + 0.06f * cos(phase)))
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(palette.accent.copy(alpha = orb3Alpha), Color.Transparent),
                center = orb3,
                radius = baseR * 0.75f
            ),
            radius = baseR * 0.75f,
            center = orb3
        )
        drawRect(
            brush = Brush.verticalGradient(
                colors = if (isLightMode) {
                    listOf(Color.Transparent, Color.White.copy(alpha = 0.28f))
                } else {
                    listOf(Color.Transparent, Color.Black.copy(alpha = if (isAmoledMode) 0.72f else 0.48f))
                }
            )
        )
    }
}

/**
 * Visualizador simetrico de 16 barras alimentado por energia PCM real del audio activo.
 */
@Composable
fun AudioWaveVisualizer(
    bands: List<Float>,
    accentColor: Color,
    isPlaying: Boolean,
    modifier: Modifier = Modifier
) {
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(34.dp)
    ) {
        if (bands.isEmpty()) return@Canvas
        val count = bands.size
        val gap = 6.dp.toPx()
        val barWidth = ((size.width - gap * (count - 1)) / count).coerceAtLeast(3.dp.toPx())
        val totalWidth = barWidth * count + gap * (count - 1)
        val startX = (size.width - totalWidth) / 2f
        val maxH = size.height

        bands.forEachIndexed { idx, rawEnergy ->
            val energy = if (isPlaying) rawEnergy.coerceIn(0.08f, 1f) else 0.08f
            val barH = maxH * energy
            val x = startX + idx * (barWidth + gap)
            val y = (maxH - barH) / 2f
            drawRoundRect(
                color = accentColor.copy(alpha = 0.45f + energy * 0.55f),
                topLeft = Offset(x, y),
                size = Size(barWidth, barH),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }
    }
}

/**
 * Mini indicador animado de 3 barras para resaltar la cancion en reproduccion.
 */
@Composable
fun PlayingEqualizerBars(
    accentColor: Color,
    isPlaying: Boolean,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "eq_bars")
    val b1 by transition.animateFloat(
        initialValue = 0.25f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(420), RepeatMode.Reverse),
        label = "eq_b1"
    )
    val b2 by transition.animateFloat(
        initialValue = 0.9f, targetValue = 0.3f,
        animationSpec = infiniteRepeatable(tween(520), RepeatMode.Reverse),
        label = "eq_b2"
    )
    val b3 by transition.animateFloat(
        initialValue = 0.35f, targetValue = 0.85f,
        animationSpec = infiniteRepeatable(tween(360), RepeatMode.Reverse),
        label = "eq_b3"
    )

    Canvas(modifier = modifier.size(width = 14.dp, height = 14.dp)) {
        val heights = if (isPlaying) listOf(b1, b2, b3) else listOf(0.28f, 0.45f, 0.28f)
        val barW = size.width / 5f
        heights.forEachIndexed { idx, frac ->
            val h = size.height * frac
            val x = idx * (barW * 2f)
            drawRoundRect(
                color = accentColor,
                topLeft = Offset(x, size.height - h),
                size = Size(barW, h),
                cornerRadius = CornerRadius(barW / 2f, barW / 2f)
            )
        }
    }
}
