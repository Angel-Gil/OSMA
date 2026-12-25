package com.ytma.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.ytma.app.R
import com.ytma.app.domain.model.EqualizerPreset
import com.ytma.app.domain.model.EqualizerUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EqualizerBottomSheet(
    state: EqualizerUiState,
    accentColor: Color,
    onToggleEnabled: (Boolean) -> Unit,
    onSelectPreset: (EqualizerPreset) -> Unit,
    onBandLevelChange: (Int, Int) -> Unit,
    onBassBoostChange: (Int) -> Unit,
    onVirtualizerChange: (Int) -> Unit = {},
    onVolumeNormChange: (Boolean) -> Unit = {},
    onResetFlat: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${stringResource(R.string.equalizer_title)} · ${state.activeOutputRoute.labelEs}",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = onResetFlat) { Text(stringResource(R.string.eq_reset)) }
                    Switch(checked = state.enabled, onCheckedChange = onToggleEnabled)
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(EqualizerPreset.entries.filter { it != EqualizerPreset.CUSTOM }) { preset ->
                    FilterChip(
                        selected = state.preset == preset,
                        onClick = { onSelectPreset(preset) },
                        enabled = state.enabled,
                        label = { Text(preset.labelEs) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = accentColor.copy(alpha = 0.28f),
                            selectedLabelColor = MaterialTheme.colorScheme.onBackground
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            state.bands.forEach { band ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = band.label,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.width(56.dp)
                    )
                    Slider(
                        value = band.levelMb.toFloat(),
                        onValueChange = { value -> onBandLevelChange(band.index, value.toInt()) },
                        valueRange = state.minLevelMb.toFloat()..state.maxLevelMb.toFloat(),
                        enabled = state.enabled,
                        colors = SliderDefaults.colors(
                            thumbColor = accentColor,
                            activeTrackColor = accentColor
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = band.gainDbLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (state.enabled) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.width(58.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(stringResource(R.string.eq_bass_boost), style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "${state.bassBoostPercent}%",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (state.enabled) accentColor else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Slider(
                value = state.bassBoostPercent.toFloat(),
                onValueChange = { onBassBoostChange(it.toInt()) },
                valueRange = 0f..100f,
                enabled = state.enabled,
                colors = SliderDefaults.colors(
                    thumbColor = accentColor,
                    activeTrackColor = accentColor
                )
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Efecto envolvente 3D (Virtualizer)", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "${state.virtualizerPercent}%",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (state.enabled) accentColor else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Slider(
                value = state.virtualizerPercent.toFloat(),
                onValueChange = { onVirtualizerChange(it.toInt()) },
                valueRange = 0f..100f,
                enabled = state.enabled,
                colors = SliderDefaults.colors(
                    thumbColor = accentColor,
                    activeTrackColor = accentColor
                )
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text("Normalizar volumen", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Iguala el volumen entre pistas usando loudnessDb",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(checked = state.volumeNormalizationEnabled, onCheckedChange = onVolumeNormChange)
            }
            Spacer(modifier = Modifier.height(18.dp))
        }
    }
}
