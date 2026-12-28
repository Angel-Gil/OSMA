package com.ytma.app.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ytma.app.domain.model.LyricsAlignmentPref
import com.ytma.app.domain.model.LyricsAppearanceConfig
import com.ytma.app.domain.model.LyricsData
import com.ytma.app.domain.model.LyricsFontSizePref
import com.ytma.app.domain.model.LyricsFontWeightPref
import com.ytma.app.domain.model.LyricsSyncType
import java.util.Locale
import kotlin.math.abs

private val LYRICS_OPT_LANGS = listOf("es" to "ES", "en" to "EN", "pt" to "PT", "fr" to "FR")

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun LyricsOptionsSheet(
    lyrics: LyricsData,
    appearance: LyricsAppearanceConfig,
    offsetMs: Long,
    isPerTrackOffset: Boolean,
    keepScreenOn: Boolean,
    accentColor: Color,
    onToggleKeepScreenOn: (Boolean) -> Unit,
    onAdjustOffset: (Long) -> Unit,
    onResetOffset: () -> Unit,
    onTogglePerTrackOffset: (Boolean) -> Unit,
    onToggleRomanization: (Boolean) -> Unit,
    onToggleTranslation: (Boolean) -> Unit,
    onSelectTranslationLang: (String) -> Unit,
    onSelectFontSize: (LyricsFontSizePref) -> Unit,
    onSelectFontWeight: (LyricsFontWeightPref) -> Unit,
    onSelectAlignment: (LyricsAlignmentPref) -> Unit,
    onShareLyrics: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val isSynced = lyrics.syncType == LyricsSyncType.SYLLABLE ||
        lyrics.syncType == LyricsSyncType.WORD ||
        lyrics.syncType == LyricsSyncType.LINE
    val sizes = LyricsFontSizePref.entries
    val currentSizeIdx = sizes.indexOf(appearance.fontSize).coerceAtLeast(0)

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surface) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Opciones de letra", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                YtmaCircleIconButton(Icons.Filled.Check, "Listo", onDismiss, size = 36.dp, iconSize = 18.dp, isHighlighted = true, accentColor = accentColor)
            }
            Spacer(modifier = Modifier.height(14.dp))

            // Tamaño de texto: A- ••●•• A+
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Tamaño de texto", style = MaterialTheme.typography.titleSmall)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StepPillButton("A-", enabled = currentSizeIdx > 0) {
                        onSelectFontSize(sizes[currentSizeIdx - 1])
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        sizes.forEachIndexed { idx, _ ->
                            val heightDp = (8 + idx * 4).dp
                            Box(
                                modifier = Modifier
                                    .width(6.dp)
                                    .height(heightDp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(if (idx == currentSizeIdx) accentColor else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f))
                            )
                        }
                    }
                    StepPillButton("A+", enabled = currentSizeIdx < sizes.lastIndex) {
                        onSelectFontSize(sizes[currentSizeIdx + 1])
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))

            // Toggles en píldoras
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                YtmaPillActionButton(
                    label = "Traducción",
                    icon = Icons.Filled.Translate,
                    isHighlighted = appearance.showTranslation,
                    accentColor = accentColor,
                    onClick = { onToggleTranslation(!appearance.showTranslation) }
                )
                FilterChip(
                    selected = appearance.showRomanization,
                    onClick = { onToggleRomanization(!appearance.showRomanization) },
                    label = { Text("Romanización") },
                    shape = RoundedCornerShape(22.dp)
                )
                FilterChip(
                    selected = keepScreenOn,
                    onClick = { onToggleKeepScreenOn(!keepScreenOn) },
                    label = { Text("Pantalla encendida") },
                    shape = RoundedCornerShape(22.dp)
                )
            }
            if (appearance.showTranslation) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    LYRICS_OPT_LANGS.forEach { (code, label) ->
                        FilterChip(
                            selected = appearance.translationTargetLang == code,
                            onClick = { onSelectTranslationLang(code) },
                            label = { Text(label) },
                            shape = RoundedCornerShape(18.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            Text("Alineación", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(modifier = Modifier.height(6.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                LyricsAlignmentPref.entries.forEach { align ->
                    val selected = appearance.alignment == align
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(20.dp))
                            .background(if (selected) MaterialTheme.colorScheme.onBackground else ytmaGlassContainerColor())
                            .clickable { onSelectAlignment(align) }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = align.labelEs,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (selected) MaterialTheme.colorScheme.background else MaterialTheme.colorScheme.onBackground
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                LyricsFontWeightPref.entries.forEach { weight ->
                    val selected = appearance.fontWeight == weight
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectFontWeight(weight) },
                        label = { Text(weight.labelEs) },
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            if (isSynced) {
                HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp), color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                val signedSecs = String.format(Locale.US, "%+.2f s", offsetMs / 1000f)
                val absHint = if (offsetMs == 0L) "Sin desfase" else String.format(Locale.US, "%.2f s", abs(offsetMs) / 1000f)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Sincronización ($signedSecs)", style = MaterialTheme.typography.titleSmall)
                        Text(absHint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { onAdjustOffset(-250L) }) { Text("-0.25") }
                        TextButton(onClick = onResetOffset) { Text("0") }
                        TextButton(onClick = { onAdjustOffset(250L) }) { Text("+0.25") }
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Guardar desfase solo para esta canción", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    Switch(checked = isPerTrackOffset, onCheckedChange = onTogglePerTrackOffset)
                }
            }

            if (lyrics.provider.isNotBlank()) {
                HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp), color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                Text("FUENTE", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(modifier = Modifier.height(4.dp))
                Text("${lyrics.provider} · ${lyrics.syncType.name}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            }

            Spacer(modifier = Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                YtmaPillActionButton(
                    label = "Copiar todo",
                    icon = Icons.Filled.ContentCopy,
                    onClick = {
                        val fullText = lyrics.lines.joinToString("\n") { it.text }
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        clipboard?.setPrimaryClip(ClipData.newPlainText("Letra", fullText))
                        onDismiss()
                    },
                    modifier = Modifier.weight(1f)
                )
                YtmaPillActionButton(
                    label = "Compartir tarjeta",
                    icon = Icons.Filled.Share,
                    onClick = { onDismiss(); onShareLyrics() },
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(modifier = Modifier.height(18.dp))
        }
    }
}

@Composable
private fun StepPillButton(label: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(CircleShape)
            .background(ytmaGlassContainerColor())
            .border(1.dp, ytmaGlassBorderColor(), CircleShape)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = if (enabled) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
        )
    }
}
