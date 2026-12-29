package com.osma.app.ui.theme

import android.graphics.Bitmap
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.core.graphics.drawable.toBitmap
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.osma.app.domain.model.AccentColorPreset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

@Immutable
data class ArtworkThemePalette(
    val accent: Color = OsmaPrimary,
    val secondaryAccent: Color = Color(0xFF7B2FF7),
    val deepAmbient: Color = Color(0xFF1B1014),
    val surfaceTint: Color = Color(0xFF26181D),
    val onAccent: Color = Color.White,
    val isMonochrome: Boolean = false
) {
    fun adaptedForSurface(isLight: Boolean): ArtworkThemePalette {
        val safeAccent = accent.ensureContrastFor(isLight)
        val safeSecondary = secondaryAccent.ensureContrastFor(isLight)
        return copy(
            accent = safeAccent,
            secondaryAccent = safeSecondary,
            onAccent = contrastOnColor(safeAccent)
        )
    }

    companion object {
        fun fromPreset(preset: AccentColorPreset, isLight: Boolean): ArtworkThemePalette {
            val base = ArtworkThemePalette(
                accent = Color(preset.primaryArgb),
                secondaryAccent = Color(preset.secondaryArgb),
                deepAmbient = Color(preset.deepAmbientArgb),
                surfaceTint = Color(preset.surfaceTintArgb),
                onAccent = contrastOnColor(Color(preset.primaryArgb)),
                isMonochrome = preset.isMonochrome
            )
            return base.adaptedForSurface(isLight)
        }

        fun fromColorScheme(scheme: ColorScheme, isLight: Boolean): ArtworkThemePalette {
            val base = ArtworkThemePalette(
                accent = scheme.primary,
                secondaryAccent = scheme.secondary,
                deepAmbient = if (isLight) scheme.background else scheme.surface,
                surfaceTint = scheme.surfaceVariant,
                onAccent = scheme.onPrimary,
                isMonochrome = false
            )
            return base.adaptedForSurface(isLight)
        }
    }
}

private val DefaultArtworkPalette = ArtworkThemePalette()

internal val MonochromeArtworkPalette = ArtworkThemePalette(
    accent = Color(0xFFEAECEF),
    secondaryAccent = Color(0xFF9EA3AE),
    deepAmbient = Color(0xFF101114),
    surfaceTint = Color(0xFF1C1E22),
    onAccent = Color(0xFF0D0E12),
    isMonochrome = true
)

/**
 * Extrae una paleta ambiental multi-capa desde la portada (incluyendo detección real
 * de portadas en blanco y negro / escala de grises) con transiciones suaves.
 */
@Composable
fun rememberArtworkPalette(artworkUrl: String?): ArtworkThemePalette {
    val context = LocalContext.current
    // Sin clave artworkUrl para conservar la paleta previa hasta extraer la nueva y evitar parpadeo.
    var target by remember { mutableStateOf(DefaultArtworkPalette) }

    LaunchedEffect(artworkUrl) {
        if (artworkUrl.isNullOrBlank()) {
            target = DefaultArtworkPalette
            return@LaunchedEffect
        }
        val extracted = withContext(Dispatchers.IO) {
            runCatching {
                val request = ImageRequest.Builder(context)
                    .data(artworkUrl)
                    .size(64)
                    .allowHardware(false)
                    .build()
                val result = context.imageLoader.execute(request) as? SuccessResult ?: return@runCatching null
                val bitmap = result.drawable.toBitmap(64, 64, Bitmap.Config.ARGB_8888)
                withContext(Dispatchers.Default) { extractPalette(bitmap) }
            }.getOrNull()
        }
        target = extracted ?: DefaultArtworkPalette
    }

    val spec = tween<Color>(durationMillis = 850, easing = FastOutSlowInEasing)
    val accent by animateColorAsState(target.accent, spec, label = "palette_accent")
    val secondary by animateColorAsState(target.secondaryAccent, spec, label = "palette_secondary")
    val deepAmbient by animateColorAsState(target.deepAmbient, spec, label = "palette_ambient")
    val surfaceTint by animateColorAsState(target.surfaceTint, spec, label = "palette_surface")
    val onAccent by animateColorAsState(contrastOnColor(target.accent), spec, label = "palette_on_accent")

    return ArtworkThemePalette(
        accent = accent,
        secondaryAccent = secondary,
        deepAmbient = deepAmbient,
        surfaceTint = surfaceTint,
        onAccent = onAccent,
        isMonochrome = target.isMonochrome
    )
}

