package com.ytma.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ytma.app.R
import com.ytma.app.domain.model.EqualizerBandUi
import com.ytma.app.domain.model.EqualizerPreset
import com.ytma.app.domain.model.EqualizerUiState
import com.ytma.app.ui.theme.ensureContrastFor
import kotlin.math.abs
import kotlin.math.roundToInt

private val FREQ_SHORT_LABELS = listOf("31", "62", "125", "250", "500", "1k", "2k", "4k", "8k", "16k")

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EqualizerBottomSheet(
    state: EqualizerUiState,
    accentColor: Color,
    onToggleEnabled: (Boolean) -> Unit,
    onSelectPreset: (EqualizerPreset) -> Unit,
    onBandLevelChange: (Int, Int) -> Unit,
    onBassBoostChange: (Int) -> Unit,
    onVirtualizerChange: (Int) -> Unit = {},
    onBalanceChange: (Float) -> Unit = {},
    onMonoChange: (Boolean) -> Unit = {},
    onCrossfeedChange: (Int) -> Unit = {},
    onVolumeNormChange: (Boolean) -> Unit = {},
    onResetFlat: () -> Unit,
    onDismiss: () -> Unit
) {
    val isLight = isYtmaLightSurface()
    val safeAccent = accentColor.ensureContrastFor(isLight)
    val dividerColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
    var showPresets by remember { mutableStateOf(false) }
    var showDsp by remember { mutableStateOf(false) }
    val balanceLabel = when {
        abs(state.balance) < 0.03f -> "Centro"
        state.balance < 0f -> "${(-state.balance * 100f).roundToInt()}% I"
        else -> "${(state.balance * 100f).roundToInt()}% D"
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 22.dp)
        ) {
            Text(
                text = stringResource(R.string.equalizer_title).uppercase(),
                style = MaterialTheme.typography.labelSmall,
                letterSpacing = 1.2.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 8.dp, bottom = 10.dp)
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (isLight) 0.55f else 0.50f))
                    .border(1.dp, dividerColor, RoundedCornerShape(24.dp))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = stringResource(R.string.equalizer_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Moldea el sonido desde graves profundos hasta agudos. Solo cambia lo que escuchas, no las descargas.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = state.enabled, onCheckedChange = onToggleEnabled)
                }

                HorizontalDivider(color = dividerColor)

                ExpandableEqRow(
                    icon = Icons.Filled.Tune,
                    title = "Preset",
                    subtitle = state.preset.labelEs,
                    expanded = showPresets,
                    onClick = { showPresets = !showPresets }
                )
                AnimatedVisibility(visible = showPresets) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .padding(bottom = 12.dp)
                    ) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            EqualizerPreset.entries.filter { it != EqualizerPreset.CUSTOM }.forEach { preset ->
                                FilterChip(
                                    selected = state.preset == preset,
                                    onClick = { onSelectPreset(preset) },
                                    enabled = state.enabled,
                                    label = { Text(preset.labelEs) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = safeAccent.copy(alpha = 0.24f),
                                        selectedLabelColor = MaterialTheme.colorScheme.onBackground
                                    )
                                )
                            }
                        }
                        TextButton(onClick = onResetFlat) {
                            Text(stringResource(R.string.eq_reset), color = safeAccent)
                        }
                    }
                }

                HorizontalDivider(color = dividerColor)

                ExpandableEqRow(
                    icon = Icons.Filled.Headphones,
                    title = "Perfil de audífonos y DSP",
                    subtitle = "${state.activeProfile.labelEs} · Bass, 3D, balance",
                    expanded = showDsp,
                    onClick = { showDsp = !showDsp }
                )
                AnimatedVisibility(visible = showDsp) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp)
                            .padding(bottom = 12.dp)
                    ) {
                        LabeledEqSlider(
                            title = stringResource(R.string.eq_bass_boost),
                            valueLabel = "${state.bassBoostPercent}%",
                            value = state.bassBoostPercent.toFloat(),
                            valueRange = 0f..100f,
                            enabled = state.enabled,
                            accentColor = safeAccent,
                            onValueChange = { onBassBoostChange(it.toInt()) }
                        )
                        LabeledEqSlider(
                            title = "Efecto envolvente 3D (Virtualizer)",
                            valueLabel = "${state.virtualizerPercent}%",
                            value = state.virtualizerPercent.toFloat(),
                            valueRange = 0f..100f,
                            enabled = state.enabled,
                            accentColor = safeAccent,
                            onValueChange = { onVirtualizerChange(it.toInt()) }
                        )
                        LabeledEqSlider(
                            title = "Crossfeed (audífonos)",
                            valueLabel = "${state.crossfeedPercent}%",
                            value = state.crossfeedPercent.toFloat(),
                            valueRange = 0f..100f,
                            enabled = true,
                            accentColor = safeAccent,
                            onValueChange = { onCrossfeedChange(it.toInt()) }
                        )
                        LabeledEqSlider(
                            title = "Balance L / R",
                            valueLabel = balanceLabel,
                            value = state.balance,
                            valueRange = -1f..1f,
                            enabled = true,
                            accentColor = safeAccent,
                            onValueChange = { raw -> onBalanceChange(if (abs(raw) < 0.05f) 0f else raw) }
                        )
                        EqSwitchRow(
                            title = "Audio mono",
                            subtitle = "Combina los canales izquierdo y derecho",
                            checked = state.monoEnabled,
                            onCheckedChange = onMonoChange
                        )
                        EqSwitchRow(
                            title = "Normalizar volumen",
                            subtitle = "Iguala el volumen entre pistas usando loudnessDb",
                            checked = state.volumeNormalizationEnabled,
                            onCheckedChange = onVolumeNormChange
                        )
                    }
                }

                HorizontalDivider(color = dividerColor)

                TenBandCurveEqualizer(
                    bands = state.bands,
                    minLevelMb = state.minLevelMb,
                    maxLevelMb = state.maxLevelMb,
                    enabled = state.enabled,
                    accentColor = safeAccent,
                    onBandLevelChange = onBandLevelChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 18.dp)
                )
            }
        }
    }
}

