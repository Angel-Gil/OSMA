package com.osma.app.ui.components

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.osma.app.domain.model.LyricLine
import com.osma.app.domain.model.Track
import com.osma.app.ui.theme.ArtworkThemePalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max

private const val MAX_SELECTED_VERSES = 4

@Composable
fun ShareLyricsDialog(
    track: Track,
    lines: List<LyricLine>,
    initialActiveIndex: Int,
    palette: ArtworkThemePalette,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sungLines = remember(lines) { lines.filter { !it.isInstrumental && it.text.isNotBlank() } }
    val selectedIndices = remember(sungLines) {
        mutableStateListOf<Int>().apply {
            val safe = initialActiveIndex.coerceIn(0, (sungLines.size - 1).coerceAtLeast(0))
            if (sungLines.isNotEmpty()) add(safe)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Compartir tarjeta de letra") },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Elige hasta $MAX_SELECTED_VERSES versos (${selectedIndices.size}/$MAX_SELECTED_VERSES)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))
                LazyColumn(modifier = Modifier.height(260.dp)) {
                    itemsIndexed(sungLines) { idx, line ->
                        val isSelected = idx in selectedIndices
                        Surface(
                            color = if (isSelected) palette.accent.copy(alpha = 0.28f) else Color.Transparent,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 2.dp)
                                .clickable {
                                    if (isSelected) {
                                        selectedIndices.remove(idx)
                                    } else if (selectedIndices.size < MAX_SELECTED_VERSES) {
                                        selectedIndices.add(idx)
                                    }
                                }
                        ) {
                            Text(
                                text = line.text,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        },
        confirmButton = {
            Button(
                enabled = selectedIndices.isNotEmpty(),
                colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
                onClick = {
                    val chosen = selectedIndices.sorted().mapNotNull { sungLines.getOrNull(it)?.text }
                    scope.launch {
                        shareLyricsCard(context, track, chosen, palette)
                        onDismiss()
                    }
                }
            ) {
                Text("Compartir PNG", color = MaterialTheme.colorScheme.onPrimary)
            }
        }
    )
}

private suspend fun shareLyricsCard(
    context: Context,
    track: Track,
    verses: List<String>,
    palette: ArtworkThemePalette
) {
    val file = withContext(Dispatchers.IO) {
        val cover = track.highResArtworkUrl?.let { loadCoverBitmap(context, it) }
        val bitmap = renderCardBitmap(track, verses, cover, palette)
        val outDir = File(context.cacheDir, "shared_lyrics").apply { mkdirs() }
        val outFile = File(outDir, "osma_lyrics_card.png")
        FileOutputStream(outFile).use { stream ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 95, stream)
        }
        bitmap.recycle()
        outFile
    }
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val shareIntent = Intent(Intent.ACTION_SEND).apply {
        type = "image/png"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_TEXT, "${track.title} — ${track.artistDisplay}")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(shareIntent, "Compartir letra"))
}

private suspend fun loadCoverBitmap(context: Context, url: String): Bitmap? = runCatching {
    val request = ImageRequest.Builder(context)
        .data(url)
        .size(260, 260)
        .allowHardware(false)
        .build()
    val result = context.imageLoader.execute(request)
    ((result as? SuccessResult)?.drawable as? BitmapDrawable)?.bitmap
}.getOrNull()

private fun renderCardBitmap(
    track: Track,
    verses: List<String>,
    cover: Bitmap?,
    palette: ArtworkThemePalette
): Bitmap {
    val width = 1080
    val outerMargin = 72f
    val innerPad = 60f
    val contentLeft = outerMargin + innerPad
    val contentWidth = (width - contentLeft * 2).toInt()
    val joinedVerses = verses.joinToString("\n\n")

    // Escala la fuente dinamicamente para que los versos quepan holgados sin desbordar.
    var fontSize = 54f
    var lyricsLayout = buildLyricsLayout(joinedVerses, fontSize, contentWidth)
    while (lyricsLayout.height > 900 && fontSize > 40f) {
        fontSize -= 3f
        lyricsLayout = buildLyricsLayout(joinedVerses, fontSize, contentWidth)
    }

    val headerTop = outerMargin + 72f
    val coverSize = 148f
    val lyricsTop = headerTop + coverSize + 76f
    val dividerY = lyricsTop + lyricsLayout.height + 64f
    val footerBaseline = dividerY + 56f
    val cardBottom = footerBaseline + 44f
    val bitmapHeight = max(1280, (cardBottom + outerMargin).toInt())

    val bitmap = Bitmap.createBitmap(width, bitmapHeight, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)

    val bgPaint = Paint().apply {
        shader = LinearGradient(
            0f, 0f, width.toFloat(), bitmapHeight.toFloat(),
            intArrayOf(palette.accent.toArgb(), palette.deepAmbient.toArgb(), android.graphics.Color.BLACK),
            floatArrayOf(0f, 0.52f, 1f),
            Shader.TileMode.CLAMP
        )
    }
    canvas.drawRect(0f, 0f, width.toFloat(), bitmapHeight.toFloat(), bgPaint)

    val cardRect = RectF(outerMargin, outerMargin, width - outerMargin, cardBottom)
    val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.argb(150, 14, 14, 20)
    }
    canvas.drawRoundRect(cardRect, 48f, 48f, cardPaint)

    if (cover != null) {
        val coverRect = RectF(contentLeft, headerTop, contentLeft + coverSize, headerTop + coverSize)
        val clipPath = Path().apply { addRoundRect(coverRect, 24f, 24f, Path.Direction.CW) }
        canvas.save()
        canvas.clipPath(clipPath)
        canvas.drawBitmap(cover, null, coverRect, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
        canvas.restore()
    }

    val textStartX = contentLeft + (if (cover != null) coverSize + 30f else 0f)
    val maxMetaWidth = (width - contentLeft) - textStartX
    val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        textSize = 44f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    val artistPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.argb(215, 255, 255, 255)
        textSize = 32f
    }
    val safeTitle = TextUtils.ellipsize(track.title, titlePaint, maxMetaWidth, TextUtils.TruncateAt.END).toString()
    val safeArtist = TextUtils.ellipsize(track.artistDisplay, artistPaint, maxMetaWidth, TextUtils.TruncateAt.END).toString()
    canvas.drawText(safeTitle, textStartX, headerTop + 62f, titlePaint)
    canvas.drawText(safeArtist, textStartX, headerTop + 114f, artistPaint)

    canvas.save()
    canvas.translate(contentLeft, lyricsTop)
    lyricsLayout.draw(canvas)
    canvas.restore()

    val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.argb(55, 255, 255, 255)
        strokeWidth = 2f
    }
    canvas.drawLine(contentLeft, dividerY, width - contentLeft, dividerY, dividerPaint)

    val brandPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.argb(210, 255, 255, 255)
        textSize = 30f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        letterSpacing = 0.08f
    }
    canvas.drawText("OSMA", contentLeft, footerBaseline, brandPaint)
    return bitmap
}

private fun buildLyricsLayout(text: String, fontSize: Float, widthPx: Int): StaticLayout {
    val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        textSize = fontSize
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    return StaticLayout.Builder.obtain(text, 0, text.length, paint, widthPx)
        .setAlignment(Layout.Alignment.ALIGN_NORMAL)
        .setLineSpacing(14f, 1.12f)
        .build()
}
