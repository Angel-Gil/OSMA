package com.ytma.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.unit.dp
import com.ytma.app.domain.model.PlaybackState
import java.util.Locale

private val CROSSFADE_OPTIONS = listOf(0, 2, 4, 6, 8)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AudioTuningSheet(
    playbackState: PlaybackState,
    accentColor: Color,
    onDismiss: () -> Unit,
    onSpeedChange: (Float) -> Unit,
    onPitchChange: (Float) -> Unit,
    onSkipSilenceChange: (Boolean) -> Unit,
    onCrossfadeChange: (Int) -> Unit,
    onVolumeNormChange: (Boolean) -> Unit,
    onReset: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Ajustes de reproducción",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                TextButton(onClick = onReset) {
                    Text(text = "Restablecer", color = accentColor)
                }
            }
            Spacer(modifier = Modifier.height(10.dp))

            TuningSliderRow(
                label = "Velocidad",
                valueLabel = String.format(Locale.US, "%.2fx", playbackState.playbackSpeed),
                value = playbackState.playbackSpeed,
                valueRange = 0.5f..2.0f,
                accentColor = accentColor,
                onValueChange = onSpeedChange
            )
            TuningSliderRow(
                label = "Tono",
                valueLabel = String.format(Locale.US, "%.2fx", playbackState.playbackPitch),
                value = playbackState.playbackPitch,
                valueRange = 0.5f..2.0f,
                accentColor = accentColor,
                onValueChange = onPitchChange
            )
            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "Crossfade entre canciones",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(modifier = Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CROSSFADE_OPTIONS.forEach { seconds ->
                    val selected = playbackState.crossfadeSeconds == seconds
                    FilterChip(
                        selected = selected,
                        onClick = { onCrossfadeChange(seconds) },
                        label = { Text(if (seconds == 0) "Off" else "${seconds}s") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = accentColor.copy(alpha = 0.28f),
                            selectedLabelColor = MaterialTheme.colorScheme.onBackground
                        )
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))

            TuningSwitchRow(
                title = "Saltar silencios",
                subtitle = "Reduce pausas largas al inicio o final de una pista",
                checked = playbackState.skipSilenceEnabled,
                onCheckedChange = onSkipSilenceChange
            )
            TuningSwitchRow(
                title = "Normalizar volumen",
                subtitle = "Iguala el volumen entre distintas canciones",
                checked = playbackState.volumeNormalizationEnabled,
                onCheckedChange = onVolumeNormChange
            )
            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}

@Composable
private fun TuningSliderRow(
    label: String,
    valueLabel: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    accentColor: Color,
    onValueChange: (Float) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onBackground)
        Text(text = valueLabel, style = MaterialTheme.typography.labelLarge, color = accentColor)
    }
    Slider(
        value = value,
        onValueChange = { raw ->
            val stepped = (raw * 20f).toInt() / 20f
            onValueChange(stepped)
        },
        valueRange = valueRange,
        colors = SliderDefaults.colors(
            thumbColor = accentColor,
            activeTrackColor = accentColor
        )
    )
}

@Composable
private fun TuningSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(text = title, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onBackground)
            Text(text = subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
