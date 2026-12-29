package com.osma.app.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FormatSize
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.osma.app.R
import com.osma.app.domain.model.LyricLine
import com.osma.app.domain.model.LyricsAlignmentPref
import com.osma.app.domain.model.LyricsAppearanceConfig
import com.osma.app.domain.model.LyricsData
import com.osma.app.domain.model.LyricsFontSizePref
import com.osma.app.domain.model.LyricsFontWeightPref
import com.osma.app.domain.model.LyricsSyncType
import com.osma.app.domain.model.LyricsTextProcessor
import kotlinx.coroutines.flow.StateFlow
import java.util.Locale
import kotlin.math.abs

private val TRANSLATION_LANGS = listOf("es" to "ES", "en" to "EN", "pt" to "PT", "fr" to "FR")

@Composable
fun KaraokeLyricsView(
    lyrics: LyricsData,
    isLoading: Boolean,
    positionMsFlow: StateFlow<Long>,
    isPlaying: Boolean,
    accentColor: Color,
    onSeekTo: (Long) -> Unit,
    offsetMs: Long = 0L,
    isPerTrackOffset: Boolean = false,
    lyricsAppearance: LyricsAppearanceConfig = LyricsAppearanceConfig(),
    translatedLines: List<String> = emptyList(),
    isTranslatingLyrics: Boolean = false,
    onAdjustOffset: (Long) -> Unit = {},
    onResetOffset: () -> Unit = {},
    onTogglePerTrackOffset: (Boolean) -> Unit = {},
    onToggleRomanization: (Boolean) -> Unit = {},
    onToggleTranslation: (Boolean) -> Unit = {},
    onSelectTranslationLang: (String) -> Unit = {},
    onSelectFontSize: (LyricsFontSizePref) -> Unit = {},
    onSelectFontWeight: (LyricsFontWeightPref) -> Unit = {},
    onSelectAlignment: (LyricsAlignmentPref) -> Unit = {},
    onShareLyrics: (Int) -> Unit = {},
    showBuiltInHeader: Boolean = true,
    modifier: Modifier = Modifier
) {
    when {
        isLoading -> Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = accentColor)
        }
        lyrics.lines.isEmpty() || lyrics.syncType == LyricsSyncType.UNAVAILABLE -> Box(
            modifier = modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = stringResource(R.string.lyrics_unavailable),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
        else -> {
            val basePositionMs by positionMsFlow.collectAsState()
            var smoothPositionMs by remember { mutableLongStateOf(basePositionMs) }
            LaunchedEffect(basePositionMs, isPlaying) {
                smoothPositionMs = basePositionMs
                if (!isPlaying) return@LaunchedEffect
                val anchorWallNs = withFrameNanos { it }
                while (true) {
                    val nowNs = withFrameNanos { it }
                    val elapsedMs = ((nowNs - anchorWallNs) / 1_000_000L).coerceIn(0L, 450L)
                    smoothPositionMs = basePositionMs + elapsedMs
                }
            }

            val isSyllableOrWord = lyrics.syncType == LyricsSyncType.SYLLABLE || lyrics.syncType == LyricsSyncType.WORD
            val isSynced = isSyllableOrWord || lyrics.syncType == LyricsSyncType.LINE
            val effectivePosMs = (smoothPositionMs + offsetMs).coerceAtLeast(0L)
            val activeIndex = if (isSynced) {
                lyrics.lines.indexOfLast { line -> effectivePosMs >= line.startMs }.coerceAtLeast(0)
            } else {
                -1
            }
            val listState = rememberLazyListState()

            LaunchedEffect(activeIndex) {
                if (activeIndex >= 0) {
                    val scrollTarget = (activeIndex - 2).coerceAtLeast(0)
                    listState.animateScrollToItem(scrollTarget)
                }
            }

            Column(modifier = modifier.fillMaxSize()) {
                if (showBuiltInHeader) {
                    LyricsHeaderBar(
                        provider = lyrics.provider,
                        syncType = lyrics.syncType,
                        isSynced = isSynced,
                        offsetMs = offsetMs,
                        isPerTrackOffset = isPerTrackOffset,
                        appearance = lyricsAppearance,
                        isTranslating = isTranslatingLyrics,
                        accentColor = accentColor,
                        onAdjustOffset = onAdjustOffset,
                        onResetOffset = onResetOffset,
                        onTogglePerTrackOffset = onTogglePerTrackOffset,
                        onToggleRomanization = onToggleRomanization,
                        onToggleTranslation = onToggleTranslation,
                        onSelectTranslationLang = onSelectTranslationLang,
                        onSelectFontSize = onSelectFontSize,
                        onSelectFontWeight = onSelectFontWeight,
                        onSelectAlignment = onSelectAlignment,
                        onShareClick = { onShareLyrics(activeIndex.coerceAtLeast(0)) }
                    )
                }
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(vertical = 22.dp, horizontal = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    itemsIndexed(lyrics.lines) { index, line ->
                        val isActive = isSynced && index == activeIndex
                        val distance = if (isSynced && activeIndex >= 0) abs(index - activeIndex) else 0
                        val translatedText = if (lyricsAppearance.showTranslation) {
                            translatedLines.getOrNull(index)?.takeIf { it.isNotBlank() && it != line.text }
                        } else null
                        LyricLineRow(
                            line = line,
                            isActive = isActive,
                            isSynced = isSynced,
                            distanceFromActive = distance,
                            isSyllable = lyrics.syncType == LyricsSyncType.SYLLABLE,
                            positionMs = effectivePosMs,
                            accentColor = accentColor,
                            appearance = lyricsAppearance,
                            translatedText = translatedText,
                            onClick = {
                                if (isSynced && line.startMs >= 0L) {
                                    onSeekTo((line.startMs - offsetMs).coerceAtLeast(0L))
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LyricsHeaderBar(
    provider: String,
    syncType: LyricsSyncType,
    isSynced: Boolean,
    offsetMs: Long,
    isPerTrackOffset: Boolean,
    appearance: LyricsAppearanceConfig,
    isTranslating: Boolean,
    accentColor: Color,
    onAdjustOffset: (Long) -> Unit,
    onResetOffset: () -> Unit,
    onTogglePerTrackOffset: (Boolean) -> Unit,
    onToggleRomanization: (Boolean) -> Unit,
    onToggleTranslation: (Boolean) -> Unit,
    onSelectTranslationLang: (String) -> Unit,
    onSelectFontSize: (LyricsFontSizePref) -> Unit,
    onSelectFontWeight: (LyricsFontWeightPref) -> Unit,
    onSelectAlignment: (LyricsAlignmentPref) -> Unit,
    onShareClick: () -> Unit
) {
    var syncMenuExpanded by remember { mutableStateOf(false) }
    var styleMenuExpanded by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (provider.isNotBlank()) {
            val modeLabel = when (syncType) {
                LyricsSyncType.SYLLABLE -> "$provider · Síl."
                LyricsSyncType.WORD -> "$provider · Pal."
                LyricsSyncType.LINE -> "$provider · Ver."
                else -> provider
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f))
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                Text(modeLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            Box(modifier = Modifier.size(1.dp))
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            if (isSynced) {
                Box {
                    val hasOffset = offsetMs != 0L || isPerTrackOffset
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (hasOffset) accentColor.copy(alpha = 0.24f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f))
                            .clickable { syncMenuExpanded = true }
                            .padding(horizontal = 7.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Filled.Timer,
                            contentDescription = "Sincronización",
                            tint = if (hasOffset) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = if (offsetMs != 0L) String.format(Locale.US, "%+.1fs", offsetMs / 1000f) else "Sincr.",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (hasOffset) accentColor else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    LyricsSyncDropdown(
                        expanded = syncMenuExpanded,
                        offsetMs = offsetMs,
                        isPerTrackOffset = isPerTrackOffset,
                        accentColor = accentColor,
                        onAdjustOffset = onAdjustOffset,
                        onResetOffset = onResetOffset,
                        onTogglePerTrackOffset = onTogglePerTrackOffset,
                        onDismiss = { syncMenuExpanded = false }
                    )
                }
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (appearance.showRomanization) accentColor.copy(alpha = 0.24f) else Color.Transparent)
                    .clickable { onToggleRomanization(!appearance.showRomanization) }
                    .padding(horizontal = 6.dp, vertical = 4.dp)
            ) {
                Text(
                    text = "Abc",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (appearance.showRomanization) accentColor else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = { onToggleTranslation(!appearance.showTranslation) }, modifier = Modifier.size(28.dp)) {
                if (isTranslating) {
                    CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 1.8.dp, color = accentColor)
                } else {
                    Icon(
                        Icons.Filled.Translate,
                        contentDescription = "Traducir letra",
                        tint = if (appearance.showTranslation) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            Box {
                IconButton(onClick = { styleMenuExpanded = true }, modifier = Modifier.size(28.dp)) {
                    Icon(
                        Icons.Filled.FormatSize,
                        contentDescription = "Estilo de letra",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(17.dp)
                    )
                }
                LyricsStyleDropdown(
                    expanded = styleMenuExpanded,
                    appearance = appearance,
                    onSelectFontSize = onSelectFontSize,
                    onSelectFontWeight = onSelectFontWeight,
                    onSelectAlignment = onSelectAlignment,
                    onSelectTranslationLang = onSelectTranslationLang,
                    onDismiss = { styleMenuExpanded = false }
                )
            }
            IconButton(onClick = onShareClick, modifier = Modifier.size(28.dp)) {
                Icon(
                    Icons.Filled.Share,
                    contentDescription = "Compartir letra",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun LyricsSyncDropdown(
    expanded: Boolean,
    offsetMs: Long,
    isPerTrackOffset: Boolean,
    accentColor: Color,
    onAdjustOffset: (Long) -> Unit,
    onResetOffset: () -> Unit,
    onTogglePerTrackOffset: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val absSecs = String.format(Locale.US, "%.1f", abs(offsetMs) / 1000f)
    val signedSecs = String.format(Locale.US, "%+.1f", offsetMs / 1000f)
    val statusText = when {
        offsetMs == 0L -> "Sin ajuste (0.0 s)"
        offsetMs > 0L -> "Adelantada $signedSecs s (se agregaron $absSecs s)"
        else -> "Atrasada $signedSecs s (se quitaron $absSecs s)"
    }

    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
            Text("Sincronización de letra", style = MaterialTheme.typography.titleSmall)
            Text(
                text = statusText,
                style = MaterialTheme.typography.labelMedium,
                color = if (offsetMs == 0L) MaterialTheme.colorScheme.onSurfaceVariant else accentColor,
                modifier = Modifier.padding(top = 2.dp, bottom = 6.dp)
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(bottom = 8.dp)) {
                FilterChip(
                    selected = !isPerTrackOffset,
                    onClick = { onTogglePerTrackOffset(false) },
                    label = { Text("Global") }
                )
                FilterChip(
                    selected = isPerTrackOffset,
                    onClick = { onTogglePerTrackOffset(true) },
                    label = { Text("Esta canción") }
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SyncStepChip("-1.0s") { onAdjustOffset(-1000L) }
                SyncStepChip("-0.5s") { onAdjustOffset(-500L) }
                SyncStepChip("-0.1s") { onAdjustOffset(-100L) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 6.dp)) {
                SyncStepChip("+0.1s") { onAdjustOffset(100L) }
                SyncStepChip("+0.5s") { onAdjustOffset(500L) }
                SyncStepChip("+1.0s") { onAdjustOffset(1000L) }
            }
            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
            TextButton(onClick = onResetOffset, enabled = offsetMs != 0L, modifier = Modifier.align(Alignment.End)) {
                Text("Restablecer (0.0 s)")
            }
        }
    }
}

@Composable
private fun LyricsStyleDropdown(
    expanded: Boolean,
    appearance: LyricsAppearanceConfig,
    onSelectFontSize: (LyricsFontSizePref) -> Unit,
    onSelectFontWeight: (LyricsFontWeightPref) -> Unit,
    onSelectAlignment: (LyricsAlignmentPref) -> Unit,
    onSelectTranslationLang: (String) -> Unit,
    onDismiss: () -> Unit
) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
            Text("Tamaño", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                LyricsFontSizePref.entries.forEach { pref ->
                    FilterChip(selected = appearance.fontSize == pref, onClick = { onSelectFontSize(pref) }, label = { Text(pref.labelEs) })
                }
            }
            Text("Peso", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                LyricsFontWeightPref.entries.forEach { pref ->
                    FilterChip(selected = appearance.fontWeight == pref, onClick = { onSelectFontWeight(pref) }, label = { Text(pref.labelEs) })
                }
            }
            Text("Alineación", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                LyricsAlignmentPref.entries.forEach { pref ->
                    FilterChip(selected = appearance.alignment == pref, onClick = { onSelectAlignment(pref) }, label = { Text(pref.labelEs) })
                }
            }
            Text("Idioma de traducción", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TRANSLATION_LANGS.forEach { (code, label) ->
                    FilterChip(selected = appearance.translationTargetLang == code, onClick = { onSelectTranslationLang(code) }, label = { Text(label) })
                }
            }
        }
    }
}

@Composable
private fun SyncStepChip(label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Text(text = label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun LyricLineRow(
    line: LyricLine,
    isActive: Boolean,
    isSynced: Boolean,
    distanceFromActive: Int,
    isSyllable: Boolean,
    positionMs: Long,
    accentColor: Color,
    appearance: LyricsAppearanceConfig,
    translatedText: String?,
    onClick: () -> Unit
) {
    val lineScale by animateFloatAsState(
        targetValue = if (isActive) 1.04f else 0.97f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
        label = "lyric_scale"
    )
    val baseTextColor = MaterialTheme.colorScheme.onBackground
    val distanceAlpha = when {
        !isSynced -> 0.88f
        isActive -> 1f
        distanceFromActive == 1 -> 0.56f
        distanceFromActive == 2 -> 0.38f
        else -> 0.25f
    }
    val activeWeight = when (appearance.fontWeight) {
        LyricsFontWeightPref.NORMAL -> FontWeight.SemiBold
        LyricsFontWeightPref.SEMIBOLD -> FontWeight.Bold
        LyricsFontWeightPref.BOLD -> FontWeight.ExtraBold
    }
    val inactiveWeight = when (appearance.fontWeight) {
        LyricsFontWeightPref.NORMAL -> FontWeight.Normal
        LyricsFontWeightPref.SEMIBOLD -> FontWeight.Medium
        LyricsFontWeightPref.BOLD -> FontWeight.SemiBold
    }
    val textAlign = if (appearance.alignment == LyricsAlignmentPref.START) TextAlign.Start else TextAlign.Center
    val horizontalAlign = if (appearance.alignment == LyricsAlignmentPref.START) Alignment.Start else Alignment.CenterHorizontally
    val activeFontSize = (if (isActive) appearance.fontSize.activeSp else appearance.fontSize.inactiveSp).sp
    val lineHeightSp = (if (isActive) appearance.fontSize.activeSp + 8f else appearance.fontSize.inactiveSp + 6f).sp
    val glowShadow = if (isActive) Shadow(color = accentColor.copy(alpha = 0.55f), offset = Offset.Zero, blurRadius = 14f) else null
    val romanized = if (appearance.showRomanization) {
        remember(line.text) { LyricsTextProcessor.romanize(line.text) }
    } else null

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer { scaleX = lineScale; scaleY = lineScale }
            .clip(RoundedCornerShape(8.dp))
            .clickable(enabled = isSynced, onClick = onClick)
            .padding(vertical = 4.dp, horizontal = 4.dp),
        horizontalAlignment = horizontalAlign
    ) {
        if (isActive && line.words.isNotEmpty()) {
            val annotated = buildAnnotatedString {
                line.words.forEachIndexed { wordIndex, word ->
                    val wordDuration = (word.endMs - word.startMs).coerceAtLeast(1L)
                    val progress = ((positionMs - word.startMs).toFloat() / wordDuration.toFloat()).coerceIn(0f, 1f)
                    val wordColor = when {
                        progress >= 0.85f -> accentColor
                        progress > 0f -> accentColor.copy(alpha = 0.65f + progress * 0.35f)
                        else -> baseTextColor.copy(alpha = 0.52f)
                    }
                    withStyle(
                        SpanStyle(
                            color = wordColor,
                            fontWeight = if (progress > 0f) activeWeight else inactiveWeight,
                            fontSize = activeFontSize,
                            shadow = if (progress >= 0.85f) glowShadow else null
                        )
                    ) { append(word.text) }
                    if (!isSyllable && wordIndex < line.words.lastIndex && !word.text.endsWith(' ')) {
                        append(' ')
                    }
                }
            }
            Text(text = annotated, textAlign = textAlign, lineHeight = lineHeightSp)
        } else {
            Text(
                text = line.text,
                style = TextStyle(
                    fontSize = activeFontSize,
                    lineHeight = lineHeightSp,
                    fontWeight = if (isActive) activeWeight else inactiveWeight,
                    color = if (isActive) accentColor else baseTextColor.copy(alpha = distanceAlpha),
                    shadow = glowShadow
                ),
                textAlign = textAlign
            )
        }
        if (!romanized.isNullOrBlank()) {
            Text(
                text = romanized,
                style = MaterialTheme.typography.labelMedium,
                color = baseTextColor.copy(alpha = if (isActive) 0.78f else distanceAlpha * 0.8f),
                textAlign = textAlign,
                modifier = Modifier.padding(top = 2.dp)
            )
        }
        if (!translatedText.isNullOrBlank()) {
            Text(
                text = translatedText,
                style = MaterialTheme.typography.bodySmall,
                color = accentColor.copy(alpha = if (isActive) 0.9f else 0.5f),
                textAlign = textAlign,
                modifier = Modifier.padding(top = 2.dp)
            )
        }
    }
}
