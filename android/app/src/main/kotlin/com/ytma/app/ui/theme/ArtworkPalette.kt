package com.ytma.app.ui.theme

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.core.graphics.drawable.toBitmap
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Immutable
data class ArtworkThemePalette(
    val accent: Color = YtmaPrimary,
    val secondaryAccent: Color = Color(0xFF7B2FF7),
    val deepAmbient: Color = Color(0xFF1B1014),
    val surfaceTint: Color = Color(0xFF26181D),
    val onAccent: Color = Color.White
)

private val DefaultArtworkPalette = ArtworkThemePalette()

/**
 * Extrae una paleta ambiental multi-capa desde la portada (dos acentos HSV, fondo profundo
 * y tinte de superficie) con transiciones suaves entre canciones.
 */
@Composable
fun rememberArtworkPalette(artworkUrl: String?): ArtworkThemePalette {
    val context = LocalContext.current
    var target by remember(artworkUrl) { mutableStateOf(DefaultArtworkPalette) }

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

    val spec = tween<Color>(durationMillis = 600)
    val accent by animateColorAsState(target.accent, spec, label = "palette_accent")
    val secondary by animateColorAsState(target.secondaryAccent, spec, label = "palette_secondary")
    val deepAmbient by animateColorAsState(target.deepAmbient, spec, label = "palette_ambient")
    val surfaceTint by animateColorAsState(target.surfaceTint, spec, label = "palette_surface")
    val onAccent = if (accent.luminance() > 0.55f) Color(0xFF0A0A0E) else Color.White

    return ArtworkThemePalette(
        accent = accent,
        secondaryAccent = secondary,
        deepAmbient = deepAmbient,
        surfaceTint = surfaceTint,
        onAccent = onAccent
    )
}

@Composable
fun rememberArtworkAccentColor(artworkUrl: String?): Color =
    rememberArtworkPalette(artworkUrl).accent

private fun extractPalette(bitmap: Bitmap): ArtworkThemePalette {
    val buckets = FloatArray(12)
    val hueSums = FloatArray(12)
    val satSums = FloatArray(12)
    val counts = IntArray(12)
    val hsv = FloatArray(3)
    var totalPixels = 0

    for (y in 0 until bitmap.height step 2) {
        for (x in 0 until bitmap.width step 2) {
            AndroidColor.colorToHSV(bitmap.getPixel(x, y), hsv)
            totalPixels += 1
            val score = hsv[1] * hsv[2]
            if (score > 0.10f && hsv[2] > 0.15f) {
                val bin = ((hsv[0] / 30f).toInt()).coerceIn(0, 11)
                buckets[bin] += score
                hueSums[bin] += hsv[0]
                satSums[bin] += hsv[1]
                counts[bin] += 1
            }
        }
    }

    val ranked = buckets.indices
        .filter { bin -> totalPixels > 0 && counts[bin].toFloat() / totalPixels >= 0.012f && counts[bin] > 0 }
        .sortedByDescending { buckets[it] }

    if (ranked.isEmpty()) return DefaultArtworkPalette

    val primaryBin = ranked[0]
    val primaryHue = hueSums[primaryBin] / counts[primaryBin]
    val primarySat = (satSums[primaryBin] / counts[primaryBin]).coerceIn(0.48f, 0.88f)
    val accent = Color(AndroidColor.HSVToColor(floatArrayOf(primaryHue, primarySat, 0.90f)))

    val secondaryBin = ranked.firstOrNull { bin ->
        bin != primaryBin && kotlin.math.abs(bin - primaryBin) !in listOf(0, 1, 11)
    }
    val secondaryHue = if (secondaryBin != null) {
        hueSums[secondaryBin] / counts[secondaryBin]
    } else {
        (primaryHue + 38f) % 360f
    }
    val secondarySat = if (secondaryBin != null) {
        (satSums[secondaryBin] / counts[secondaryBin]).coerceIn(0.42f, 0.82f)
    } else {
        (primarySat * 0.85f).coerceIn(0.38f, 0.78f)
    }
    val secondaryAccent = Color(AndroidColor.HSVToColor(floatArrayOf(secondaryHue, secondarySat, 0.78f)))
    val deepAmbient = Color(AndroidColor.HSVToColor(floatArrayOf(primaryHue, (primarySat * 0.72f).coerceIn(0.28f, 0.62f), 0.17f)))
    val surfaceTint = Color(AndroidColor.HSVToColor(floatArrayOf(primaryHue, (primarySat * 0.50f).coerceIn(0.18f, 0.42f), 0.23f)))

    return ArtworkThemePalette(
        accent = accent,
        secondaryAccent = secondaryAccent,
        deepAmbient = deepAmbient,
        surfaceTint = surfaceTint,
        onAccent = if (accent.luminance() > 0.55f) Color(0xFF0A0A0E) else Color.White
    )
}