@Composable
fun rememberArtworkAccentColor(artworkUrl: String?): Color =
    rememberArtworkPalette(artworkUrl).accent

private fun extractPalette(bitmap: Bitmap): ArtworkThemePalette {
    val pixels = IntArray(bitmap.width * bitmap.height)
    bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
    return extractPaletteFromArgbPixels(pixels)
}

/**
 * Versión pura en Kotlin para pruebas JVM y ejecución nativa en Android sin depender de
 * `android.graphics.Color`. Detecta portadas acromáticas (blanco y negro) con precisión.
 */
internal fun extractPaletteFromArgbPixels(pixels: IntArray): ArtworkThemePalette {
    if (pixels.isEmpty()) return MonochromeArtworkPalette
    val buckets = FloatArray(12)
    val hueSums = FloatArray(12)
    val satSums = FloatArray(12)
    val counts = IntArray(12)
    val hsv = FloatArray(3)
    var totalPixels = 0
    var chromaticPixels = 0

    val step = if (pixels.size > 1600) 2 else 1
    var index = 0
    while (index < pixels.size) {
        val argb = pixels[index]
        val alpha = (argb ushr 24) and 0xFF
        if (alpha >= 200) {
            rgbToHsvPure(argb, hsv)
            totalPixels += 1
            val sat = hsv[1]
            val value = hsv[2]
            val score = sat * value
            if (sat >= 0.18f && value >= 0.14f && score >= 0.11f) {
                chromaticPixels += 1
                val bin = ((hsv[0] / 30f).toInt()).coerceIn(0, 11)
                buckets[bin] += score
                hueSums[bin] += hsv[0]
                satSums[bin] += sat
                counts[bin] += 1
            }
        }
        index += step
    }

    if (totalPixels == 0 || chromaticPixels.toFloat() / totalPixels < 0.055f) {
        return MonochromeArtworkPalette
    }

    val ranked = buckets.indices
        .filter { bin -> counts[bin].toFloat() / totalPixels >= 0.025f && counts[bin] > 0 }
        .sortedByDescending { buckets[it] }

    if (ranked.isEmpty()) return MonochromeArtworkPalette

    val primaryBin = ranked[0]
    val primaryHue = hueSums[primaryBin] / counts[primaryBin]
    val primarySat = (satSums[primaryBin] / counts[primaryBin]).coerceIn(0.24f, 0.88f)
    val accent = Color(hsvToArgbPure(primaryHue, primarySat, 0.90f))

    val secondaryBin = ranked.firstOrNull { bin ->
        bin != primaryBin && abs(bin - primaryBin) !in listOf(0, 1, 11)
    }
    val secondaryHue = if (secondaryBin != null) {
        hueSums[secondaryBin] / counts[secondaryBin]
    } else {
        (primaryHue + 36f) % 360f
    }
    val secondarySat = if (secondaryBin != null) {
        (satSums[secondaryBin] / counts[secondaryBin]).coerceIn(0.22f, 0.82f)
    } else {
        (primarySat * 0.82f).coerceIn(0.20f, 0.78f)
    }
    val secondaryAccent = Color(hsvToArgbPure(secondaryHue, secondarySat, 0.78f))
    val deepAmbient = Color(hsvToArgbPure(primaryHue, (primarySat * 0.68f).coerceIn(0.18f, 0.60f), 0.17f))
    val surfaceTint = Color(hsvToArgbPure(primaryHue, (primarySat * 0.46f).coerceIn(0.14f, 0.40f), 0.23f))

    return ArtworkThemePalette(
        accent = accent,
        secondaryAccent = secondaryAccent,
        deepAmbient = deepAmbient,
        surfaceTint = surfaceTint,
        onAccent = contrastOnColor(accent),
        isMonochrome = false
    )
}