@Composable
private fun ExpandableEqRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    expanded: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.onBackground.copy(alpha = 0.08f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onBackground)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(
            imageVector = if (expanded) Icons.Filled.KeyboardArrowDown else Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun TenBandCurveEqualizer(
    bands: List<EqualizerBandUi>,
    minLevelMb: Int,
    maxLevelMb: Int,
    enabled: Boolean,
    accentColor: Color,
    onBandLevelChange: (Int, Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val latestOnChange by rememberUpdatedState(onBandLevelChange)
    val count = bands.size.coerceAtLeast(1)
    val minDb = minLevelMb / 100
    val maxDb = maxLevelMb / 100
    val railColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.22f)
    val guideColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f)
    val labelMuted = MaterialTheme.colorScheme.onSurfaceVariant
    val onBackground = MaterialTheme.colorScheme.onBackground
    val curvePath = remember { Path() }

    Column(modifier = modifier.alpha(if (enabled) 1f else 0.45f)) {
        Row(modifier = Modifier.fillMaxWidth().padding(start = 28.dp)) {
            bands.forEach { band ->
                val dbInt = (band.levelMb / 100f).roundToInt()
                val dbText = when {
                    dbInt > 0 -> "+$dbInt"
                    dbInt < 0 -> "$dbInt"
                    else -> "0"
                }
                Text(
                    text = dbText,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (dbInt != 0) FontWeight.Bold else FontWeight.Normal,
                    color = if (dbInt != 0) onBackground else labelMuted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth().height(196.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.width(28.dp).height(196.dp).padding(vertical = 8.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End
            ) {
                Text(if (maxDb > 0) "+$maxDb" else "$maxDb", style = MaterialTheme.typography.labelSmall, color = labelMuted)
                Text("0", style = MaterialTheme.typography.labelSmall, color = labelMuted)
                Text("$minDb", style = MaterialTheme.typography.labelSmall, color = labelMuted)
            }
            Canvas(
                modifier = Modifier
                    .weight(1f)
                    .height(196.dp)
                    .pointerInput(enabled, minLevelMb, maxLevelMb, count) {
                        if (!enabled) return@pointerInput
                        fun applyTouch(pos: Offset) {
                            val topPad = 14.dp.toPx()
                            val bottomPad = 14.dp.toPx()
                            val usableH = (size.height - topPad - bottomPad).coerceAtLeast(1f)
                            val colW = size.width / count.toFloat()
                            val bandIdx = (pos.x / colW).toInt().coerceIn(0, count - 1)
                            val frac = 1f - ((pos.y - topPad) / usableH).coerceIn(0f, 1f)
                            val levelMb = (minLevelMb + frac * (maxLevelMb - minLevelMb)).roundToInt()
                            latestOnChange(bandIdx, levelMb)
                        }
                        detectTapGestures { applyTouch(it) }
                    }
                    .pointerInput(enabled, minLevelMb, maxLevelMb, count) {
                        if (!enabled) return@pointerInput
                        fun applyTouch(pos: Offset) {
                            val topPad = 14.dp.toPx()
                            val bottomPad = 14.dp.toPx()
                            val usableH = (size.height - topPad - bottomPad).coerceAtLeast(1f)
                            val colW = size.width / count.toFloat()
                            val bandIdx = (pos.x / colW).toInt().coerceIn(0, count - 1)
                            val frac = 1f - ((pos.y - topPad) / usableH).coerceIn(0f, 1f)
                            val levelMb = (minLevelMb + frac * (maxLevelMb - minLevelMb)).roundToInt()
                            latestOnChange(bandIdx, levelMb)
                        }
                        detectDragGestures(
                            onDragStart = { applyTouch(it) },
                            onDrag = { change, _ ->
                                change.consume()
                                applyTouch(change.position)
                            }
                        )
                    }
            ) {
                val topPad = 14.dp.toPx()
                val bottomPad = 14.dp.toPx()
                val usableH = (size.height - topPad - bottomPad).coerceAtLeast(1f)
                val zeroY = topPad + usableH / 2f
                val colW = size.width / count.toFloat()
                val range = (maxLevelMb - minLevelMb).coerceAtLeast(1).toFloat()

                drawLine(guideColor, Offset(0f, topPad), Offset(size.width, topPad), strokeWidth = 1.dp.toPx())
                drawLine(guideColor, Offset(0f, zeroY), Offset(size.width, zeroY), strokeWidth = 1.dp.toPx())
                drawLine(guideColor, Offset(0f, size.height - bottomPad), Offset(size.width, size.height - bottomPad), strokeWidth = 1.dp.toPx())

                val points = bands.mapIndexed { idx, band ->
                    val cx = colW * (idx + 0.5f)
                    val frac = ((band.levelMb - minLevelMb) / range).coerceIn(0f, 1f)
                    val cy = topPad + usableH * (1f - frac)
                    Offset(cx, cy)
                }

                points.forEach { pt ->
                    drawLine(
                        color = railColor,
                        start = Offset(pt.x, topPad),
                        end = Offset(pt.x, size.height - bottomPad),
                        strokeWidth = 2.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                    drawLine(
                        color = accentColor,
                        start = Offset(pt.x, zeroY),
                        end = pt,
                        strokeWidth = 3.5.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }

                if (points.size >= 2) {
                    curvePath.reset()
                    curvePath.moveTo(points.first().x, points.first().y)
                    for (i in 0 until points.lastIndex) {
                        val p1 = points[i]
                        val p2 = points[i + 1]
                        val midX = (p1.x + p2.x) / 2f
                        curvePath.cubicTo(midX, p1.y, midX, p2.y, p2.x, p2.y)
                    }
                    drawPath(
                        path = curvePath,
                        color = accentColor.copy(alpha = 0.78f),
                        style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }

                val handleR = 8.5.dp.toPx()
                points.forEach { pt ->
                    drawCircle(color = accentColor, radius = handleR, center = pt)
                }
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Row(modifier = Modifier.fillMaxWidth().padding(start = 28.dp)) {
            bands.forEachIndexed { idx, band ->
                val shortLabel = FREQ_SHORT_LABELS.getOrElse(idx) {
                    if (band.centerHz >= 1000) "${band.centerHz / 1000}k" else "${band.centerHz}"
                }
                Text(
                    text = shortLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = labelMuted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun LabeledEqSlider(
    title: String,
    valueLabel: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    enabled: Boolean,
    accentColor: Color,
    onValueChange: (Float) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
        Text(
            text = valueLabel,
            style = MaterialTheme.typography.labelLarge,
            color = if (enabled) accentColor else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
    Slider(
        value = value,
        onValueChange = onValueChange,
        valueRange = valueRange,
        enabled = enabled,
        colors = SliderDefaults.colors(thumbColor = accentColor, activeTrackColor = accentColor)
    )
}

@Composable
private fun EqSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
