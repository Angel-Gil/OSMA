package com.ytma.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.ytma.app.R
import com.ytma.app.constants.PlaybackConstants
import com.ytma.app.domain.model.AccentColorPreset
import com.ytma.app.domain.model.AmbientIntensity
import com.ytma.app.domain.model.AppVisualStyle
import com.ytma.app.domain.model.ArtworkCandidates
import com.ytma.app.domain.model.AudioQuality
import com.ytma.app.domain.model.CornerStyle
import com.ytma.app.domain.model.PlayerBackdropStyle
import com.ytma.app.domain.model.RefreshRatePreference
import com.ytma.app.domain.model.TextScalePreference
import com.ytma.app.domain.model.ThemeSurfaceMode
import com.ytma.app.ui.state.LibraryUiState

/**
 * Hoja de ajustes: cuenta opcional, calidad, carpeta de descargas, SponsorBlock y modo OLED/AMOLED.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountSettingsSheet(
    uiState: LibraryUiState,
    appVersionName: String,
    sponsorBlockEnabled: Boolean,
    onToggleSponsorBlock: (Boolean) -> Unit,
    onChangeQualityClick: () -> Unit,
    onOpenEqualizerClick: () -> Unit,
    onCheckUpdatesClick: () -> Unit,
    onChooseDownloadFolder: () -> Unit,
    onResetDownloadFolder: () -> Unit,
    onToggleAskFolder: (Boolean) -> Unit,
    onToggleAskFormat: (Boolean) -> Unit,
    onToggleOledMode: (Boolean) -> Unit,
    onSelectOledTimeout: (Int) -> Unit,
    onToggleWifiOnly: (Boolean) -> Unit = {},
    onToggleBluetoothAutoResume: (Boolean) -> Unit = {},
    onToggleVolumeNorm: (Boolean) -> Unit = {},
    onToggleAutoplay: (Boolean) -> Unit = {},
    onSelectRefreshRate: (RefreshRatePreference) -> Unit = {},
    onSelectBackdropStyle: (PlayerBackdropStyle) -> Unit = {},
    onToggleBeatPulse: (Boolean) -> Unit = {},
    onToggleVisualizer: (Boolean) -> Unit = {},
    onToggleAmoledTheme: (Boolean) -> Unit = {},
    onSelectAmbientIntensity: (AmbientIntensity) -> Unit = {},
    onSelectVisualStyle: (AppVisualStyle) -> Unit = {},
    onSelectSurfaceMode: (ThemeSurfaceMode) -> Unit = {},
    onSelectAccentPreset: (AccentColorPreset) -> Unit = {},
    onSelectCornerStyle: (CornerStyle) -> Unit = {},
    onSelectTextScale: (TextScalePreference) -> Unit = {},
    volumeNormEnabled: Boolean = true,
    onExportBackupClick: () -> Unit = {},
    onImportBackupClick: () -> Unit = {},
    onImportPlaylistClick: () -> Unit = {},
    onToggleWeeklyBackup: (Boolean) -> Unit = {},
    onChooseWeeklyBackupFolder: () -> Unit = {},
    onRunWeeklyBackupNow: () -> Unit = {},
    onToggleListenBrainz: (Boolean) -> Unit = {},
    onSaveListenBrainzToken: (String) -> Unit = {},
    onClearListenBrainzToken: () -> Unit = {},
    onSignInClick: () -> Unit,
    onSignOutClick: () -> Unit,
    onDismiss: () -> Unit
) {
    var settingsQuery by remember { mutableStateOf("") }
    var listenBrainzTokenInput by remember { mutableStateOf("") }
    val normalizedQuery = settingsQuery.trim().lowercase()
    fun matchesSetting(vararg keywords: String): Boolean =
        normalizedQuery.isEmpty() || keywords.any { it.contains(normalizedQuery) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 10.dp)
        ) {
            OutlinedTextField(
                value = settingsQuery,
                onValueChange = { settingsQuery = it },
                placeholder = { Text("Buscar ajuste (ej. AMOLED, Wi-Fi, respaldo)…") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(10.dp))
            if (matchesSetting("cuenta", "google", "sesion", "sesión", "perfil", "login")) {
                AccountSection(uiState, onSignInClick, onSignOutClick, onDismiss)
                HorizontalDivider(modifier = Modifier.padding(vertical = 14.dp))
            }

            if (matchesSetting("descarga", "carpeta", "mp3", "m4a", "calidad", "ecualizador", "eq", "audio", "flac")) {
            Text(stringResource(R.string.downloads_folder_title), style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = uiState.downloadFolderLabel,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onChooseDownloadFolder) {
                    Text(stringResource(R.string.choose_folder))
                }
                if (!uiState.downloadTreeUri.isNullOrBlank()) {
                    TextButton(onClick = onResetDownloadFolder) {
                        Text(stringResource(R.string.reset_folder))
                    }
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.ask_folder_toggle),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f)
                )
                Switch(checked = uiState.askDownloadFolder, onCheckedChange = onToggleAskFolder)
            }
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.ask_format_toggle),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f)
                )
                Switch(checked = !uiState.alwaysUseDownloadOptions, onCheckedChange = onToggleAskFormat)
            }
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "${uiState.preferredFormat.storageKey} · ${qualityLabel(uiState.preferredQuality)}",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = { onDismiss(); onChangeQualityClick() }) {
                    Text(stringResource(R.string.quality_title))
                }
            }
            OutlinedButton(
                onClick = { onDismiss(); onOpenEqualizerClick() },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.open_equalizer))
            }
            HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))
            }

            if (matchesSetting("apariencia", "tema", "amoled", "material", "liquid", "glass", "color", "acento", "esquina", "texto", "120", "hz", "refresco", "aurora", "beat", "visualizador", "ambiental", "claro", "oscuro")) {
            AppearanceSettingsSection(
                uiState = uiState,
                onSelectVisualStyle = onSelectVisualStyle,
                onSelectSurfaceMode = onSelectSurfaceMode,
                onSelectAccentPreset = onSelectAccentPreset,
                onSelectCornerStyle = onSelectCornerStyle,
                onSelectTextScale = onSelectTextScale,
                onSelectRefreshRate = onSelectRefreshRate,
                onSelectBackdropStyle = onSelectBackdropStyle,
                onToggleBeatPulse = onToggleBeatPulse,
                onToggleVisualizer = onToggleVisualizer,
                onSelectAmbientIntensity = onSelectAmbientIntensity
            )
            HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))
            }

            if (matchesSetting("oled", "amoled", "quemado", "pantalla", "protector")) {
            Text(stringResource(R.string.oled_section_title), style = MaterialTheme.typography.titleMedium)
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.oled_mode_toggle),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f)
                )
                Switch(checked = uiState.oledModeEnabled, onCheckedChange = onToggleOledMode)
            }
            if (uiState.oledModeEnabled) {
                Text(
                    text = stringResource(R.string.oled_timeout_label),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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

            HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))
            }
            if (matchesSetting("sponsorblock", "wifi", "wi-fi", "bluetooth", "audifonos", "audífonos", "volumen", "normalizar", "autoplay", "cola")) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.sponsorblock_toggle),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f)
                )
                Switch(checked = sponsorBlockEnabled, onCheckedChange = onToggleSponsorBlock)
            }
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Solo Wi-Fi (descargas y pre-carga)",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f)
                )
                Switch(checked = uiState.wifiOnlyDownloads, onCheckedChange = onToggleWifiOnly)
            }
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Reanudar al conectar Bluetooth/audífonos",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f)
                )
                Switch(checked = uiState.bluetoothAutoResume, onCheckedChange = onToggleBluetoothAutoResume)
            }
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Normalizar volumen automático",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f)
                )
                Switch(checked = volumeNormEnabled, onCheckedChange = onToggleVolumeNorm)
            }
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Autoplay (cola infinita inteligente)",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f)
                )
                Switch(checked = uiState.autoplayEnabled, onCheckedChange = onToggleAutoplay)
            }
            HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))
            }
            if (matchesSetting("listenbrainz", "scrobble", "scrobbling", "historial", "token", "lastfm")) {
                Text("ListenBrainz (Scrobbling opcional)", style = MaterialTheme.typography.titleMedium)
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Enviar canciones escuchadas", style = MaterialTheme.typography.bodyMedium)
                        val accountLabel = when {
                            uiState.listenBrainzHasToken && !uiState.listenBrainzUsername.isNullOrBlank() ->
                                "Conectado como @${uiState.listenBrainzUsername}"
                            uiState.listenBrainzHasToken -> "Token guardado (cifrado)"
                            else -> "Sin configurar · Token cifrado con Keystore"
                        }
                        Text(
                            text = accountLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = uiState.listenBrainzEnabled,
                        onCheckedChange = onToggleListenBrainz,
                        enabled = uiState.listenBrainzHasToken || uiState.listenBrainzEnabled
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = listenBrainzTokenInput,
                    onValueChange = { listenBrainzTokenInput = it },
                    placeholder = { Text("Pega tu User Token de ListenBrainz") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = {
                            onSaveListenBrainzToken(listenBrainzTokenInput)
                            listenBrainzTokenInput = ""
                        },
                        enabled = !uiState.isValidatingListenBrainz && listenBrainzTokenInput.isNotBlank(),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(if (uiState.isValidatingListenBrainz) "Validando…" else "Validar y guardar")
                    }
                    if (uiState.listenBrainzHasToken) {
                        OutlinedButton(onClick = onClearListenBrainzToken) {
                            Text("Borrar")
                        }
                    }
                }
                uiState.listenBrainzStatus?.let { status ->
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = status,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))
            }
            if (matchesSetting("respaldo", "backup", "json", "semanal", "importar", "playlist", "m3u", "csv", "spotify", "actualizacion", "actualización", "version", "versión")) {
            Text("Respaldo e importación", style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(onClick = { onDismiss(); onExportBackupClick() }, modifier = Modifier.weight(1f)) {
                    Text("Exportar .json")
                }
                OutlinedButton(onClick = { onDismiss(); onImportBackupClick() }, modifier = Modifier.weight(1f)) {
                    Text("Importar .json")
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            OutlinedButton(onClick = { onDismiss(); onImportPlaylistClick() }, modifier = Modifier.fillMaxWidth()) {
                Text("Importar playlist (M3U / CSV / Spotify)")
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Respaldo automático semanal", style = MaterialTheme.typography.bodyMedium)
                    val dateLabel = if (uiState.lastWeeklyBackupMs > 0L) {
                        SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date(uiState.lastWeeklyBackupMs))
                    } else {
                        "Aún no ejecutado"
                    }
                    Text(
                        text = "${uiState.weeklyBackupFolderLabel} · Último: $dateLabel",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(checked = uiState.weeklyBackupEnabled, onCheckedChange = onToggleWeeklyBackup)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(onClick = onChooseWeeklyBackupFolder, modifier = Modifier.weight(1f)) {
                    Text("Carpeta semanal")
                }
                OutlinedButton(onClick = onRunWeeklyBackupNow, modifier = Modifier.weight(1f)) {
                    Text("Respaldar ahora")
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedButton(
                onClick = { onDismiss(); onCheckUpdatesClick() },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("${stringResource(R.string.check_updates_action)} (v$appVersionName)")
            }
            }
            Spacer(modifier = Modifier.height(22.dp))
        }
    }
}

@Composable
private fun AccountSection(
    uiState: LibraryUiState,
    onSignInClick: () -> Unit,
    onSignOutClick: () -> Unit,
    onDismiss: () -> Unit
) {
    if (uiState.isSignedIn) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ArtworkImage(
                candidates = ArtworkCandidates(uiState.profile?.avatarUrl, null),
                contentDescription = uiState.profile?.name,
                modifier = Modifier.size(44.dp).clip(CircleShape)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(uiState.profile?.name ?: "YouTube Music", style = MaterialTheme.typography.titleMedium)
                uiState.profile?.handle?.takeIf { it.isNotBlank() }?.let {
                    Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            OutlinedButton(onClick = { onSignOutClick(); onDismiss() }) {
                Text(stringResource(R.string.sign_out))
            }
        }
    } else {
        Text(
            text = stringResource(R.string.account_optional_title),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = stringResource(R.string.account_optional_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(12.dp))
        Button(onClick = { onDismiss(); onSignInClick() }, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.sign_in_cta))
        }
    }
}

@Composable
private fun qualityLabel(quality: AudioQuality): String = when (quality) {
    AudioQuality.HIGH -> stringResource(R.string.quality_high)
    AudioQuality.NORMAL -> stringResource(R.string.quality_normal)
    AudioQuality.LOW -> stringResource(R.string.quality_low)
}
