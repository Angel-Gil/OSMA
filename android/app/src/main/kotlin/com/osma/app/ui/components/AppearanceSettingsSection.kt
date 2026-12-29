package com.osma.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.osma.app.domain.model.AccentColorPreset
import com.osma.app.domain.model.AmbientIntensity
import com.osma.app.domain.model.AppVisualStyle
import com.osma.app.domain.model.CornerStyle
import com.osma.app.domain.model.PlayerBackdropStyle
import com.osma.app.domain.model.RefreshRatePreference
import com.osma.app.domain.model.TextScalePreference
import com.osma.app.domain.model.ThemeSurfaceMode
import com.osma.app.ui.state.LibraryUiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppearanceSettingsSection(
    uiState: LibraryUiState,
    onSelectVisualStyle: (AppVisualStyle) -> Unit,
    onSelectSurfaceMode: (ThemeSurfaceMode) -> Unit,
    onSelectAccentPreset: (AccentColorPreset) -> Unit,
    onSelectCornerStyle: (CornerStyle) -> Unit,
    onSelectTextScale: (TextScalePreference) -> Unit,
    onSelectRefreshRate: (RefreshRatePreference) -> Unit,
    onSelectBackdropStyle: (PlayerBackdropStyle) -> Unit,
    onToggleBeatPulse: (Boolean) -> Unit,
    onToggleVisualizer: (Boolean) -> Unit,
    onSelectAmbientIntensity: (AmbientIntensity) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text("Apariencia y Efectos Visuales", style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(6.dp))

        SettingChipGroupLabel("Estilo visual")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AppVisualStyle.entries.forEach { style ->
                FilterChip(
                    selected = uiState.visualStyle == style,
                    onClick = { onSelectVisualStyle(style) },
                    label = { Text(style.labelEs) }
                )
            }
        }

        SettingChipGroupLabel("Modo de pantalla")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ThemeSurfaceMode.entries.forEach { mode ->
                FilterChip(
                    selected = uiState.surfaceMode == mode,
                    onClick = { onSelectSurfaceMode(mode) },
                    label = { Text(mode.labelEs) }
                )
            }
        }

        SettingChipGroupLabel("Color de acento")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AccentColorPreset.entries.forEach { preset ->
                FilterChip(
                    selected = uiState.accentPreset == preset,
                    onClick = { onSelectAccentPreset(preset) },
                    label = { Text(preset.labelEs) }
                )
            }
        }

        SettingChipGroupLabel("Esquinas")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CornerStyle.entries.forEach { style ->
                FilterChip(
                    selected = uiState.cornerStyle == style,
                    onClick = { onSelectCornerStyle(style) },
                    label = { Text(style.labelEs) }
                )
            }
        }

        SettingChipGroupLabel("Tamaño de texto")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextScalePreference.entries.forEach { pref ->
                FilterChip(
                    selected = uiState.textScale == pref,
                    onClick = { onSelectTextScale(pref) },
                    label = { Text(pref.labelEs) }
                )
            }
        }

        SettingChipGroupLabel("Tasa de refresco")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            RefreshRatePreference.entries.forEach { pref ->
                FilterChip(
                    selected = uiState.refreshRatePreference == pref,
                    onClick = { onSelectRefreshRate(pref) },
                    label = { Text(pref.labelEs) }
                )
            }
        }

        SettingChipGroupLabel("Fondo del reproductor")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PlayerBackdropStyle.entries.forEach { style ->
                FilterChip(
                    selected = uiState.backdropStyle == style,
                    onClick = { onSelectBackdropStyle(style) },
                    label = { Text(style.labelEs) }
                )
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Cover pulsante al beat / bass", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Switch(checked = uiState.beatPulseEnabled, onCheckedChange = onToggleBeatPulse)
        }
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Visualizador de ondas en reproductor", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Switch(checked = uiState.visualizerEnabled, onCheckedChange = onToggleVisualizer)
        }

        SettingChipGroupLabel("Intensidad ambiental")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AmbientIntensity.entries.forEach { level ->
                FilterChip(
                    selected = uiState.ambientIntensity == level,
                    onClick = { onSelectAmbientIntensity(level) },
                    label = { Text(level.labelEs) }
                )
            }
        }
    }
}

@Composable
private fun SettingChipGroupLabel(text: String) {
    Spacer(modifier = Modifier.height(6.dp))
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
