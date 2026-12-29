package com.osma.app.ui.screens

import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BlurOn
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.osma.app.R
import com.osma.app.constants.PlaybackConstants
import com.osma.app.domain.model.AccentColorPreset
import com.osma.app.domain.model.AmbientIntensity
import com.osma.app.domain.model.AppVisualStyle
import com.osma.app.domain.model.AudioQuality
import com.osma.app.domain.model.CornerStyle
import com.osma.app.domain.model.DownloadFormat
import com.osma.app.domain.model.LyricsAlignmentPref
import com.osma.app.domain.model.LyricsAppearanceConfig
import com.osma.app.domain.model.LyricsFontSizePref
import com.osma.app.domain.model.LyricsFontWeightPref
import com.osma.app.domain.model.PlayerBackdropStyle
import com.osma.app.domain.model.PlayerColorSource
import com.osma.app.domain.model.RefreshRatePreference
import com.osma.app.domain.model.SecretYoutubeGate
import com.osma.app.domain.model.TextScalePreference
import com.osma.app.domain.model.ThemeSurfaceMode
import com.osma.app.domain.model.VideoQuality
import com.osma.app.ui.components.OsmaGroupedSection
import com.osma.app.ui.components.OsmaSettingsNavRow
import com.osma.app.ui.components.OsmaSettingsSwitchRow
import com.osma.app.ui.state.LibraryUiState
import com.osma.app.ui.theme.contrastOnColor
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val SETTINGS_TRANSLATION_LANGS = listOf("es" to "Español", "en" to "Inglés", "pt" to "Portugués", "fr" to "Francés")

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SettingsAudioQualityPage(
    uiState: LibraryUiState,
    onSelectStreamingQuality: (AudioQuality) -> Unit,
    onSelectDownloadQuality: (AudioQuality) -> Unit,
    onSelectDownloadFormat: (DownloadFormat) -> Unit,
    onToggleAskFormat: (Boolean) -> Unit
) {
    OsmaGroupedSection(title = "Reproducción (Streaming)") {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "Actual: ${settingsQualityLabel(uiState.preferredQuality)} (${uiState.preferredQuality.bitRateHint})",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onBackground
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AudioQuality.entries.forEach { quality ->
                    FilterChip(
                        selected = uiState.preferredQuality == quality,
                        onClick = { onSelectStreamingQuality(quality) },
                        label = { Text(settingsQualityLabel(quality)) }
                    )
                }
            }
            Text(
                text = "YouTube Music entrega Opus o AAC según disponibilidad. Toca la píldora de calidad en el reproductor para ver el códec exacto.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
    Spacer(modifier = Modifier.height(14.dp))
    OsmaGroupedSection(title = "Calidad de descarga") {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "Actual: ${settingsQualityLabel(uiState.downloadQuality)} (${uiState.downloadQuality.bitRateHint})",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onBackground
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AudioQuality.entries.forEach { quality ->
                    FilterChip(
                        selected = uiState.downloadQuality == quality,
                        onClick = { onSelectDownloadQuality(quality) },
                        label = { Text(settingsQualityLabel(quality)) }
                    )
                }
            }
            Text(
                text = "Usa Ahorro de datos para ocupar menos espacio sin afectar la calidad al reproducir en streaming.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
    Spacer(modifier = Modifier.height(14.dp))
    OsmaGroupedSection(title = "Formato de descarga") {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DownloadFormat.entries.forEach { format ->
                    FilterChip(
                        selected = uiState.preferredFormat == format,
                        onClick = { onSelectDownloadFormat(format) },
                        label = { Text(format.storageKey) }
                    )
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
        OsmaSettingsSwitchRow(
            title = stringResource(R.string.ask_format_toggle),
            checked = !uiState.alwaysUseDownloadOptions,
            onCheckedChange = onToggleAskFormat
        )
    }
}

@Composable
internal fun SettingsPlaybackPage(
    uiState: LibraryUiState,
    sponsorBlockEnabled: Boolean,
    volumeNormEnabled: Boolean,
    onToggleSponsorBlock: (Boolean) -> Unit,
    onToggleVolumeNorm: (Boolean) -> Unit,
    onToggleAutoplay: (Boolean) -> Unit,
    onTogglePreferTopicAudio: (Boolean) -> Unit,
    onToggleBluetoothAutoResume: (Boolean) -> Unit
) {
    OsmaGroupedSection(title = "Comportamiento") {
        OsmaSettingsSwitchRow(
            title = "Autoplay (cola infinita inteligente)",
            subtitle = "Agrega canciones similares al final de la cola",
            checked = uiState.autoplayEnabled,
            onCheckedChange = onToggleAutoplay
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
        OsmaSettingsSwitchRow(
            title = "Priorizar versión oficial (Topic)",
            subtitle = "Usa pistas de estudio en Selección rápida, mixes y reproducción cuando existan",
            checked = uiState.preferTopicAudio,
            onCheckedChange = onTogglePreferTopicAudio
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
        OsmaSettingsSwitchRow(
            title = "Normalizar volumen automático",
            subtitle = "Equilibra diferencias entre pistas usando loudnessDb",
            checked = volumeNormEnabled,
            onCheckedChange = onToggleVolumeNorm
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
        OsmaSettingsSwitchRow(
            title = stringResource(R.string.sponsorblock_toggle),
            subtitle = "Omite intros y segmentos no musicales",
            checked = sponsorBlockEnabled,
            onCheckedChange = onToggleSponsorBlock
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
        OsmaSettingsSwitchRow(
            title = "Reanudar con Bluetooth / audífonos",
            subtitle = "Continúa al reconectar un dispositivo de audio",
            checked = uiState.bluetoothAutoResume,
            onCheckedChange = onToggleBluetoothAutoResume
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SettingsLyricsPage(
    appearance: LyricsAppearanceConfig,
    onToggleRomanization: (Boolean) -> Unit,
    onToggleTranslation: (Boolean) -> Unit,
    onSelectTranslationLang: (String) -> Unit,
    onSelectFontSize: (LyricsFontSizePref) -> Unit,
    onSelectFontWeight: (LyricsFontWeightPref) -> Unit,
    onSelectAlignment: (LyricsAlignmentPref) -> Unit
) {
    OsmaGroupedSection(title = "Traducción y lectura") {
        OsmaSettingsSwitchRow(
            title = "Romanización automática",
            subtitle = "Muestra lectura latina para japonés, coreano y cirílico",
            checked = appearance.showRomanization,
            onCheckedChange = onToggleRomanization
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
        OsmaSettingsSwitchRow(
            title = "Traducir letra",
            subtitle = "Traducción bajo demanda con caché local",
            checked = appearance.showTranslation,
            onCheckedChange = onToggleTranslation
        )
        if (appearance.showTranslation) {
            Column(modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 12.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SETTINGS_TRANSLATION_LANGS.forEach { (code, label) ->
                        FilterChip(
                            selected = appearance.translationTargetLang == code,
                            onClick = { onSelectTranslationLang(code) },
                            label = { Text(label) }
                        )
                    }
                }
            }
        }
    }
    Spacer(modifier = Modifier.height(14.dp))
    OsmaGroupedSection(title = "Tipografía") {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Tamaño de letra", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LyricsFontSizePref.entries.forEach { pref ->
                    FilterChip(
                        selected = appearance.fontSize == pref,
                        onClick = { onSelectFontSize(pref) },
                        label = { Text(pref.labelEs) }
                    )
                }
            }
            Text("Peso", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LyricsFontWeightPref.entries.forEach { pref ->
                    FilterChip(
                        selected = appearance.fontWeight == pref,
                        onClick = { onSelectFontWeight(pref) },
                        label = { Text(pref.labelEs) }
                    )
                }
            }
            Text("Alineación", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LyricsAlignmentPref.entries.forEach { pref ->
                    FilterChip(
                        selected = appearance.alignment == pref,
                        onClick = { onSelectAlignment(pref) },
                        label = { Text(pref.labelEs) }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SettingsAppearancePage(
    uiState: LibraryUiState,
    onSelectVisualStyle: (AppVisualStyle) -> Unit,
    onSelectSurfaceMode: (ThemeSurfaceMode) -> Unit,
    onSelectAccentPreset: (AccentColorPreset) -> Unit,
    onSelectPlayerColorSource: (PlayerColorSource) -> Unit,
    onSelectCornerStyle: (CornerStyle) -> Unit,
    onSelectTextScale: (TextScalePreference) -> Unit,
    onSelectAmbientIntensity: (AmbientIntensity) -> Unit
) {
    val accent = MaterialTheme.colorScheme.primary
    val dividerColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)

    OsmaGroupedSection(title = "Estilo de la app") {
        val styleItems = listOf(
            Triple(AppVisualStyle.OSMA_AMOLED, Icons.Filled.GraphicEq, "Diseño limpio clásico con colores personalizables"),
            Triple(AppVisualStyle.MATERIAL_YOU, Icons.Filled.Palette, "Usa los colores dinámicos del fondo de tu teléfono"),
            Triple(AppVisualStyle.LIQUID_GLASS, Icons.Filled.BlurOn, "Cristal translúcido con refracción óptica sobre el color")
        )
        styleItems.forEachIndexed { idx, (style, icon, desc) ->
            val selected = uiState.visualStyle == style
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectVisualStyle(style) }
                    .background(if (selected) accent.copy(alpha = 0.12f) else Color.Transparent)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (selected) accent.copy(alpha = 0.24f) else MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(21.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = style.labelEs,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = desc,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (selected) {
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(accent),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = null,
                            tint = contrastOnColor(accent),
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }
            if (idx < styleItems.lastIndex) HorizontalDivider(color = dividerColor, modifier = Modifier.padding(start = 68.dp))
        }
    }

    Spacer(modifier = Modifier.height(14.dp))
    OsmaGroupedSection(title = "Modo de pantalla") {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val modePreview = listOf(
                Triple(ThemeSurfaceMode.DARK, "Oscuro", Color(0xFF1B1E28)),
                Triple(ThemeSurfaceMode.AMOLED, "AMOLED puro", Color.Black),
                Triple(ThemeSurfaceMode.LIGHT, "Claro", Color(0xFFF6F7FB))
            )
            modePreview.forEach { (mode, label, previewBg) ->
                val selected = uiState.surfaceMode == mode
                val tileShape = RoundedCornerShape(16.dp)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(tileShape)
                        .background(if (selected) accent.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                        .border(
                            width = if (selected) 1.5.dp else 1.dp,
                            color = if (selected) accent else dividerColor,
                            shape = tileShape
                        )
                        .clickable { onSelectSurfaceMode(mode) }
                        .padding(vertical = 12.dp, horizontal = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(previewBg)
                            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        if (selected) {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = null,
                                tint = contrastOnColor(previewBg),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) accent else MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }

    Spacer(modifier = Modifier.height(14.dp))
    OsmaGroupedSection(title = "Color del reproductor") {
        val colorSources = listOf(
            Triple(
                PlayerColorSource.ALBUM_ART,
                "Colores de la portada",
                "Adapta el fondo y controles a la carátula de cada canción"
            ),
            Triple(
                PlayerColorSource.STATIC_THEME,
                "Color estático",
                "Mantiene siempre el color fijo de tu tema o paleta"
            )
        )
        colorSources.forEachIndexed { idx, (source, title, desc) ->
            val selected = uiState.playerColorSource == source
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectPlayerColorSource(source) }
                    .background(if (selected) accent.copy(alpha = 0.12f) else Color.Transparent)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Filled.AutoAwesome,
                    contentDescription = null,
                    tint = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = desc,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (selected) {
                    Icon(Icons.Filled.Check, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
                }
            }
            if (idx == 0) HorizontalDivider(color = dividerColor, modifier = Modifier.padding(start = 48.dp))
        }
        HorizontalDivider(color = dividerColor)
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Intensidad ambiental",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = "Controla qué tanto se tiñe el fondo con el color activo.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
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

    Spacer(modifier = Modifier.height(14.dp))
    OsmaGroupedSection(title = "Paleta de colores") {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (uiState.visualStyle == AppVisualStyle.MATERIAL_YOU) {
                Text(
                    text = "Material You usa los colores del fondo de tu teléfono. Estas paletas aplican en OSMA y Liquid Glass.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f))
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                AccentColorPreset.entries.forEach { preset ->
                    val selected = uiState.accentPreset == preset
                    val primarySwatch = Color(preset.primaryArgb)
                    val secondarySwatch = Color(preset.secondaryArgb)
                    Column(
                        modifier = Modifier
                            .width(74.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onSelectAccentPreset(preset) }
                            .padding(vertical = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(Brush.linearGradient(listOf(primarySwatch, secondarySwatch)))
                                .border(
                                    width = if (selected) 2.5.dp else 1.dp,
                                    color = if (selected) MaterialTheme.colorScheme.onBackground else dividerColor,
                                    shape = CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (selected) {
                                Icon(
                                    imageVector = Icons.Filled.Check,
                                    contentDescription = null,
                                    tint = contrastOnColor(primarySwatch),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Text(
                            text = preset.labelEs,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                            color = if (selected) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }

    Spacer(modifier = Modifier.height(14.dp))
    OsmaGroupedSection(title = "Forma y texto") {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Esquinas", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CornerStyle.entries.forEach { style ->
                    FilterChip(selected = uiState.cornerStyle == style, onClick = { onSelectCornerStyle(style) }, label = { Text(style.labelEs) })
                }
            }
            Text("Tamaño de texto", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextScalePreference.entries.forEach { pref ->
                    FilterChip(selected = uiState.textScale == pref, onClick = { onSelectTextScale(pref) }, label = { Text(pref.labelEs) })
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SettingsEffectsDisplayPage(
    uiState: LibraryUiState,
    onSelectRefreshRate: (RefreshRatePreference) -> Unit,
    onSelectBackdropStyle: (PlayerBackdropStyle) -> Unit,
    onToggleBeatPulse: (Boolean) -> Unit,
    onToggleVisualizer: (Boolean) -> Unit,
    onToggleOledMode: (Boolean) -> Unit,
    onSelectOledTimeout: (Int) -> Unit
) {
    OsmaGroupedSection(title = "Reproductor y fluidez") {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Tasa de refresco", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RefreshRatePreference.entries.forEach { pref ->
                    FilterChip(selected = uiState.refreshRatePreference == pref, onClick = { onSelectRefreshRate(pref) }, label = { Text(pref.labelEs) })
                }
            }
            Text("Fondo del reproductor", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PlayerBackdropStyle.entries.forEach { style ->
                    FilterChip(selected = uiState.backdropStyle == style, onClick = { onSelectBackdropStyle(style) }, label = { Text(style.labelEs) })
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
        OsmaSettingsSwitchRow(
            title = "Cover pulsante al beat / bass",
            checked = uiState.beatPulseEnabled,
            onCheckedChange = onToggleBeatPulse
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
        OsmaSettingsSwitchRow(
            title = "Visualizador de ondas en reproductor",
            checked = uiState.visualizerEnabled,
            onCheckedChange = onToggleVisualizer
        )
    }
    Spacer(modifier = Modifier.height(14.dp))
    OsmaGroupedSection(title = stringResource(R.string.oled_section_title)) {
        OsmaSettingsSwitchRow(
            title = stringResource(R.string.oled_mode_toggle),
            subtitle = "Evita quemado de píxeles con pantalla negra y carátula móvil",
            checked = uiState.oledModeEnabled,
            onCheckedChange = onToggleOledMode
        )
        if (uiState.oledModeEnabled) {
            Column(modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 12.dp)) {
                Text(stringResource(R.string.oled_timeout_label), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PlaybackConstants.OLED_TIMEOUT_OPTIONS_SECONDS.forEach { seconds ->
                        val label = if (seconds >= 60) "${seconds / 60} min" else "$seconds s"
                        FilterChip(
                            selected = uiState.oledTimeoutSeconds == seconds,
                            onClick = { onSelectOledTimeout(seconds) },
                            label = { Text(label) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun SettingsDownloadsPage(
    uiState: LibraryUiState,
    onChooseDownloadFolder: () -> Unit,
    onResetDownloadFolder: () -> Unit,
    onToggleAskFolder: (Boolean) -> Unit,
    onToggleAskFormat: (Boolean) -> Unit,
    onToggleWifiOnly: (Boolean) -> Unit
) {
    OsmaGroupedSection(title = stringResource(R.string.downloads_folder_title)) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(uiState.downloadFolderLabel, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(modifier = Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onChooseDownloadFolder) { Text(stringResource(R.string.choose_folder)) }
                if (!uiState.downloadTreeUri.isNullOrBlank()) {
                    TextButton(onClick = onResetDownloadFolder) { Text(stringResource(R.string.reset_folder)) }
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
        OsmaSettingsSwitchRow(title = stringResource(R.string.ask_folder_toggle), checked = uiState.askDownloadFolder, onCheckedChange = onToggleAskFolder)
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
        OsmaSettingsSwitchRow(title = stringResource(R.string.ask_format_toggle), checked = !uiState.alwaysUseDownloadOptions, onCheckedChange = onToggleAskFormat)
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
        OsmaSettingsSwitchRow(title = "Solo Wi-Fi (descargas y pre-carga)", checked = uiState.wifiOnlyDownloads, onCheckedChange = onToggleWifiOnly)
    }
}

@Composable
internal fun SettingsBackupPage(
    uiState: LibraryUiState,
    onExportBackupClick: () -> Unit,
    onImportBackupClick: () -> Unit,
    onToggleWeeklyBackup: (Boolean) -> Unit,
    onChooseWeeklyBackupFolder: () -> Unit,
    onRunWeeklyBackupNow: () -> Unit
) {
    OsmaGroupedSection(title = "Copia manual JSON") {
        Row(modifier = Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onExportBackupClick, modifier = Modifier.weight(1f)) { Text("Exportar .json") }
            OutlinedButton(onClick = onImportBackupClick, modifier = Modifier.weight(1f)) { Text("Importar .json") }
        }
    }
    Spacer(modifier = Modifier.height(14.dp))
    OsmaGroupedSection(title = "Respaldo semanal automático") {
        val dateLabel = if (uiState.lastWeeklyBackupMs > 0L) {
            SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date(uiState.lastWeeklyBackupMs))
        } else {
            "Aún no ejecutado"
        }
        OsmaSettingsSwitchRow(
            title = "Activar respaldo semanal",
            subtitle = "${uiState.weeklyBackupFolderLabel} · Último: $dateLabel",
            checked = uiState.weeklyBackupEnabled,
            onCheckedChange = onToggleWeeklyBackup
        )
        Row(modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onChooseWeeklyBackupFolder, modifier = Modifier.weight(1f)) { Text("Carpeta semanal") }
            OutlinedButton(onClick = onRunWeeklyBackupNow, modifier = Modifier.weight(1f)) { Text("Respaldar ahora") }
        }
    }
}

@Composable
internal fun SettingsListenBrainzPage(
    uiState: LibraryUiState,
    accentColor: Color,
    onToggleListenBrainz: (Boolean) -> Unit,
    onSaveListenBrainzToken: (String) -> Unit,
    onClearListenBrainzToken: () -> Unit
) {
    var tokenInput by remember { mutableStateOf("") }
    OsmaGroupedSection(title = "Scrobbling cifrado") {
        val accountLabel = when {
            uiState.listenBrainzHasToken && !uiState.listenBrainzUsername.isNullOrBlank() -> "Conectado como @${uiState.listenBrainzUsername}"
            uiState.listenBrainzHasToken -> "Token guardado (cifrado)"
            else -> "Sin configurar · Token cifrado con Keystore"
        }
        OsmaSettingsSwitchRow(
            title = "Enviar canciones escuchadas",
            subtitle = accountLabel,
            checked = uiState.listenBrainzEnabled,
            enabled = uiState.listenBrainzHasToken || uiState.listenBrainzEnabled,
            onCheckedChange = onToggleListenBrainz
        )
        Column(modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 14.dp)) {
            OutlinedTextField(
                value = tokenInput,
                onValueChange = { tokenInput = it },
                placeholder = { Text("Pega tu User Token de ListenBrainz") },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = {
                        onSaveListenBrainzToken(tokenInput)
                        tokenInput = ""
                    },
                    enabled = !uiState.isValidatingListenBrainz && tokenInput.isNotBlank(),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(if (uiState.isValidatingListenBrainz) "Validando…" else "Validar y guardar")
                }
                if (uiState.listenBrainzHasToken) {
                    OutlinedButton(onClick = onClearListenBrainzToken) { Text("Borrar") }
                }
            }
            uiState.listenBrainzStatus?.let { status ->
                Spacer(modifier = Modifier.height(6.dp))
                Text(text = status, style = MaterialTheme.typography.labelSmall, color = accentColor)
            }
        }
    }
}

@Composable
internal fun SettingsAboutPage(
    appVersionName: String,
    accentColor: Color,
    secretYoutubeUnlocked: Boolean,
    onUnlockSecretYoutube: () -> Unit,
    onOpenSecretYoutube: () -> Unit,
    onCheckUpdatesClick: () -> Unit
) {
    val context = LocalContext.current
    var versionTaps by remember { mutableIntStateOf(0) }
    var showCodeDialog by remember { mutableStateOf(false) }
    var codeInput by remember { mutableStateOf("") }
    var codeError by remember { mutableStateOf<String?>(null) }

    val handleVersionTap: () -> Unit = {
        if (secretYoutubeUnlocked) {
            onOpenSecretYoutube()
        } else {
            val nextTaps = versionTaps + 1
            if (nextTaps >= SecretYoutubeGate.REQUIRED_TAPS) {
                versionTaps = 0
                codeInput = ""
                codeError = null
                showCodeDialog = true
            } else {
                versionTaps = nextTaps
            }
        }
    }

    val openExternalUrl: (String) -> Unit = { url ->
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
    }
    OsmaGroupedSection(title = "Aplicación") {
        Column(
            modifier = Modifier.fillMaxWidth().padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(accentColor.copy(alpha = 0.22f))
                    .clickable(onClick = handleVersionTap),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Filled.GraphicEq, contentDescription = null, tint = accentColor, modifier = Modifier.size(32.dp))
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text("OSMA", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(
                text = "Versión $appVersionName",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.clickable(onClick = handleVersionTap).padding(vertical = 4.dp, horizontal = 8.dp)
            )
            if (!secretYoutubeUnlocked && versionTaps in 4 until SecretYoutubeGate.REQUIRED_TAPS) {
                val remaining = SecretYoutubeGate.REQUIRED_TAPS - versionTaps
                Text(
                    text = "Faltan $remaining toques…",
                    style = MaterialTheme.typography.labelSmall,
                    color = accentColor
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "Cliente nativo con motor Rust, reproducción sin cortes, DSP de 10 bandas, letras sincronizadas, FLAC offline y DLNA local. 100% funcional sin cuenta.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(14.dp))
            Button(onClick = onCheckUpdatesClick, modifier = Modifier.fillMaxWidth()) {
                Text("${stringResource(R.string.check_updates_action)} (v$appVersionName)")
            }
        }
    }
    Spacer(modifier = Modifier.height(14.dp))
    OsmaGroupedSection(title = "Proyecto y apoyo") {
        OsmaSettingsNavRow(
            icon = Icons.Filled.Code,
            title = "GitHub",
            subtitle = "github.com/Angel-Gil/OSMA",
            accentColor = accentColor,
            onClick = { openExternalUrl(PlaybackConstants.GITHUB_REPO_URL) }
        )
        HorizontalDivider(
            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.22f),
            modifier = Modifier.padding(start = 62.dp)
        )
        OsmaSettingsNavRow(
            icon = Icons.Filled.Favorite,
            title = "Apóyame",
            subtitle = "buymeacoffee.com/angelgil05",
            accentColor = accentColor,
            onClick = { openExternalUrl(PlaybackConstants.SUPPORT_BUYMEACOFFEE_URL) }
        )
    }

    if (showCodeDialog) {
        AlertDialog(
            onDismissRequest = { showCodeDialog = false },
            title = { Text("Código de acceso") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = codeInput,
                        onValueChange = {
                            codeInput = it.filter(Char::isDigit).take(8)
                            codeError = null
                        },
                        placeholder = { Text("Ingresa el código") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (!codeError.isNullOrBlank()) {
                        Text(
                            text = codeError.orEmpty(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (SecretYoutubeGate.isValidCode(codeInput)) {
                        showCodeDialog = false
                        onUnlockSecretYoutube()
                        onOpenSecretYoutube()
                    } else {
                        codeError = "Código incorrecto"
                    }
                }) {
                    Text("Entrar")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCodeDialog = false }) { Text("Cancelar") }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SettingsSecretYoutubePage(
    uiState: LibraryUiState,
    onToggleYoutubeMode: (Boolean) -> Unit,
    onSelectVideoQuality: (VideoQuality) -> Unit,
    onGoToOsmaVideo: () -> Unit,
    onClearVideoData: () -> Unit,
    onHideSecretYoutube: () -> Unit
) {
    Button(
        onClick = onGoToOsmaVideo,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text("Ir a OSMA Video")
    }
    Spacer(modifier = Modifier.height(14.dp))
    OsmaGroupedSection(title = "OSMA Video") {
        OsmaSettingsSwitchRow(
            title = "Activar Modo YouTube",
            subtitle = "Cambia Inicio, Búsqueda y el reproductor a videos de YouTube. Al desactivarlo, OSMA Music vuelve a ser 100% música.",
            checked = uiState.youtubeModeEnabled,
            onCheckedChange = onToggleYoutubeMode
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "Calidad de video preferida",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onBackground
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                VideoQuality.entries.forEach { quality ->
                    FilterChip(
                        selected = uiState.videoQuality == quality,
                        onClick = { onSelectVideoQuality(quality) },
                        label = { Text(quality.labelEs) }
                    )
                }
            }
            Text(
                text = "La reproducción continúa solo con audio al minimizar o apagar la pantalla (sin ventana flotante) para ahorrar datos y batería.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
    Spacer(modifier = Modifier.height(14.dp))
    OsmaGroupedSection(title = "Privacidad") {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "Puedes ocultar de nuevo esta sección. Para volver a abrirla necesitarás repetir los 7 toques y el código.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedButton(onClick = onClearVideoData, modifier = Modifier.fillMaxWidth()) {
                Text("Limpiar historial y recomendaciones de video")
            }
            OutlinedButton(onClick = onHideSecretYoutube, modifier = Modifier.fillMaxWidth()) {
                Text("Ocultar Modo YouTube")
            }
        }
    }
}

internal fun settingsQualityLabel(quality: AudioQuality): String = when (quality) {
    AudioQuality.HIGH -> "Alta"
    AudioQuality.NORMAL -> "Media"
    AudioQuality.LOW -> "Ahorro de datos"
}

internal fun shortQualityLabel(quality: AudioQuality): String = when (quality) {
    AudioQuality.HIGH -> "Alta"
    AudioQuality.NORMAL -> "Media"
    AudioQuality.LOW -> "Ahorro"
}