/**
 * Ajusta el brillo de un acento manteniendo su matiz (o neutralidad monocroma) para
 * garantizar contraste legible tanto en modo claro como en fondos oscuros/AMOLED.
 * Vive aquí (sin referencia a `Backdrop`) para poder probarse en JVM JDK 17.
 */
fun Color.ensureContrastFor(isLightSurface: Boolean): Color {
    val hsv = FloatArray(3)
    rgbToHsvPure(toArgb(), hsv)
    val isNeutral = hsv[1] < 0.08f
    return if (isLightSurface) {
        if (isNeutral) {
            if (luminance() > 0.25f) Color(0xFF1E2129) else this
        } else {
            val targetVal = hsv[2].coerceAtMost(0.62f)
            val targetSat = hsv[1].coerceAtLeast(0.45f).coerceAtMost(0.92f)
            val candidate = Color(hsvToArgbPure(hsv[0], targetSat, targetVal))
            if (candidate.luminance() > 0.42f) {
                Color(hsvToArgbPure(hsv[0], targetSat, (targetVal * 0.72f).coerceIn(0.28f, 0.56f)))
            } else {
                candidate
            }
        }
    } else {
        if (isNeutral) {
            if (luminance() < 0.65f) Color(0xFFEAECEF) else this
        } else if (luminance() < 0.20f) {
            val targetVal = hsv[2].coerceAtLeast(0.76f)
            Color(hsvToArgbPure(hsv[0], hsv[1].coerceAtMost(0.86f), targetVal))
        } else {
            this
        }
    }
}

fun contrastOnColor(background: Color): Color =
    if (background.luminance() > 0.52f) Color(0xFF0E1015) else Color.White

internal fun rgbToHsvPure(argb: Int, out: FloatArray) {
    val r = ((argb ushr 16) and 0xFF) / 255f
    val g = ((argb ushr 8) and 0xFF) / 255f
    val b = (argb and 0xFF) / 255f
    val maxVal = max(r, max(g, b))
    val minVal = min(r, min(g, b))
    val delta = maxVal - minVal

    val h = when {
        delta == 0f -> 0f
        maxVal == r -> 60f * (((g - b) / delta) % 6f)
        maxVal == g -> 60f * (((b - r) / delta) + 2f)
        else -> 60f * (((r - g) / delta) + 4f)
    }.let { if (it < 0f) it + 360f else it }

    val s = if (maxVal == 0f) 0f else delta / maxVal
    out[0] = h
    out[1] = s
    out[2] = maxVal
}

internal fun hsvToArgbPure(hue: Float, sat: Float, value: Float): Int {
    val h = ((hue % 360f) + 360f) % 360f
    val s = sat.coerceIn(0f, 1f)
    val v = value.coerceIn(0f, 1f)
    val c = v * s
    val x = c * (1f - abs((h / 60f) % 2f - 1f))
    val m = v - c
    val (r1, g1, b1) = when {
        h < 60f -> Triple(c, x, 0f)
        h < 120f -> Triple(x, c, 0f)
        h < 180f -> Triple(0f, c, x)
        h < 240f -> Triple(0f, x, c)
        h < 300f -> Triple(x, 0f, c)
        else -> Triple(c, 0f, x)
    }
    val r = ((r1 + m) * 255f).toInt().coerceIn(0, 255)
    val g = ((g1 + m) * 255f).toInt().coerceIn(0, 255)
    val b = ((b1 + m) * 255f).toInt().coerceIn(0, 255)
    return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
}
