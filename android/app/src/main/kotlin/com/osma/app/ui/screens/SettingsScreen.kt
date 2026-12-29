package com.osma.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.TrackChanges
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.osma.app.domain.model.AccentColorPreset
import com.osma.app.domain.model.AmbientIntensity
import com.osma.app.domain.model.AppVisualStyle
import com.osma.app.domain.model.ArtworkCandidates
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
import com.osma.app.domain.model.TextScalePreference
import com.osma.app.domain.model.ThemeSurfaceMode
import com.osma.app.domain.model.VideoQuality
import com.osma.app.ui.components.ArtworkImage
import com.osma.app.ui.components.OsmaCircleIconButton
import com.osma.app.ui.components.OsmaGroupedSection
import com.osma.app.ui.components.OsmaSettingsNavRow
import com.osma.app.ui.components.osmaGlassBorderColor
import com.osma.app.ui.components.osmaGlassContainerColor
import com.osma.app.ui.components.osmaGlassSurface
import com.osma.app.ui.state.LibraryUiState
import com.osma.app.ui.theme.rememberOsmaWindowMetrics

private data class HubRowSpec(
    val icon: ImageVector,
    val title: String,
    val subtitle: String,
    val keywords: List<String>,
    val onClick: () -> Unit
)

@Composable
fun SettingsScreen(
    uiState: LibraryUiState,
    appVersionName: String,
    sponsorBlockEnabled: Boolean,
    volumeNormEnabled: Boolean,
    lyricsAppearance: LyricsAppearanceConfig,
    accentColor: Color,
    onBack: () -> Unit,
    onSignInClick: () -> Unit,
    onSignOutClick: () -> Unit,
    onSelectStreamingQuality: (AudioQuality) -> Unit,
    onSelectDownloadQuality: (AudioQuality) -> Unit,
    onSelectDownloadFormat: (DownloadFormat) -> Unit,
    onOpenEqualizerClick: () -> Unit,
    onOpenAudioTuningClick: () -> Unit,
    onToggleSponsorBlock: (Boolean) -> Unit,
    onToggleVolumeNorm: (Boolean) -> Unit,
    onToggleAutoplay: (Boolean) -> Unit,
    onTogglePreferTopicAudio: (Boolean) -> Unit,
    onToggleBluetoothAutoResume: (Boolean) -> Unit,
    onToggleLyricsRomanization: (Boolean) -> Unit,
    onToggleLyricsTranslation: (Boolean) -> Unit,
    onSelectLyricsTranslationLang: (String) -> Unit,
    onSelectLyricsFontSize: (LyricsFontSizePref) -> Unit,
    onSelectLyricsFontWeight: (LyricsFontWeightPref) -> Unit,
    onSelectLyricsAlignment: (LyricsAlignmentPref) -> Unit,
    onSelectVisualStyle: (AppVisualStyle) -> Unit,
    onSelectSurfaceMode: (ThemeSurfaceMode) -> Unit,
    onSelectAccentPreset: (AccentColorPreset) -> Unit,
    onSelectPlayerColorSource: (PlayerColorSource) -> Unit,
    onSelectCornerStyle: (CornerStyle) -> Unit,
    onSelectTextScale: (TextScalePreference) -> Unit,
    onSelectAmbientIntensity: (AmbientIntensity) -> Unit,
    onSelectRefreshRate: (RefreshRatePreference) -> Unit,
    onSelectBackdropStyle: (PlayerBackdropStyle) -> Unit,
    onToggleBeatPulse: (Boolean) -> Unit,
    onToggleVisualizer: (Boolean) -> Unit,
    onToggleOledMode: (Boolean) -> Unit,
    onSelectOledTimeout: (Int) -> Unit,
    onImportPlaylistClick: () -> Unit,
    onOpenLocalFoldersClick: () -> Unit,
    onChooseDownloadFolder: () -> Unit,
    onResetDownloadFolder: () -> Unit,
    onToggleAskFolder: (Boolean) -> Unit,
    onToggleAskFormat: (Boolean) -> Unit,
    onToggleWifiOnly: (Boolean) -> Unit,
    onExportBackupClick: () -> Unit,
    onImportBackupClick: () -> Unit,
    onToggleWeeklyBackup: (Boolean) -> Unit,
    onChooseWeeklyBackupFolder: () -> Unit,
    onRunWeeklyBackupNow: () -> Unit,
    onToggleListenBrainz: (Boolean) -> Unit,
    onSaveListenBrainzToken: (String) -> Unit,
    onClearListenBrainzToken: () -> Unit,
    onUnlockSecretYoutube: () -> Unit,
    onHideSecretYoutube: () -> Unit,
    onToggleYoutubeMode: (Boolean) -> Unit,
    onSelectVideoQuality: (VideoQuality) -> Unit,
    onGoToOsmaVideo: () -> Unit,
    onExitOsmaVideo: () -> Unit,
    onClearYoutubeLocalData: () -> Unit,
    onCheckUpdatesClick: () -> Unit,
    showLegacyYtmaMigrationAction: Boolean = false,
    onOpenYtmaMigration: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val metrics = rememberOsmaWindowMetrics()
    var selectedCategory by remember { mutableStateOf(SettingsCategory.HUB) }
    var searchQuery by remember { mutableStateOf("") }

    BackHandler(enabled = selectedCategory != SettingsCategory.HUB) {
        selectedCategory = SettingsCategory.HUB
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = metrics.horizontalPadding)
    ) {
        Spacer(modifier = Modifier.height(10.dp))
        OsmaCircleIconButton(
            icon = Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = "Volver",
            onClick = {
                if (selectedCategory == SettingsCategory.HUB) onBack()
                else selectedCategory = SettingsCategory.HUB
            }
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = selectedCategory.titleEs,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground
        )
        Spacer(modifier = Modifier.height(14.dp))

        Crossfade(targetState = selectedCategory, label = "settings_category") { category ->
            Column(modifier = Modifier.fillMaxWidth()) {
                when (category) {
                    SettingsCategory.HUB -> SettingsHubContent(
                        uiState = uiState,
                        appVersionName = appVersionName,
                        searchQuery = searchQuery,
                        accentColor = accentColor,
                        onSearchQueryChange = { searchQuery = it },
                        onSignInClick = onSignInClick,
                        onSignOutClick = onSignOutClick,
                        onNavigate = { selectedCategory = it },
                        onOpenEqualizerClick = onOpenEqualizerClick,
                        onOpenAudioTuningClick = onOpenAudioTuningClick,
                        onImportPlaylistClick = onImportPlaylistClick,
                        onOpenLocalFoldersClick = onOpenLocalFoldersClick,
                        onGoToOsmaVideo = onGoToOsmaVideo,
                        onExitOsmaVideo = onExitOsmaVideo,
                        showLegacyYtmaMigrationAction = showLegacyYtmaMigrationAction,
                        onOpenYtmaMigration = onOpenYtmaMigration
                    )
                    SettingsCategory.AUDIO_QUALITY -> SettingsAudioQualityPage(
                        uiState = uiState,
                        onSelectStreamingQuality = onSelectStreamingQuality,
                        onSelectDownloadQuality = onSelectDownloadQuality,
                        onSelectDownloadFormat = onSelectDownloadFormat,
                        onToggleAskFormat = onToggleAskFormat
                    )
                    SettingsCategory.PLAYBACK -> SettingsPlaybackPage(
                        uiState = uiState,
                        sponsorBlockEnabled = sponsorBlockEnabled,
                        volumeNormEnabled = volumeNormEnabled,
                        onToggleSponsorBlock = onToggleSponsorBlock,
                        onToggleVolumeNorm = onToggleVolumeNorm,
                        onToggleAutoplay = onToggleAutoplay,
                        onTogglePreferTopicAudio = onTogglePreferTopicAudio,
                        onToggleBluetoothAutoResume = onToggleBluetoothAutoResume
                    )
                    SettingsCategory.LYRICS -> SettingsLyricsPage(
                        appearance = lyricsAppearance,
                        onToggleRomanization = onToggleLyricsRomanization,
                        onToggleTranslation = onToggleLyricsTranslation,
                        onSelectTranslationLang = onSelectLyricsTranslationLang,
                        onSelectFontSize = onSelectLyricsFontSize,
                        onSelectFontWeight = onSelectLyricsFontWeight,
                        onSelectAlignment = onSelectLyricsAlignment
                    )
                    SettingsCategory.APPEARANCE -> SettingsAppearancePage(
                        uiState = uiState,
                        onSelectVisualStyle = onSelectVisualStyle,
                        onSelectSurfaceMode = onSelectSurfaceMode,
                        onSelectAccentPreset = onSelectAccentPreset,
                        onSelectPlayerColorSource = onSelectPlayerColorSource,
                        onSelectCornerStyle = onSelectCornerStyle,
                        onSelectTextScale = onSelectTextScale,
                        onSelectAmbientIntensity = onSelectAmbientIntensity
                    )
                    SettingsCategory.EFFECTS_DISPLAY -> SettingsEffectsDisplayPage(
                        uiState = uiState,
                        onSelectRefreshRate = onSelectRefreshRate,
                        onSelectBackdropStyle = onSelectBackdropStyle,
                        onToggleBeatPulse = onToggleBeatPulse,
                        onToggleVisualizer = onToggleVisualizer,
                        onToggleOledMode = onToggleOledMode,
                        onSelectOledTimeout = onSelectOledTimeout
                    )
                    SettingsCategory.DOWNLOADS -> SettingsDownloadsPage(
                        uiState = uiState,
                        onChooseDownloadFolder = onChooseDownloadFolder,
                        onResetDownloadFolder = onResetDownloadFolder,
                        onToggleAskFolder = onToggleAskFolder,
                        onToggleAskFormat = onToggleAskFormat,
                        onToggleWifiOnly = onToggleWifiOnly
                    )
                    SettingsCategory.BACKUP -> SettingsBackupPage(
                        uiState = uiState,
                        onExportBackupClick = onExportBackupClick,
                        onImportBackupClick = onImportBackupClick,
                        onToggleWeeklyBackup = onToggleWeeklyBackup,
                        onChooseWeeklyBackupFolder = onChooseWeeklyBackupFolder,
                        onRunWeeklyBackupNow = onRunWeeklyBackupNow
                    )
                    SettingsCategory.LISTENBRAINZ -> SettingsListenBrainzPage(
                        uiState = uiState,
                        accentColor = accentColor,
                        onToggleListenBrainz = onToggleListenBrainz,
                        onSaveListenBrainzToken = onSaveListenBrainzToken,
                        onClearListenBrainzToken = onClearListenBrainzToken
                    )
                    SettingsCategory.SECRET_YOUTUBE -> SettingsSecretYoutubePage(
                        uiState = uiState,
                        onToggleYoutubeMode = onToggleYoutubeMode,
                        onSelectVideoQuality = onSelectVideoQuality,
                        onGoToOsmaVideo = onGoToOsmaVideo,
                        onClearVideoData = onClearYoutubeLocalData,
                        onHideSecretYoutube = {
                            onHideSecretYoutube()
                            selectedCategory = SettingsCategory.HUB
                        }
                    )
                    SettingsCategory.ABOUT -> SettingsAboutPage(
                        appVersionName = appVersionName,
                        accentColor = accentColor,
                        secretYoutubeUnlocked = uiState.secretYoutubeUnlocked,
                        onUnlockSecretYoutube = onUnlockSecretYoutube,
                        onOpenSecretYoutube = { selectedCategory = SettingsCategory.SECRET_YOUTUBE },
                        onCheckUpdatesClick = onCheckUpdatesClick
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(156.dp))
    }
}

@Composable
private fun SettingsHubContent(
    uiState: LibraryUiState,
    appVersionName: String,
    searchQuery: String,
    accentColor: Color,
    onSearchQueryChange: (String) -> Unit,
    onSignInClick: () -> Unit,
    onSignOutClick: () -> Unit,
    onNavigate: (SettingsCategory) -> Unit,
    onOpenEqualizerClick: () -> Unit,
    onOpenAudioTuningClick: () -> Unit,
    onImportPlaylistClick: () -> Unit,
    onOpenLocalFoldersClick: () -> Unit,
    onGoToOsmaVideo: () -> Unit,
    onExitOsmaVideo: () -> Unit,
    showLegacyYtmaMigrationAction: Boolean,
    onOpenYtmaMigration: () -> Unit
) {
    val query = searchQuery.trim().lowercase()
    fun matches(spec: HubRowSpec): Boolean =
        query.isEmpty() ||
            spec.title.lowercase().contains(query) ||
            spec.subtitle.lowercase().contains(query) ||
            spec.keywords.any { it.contains(query) }

    OutlinedTextField(
        value = searchQuery,
        onValueChange = onSearchQueryChange,
        placeholder = { Text("Buscar en ajustes…") },
        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
        singleLine = true,
        shape = RoundedCornerShape(28.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = osmaGlassContainerColor(),
            unfocusedContainerColor = osmaGlassContainerColor(),
            focusedBorderColor = accentColor.copy(alpha = 0.65f),
            unfocusedBorderColor = osmaGlassBorderColor()
        ),
        modifier = Modifier.fillMaxWidth()
    )
    Spacer(modifier = Modifier.height(14.dp))

    if (query.isEmpty() || listOf("cuenta", "google", "sesion", "sesión", "login", "perfil").any { it.contains(query) }) {
        SettingsAccountCard(uiState = uiState, accentColor = accentColor, onSignInClick = onSignInClick, onSignOutClick = onSignOutClick)
        Spacer(modifier = Modifier.height(18.dp))
    }

    val sections = listOf(
        "Sonido" to listOf(
            HubRowSpec(
                Icons.Filled.GraphicEq,
                "Calidad de audio",
                "Stream: ${shortQualityLabel(uiState.preferredQuality)} · Descarga: ${uiState.preferredFormat.storageKey} ${shortQualityLabel(uiState.downloadQuality)}",
                listOf("calidad", "streaming", "reproduccion", "reproducción", "ahorro", "datos", "opus", "aac", "mp3", "m4a", "flac", "bitrate")
            ) { onNavigate(SettingsCategory.AUDIO_QUALITY) },
            HubRowSpec(Icons.Filled.Equalizer, "Ecualizador", "10 bandas DSP y perfiles Bluetooth", listOf("eq", "ecualizador", "bajos", "bass", "balance", "mono", "crossfeed"), onOpenEqualizerClick),
            HubRowSpec(Icons.Filled.Speed, "Velocidad y efectos", "Velocidad, tono, Crossfade y repetición A-B", listOf("velocidad", "tono", "pitch", "crossfade", "silencio", "loop"), onOpenAudioTuningClick),
            HubRowSpec(Icons.Filled.PlayCircle, "Reproducción", "Autoplay, SponsorBlock, volumen y Bluetooth", listOf("autoplay", "sponsorblock", "normalizar", "volumen", "bluetooth", "audifonos")) { onNavigate(SettingsCategory.PLAYBACK) },
            HubRowSpec(Icons.Filled.Lyrics, "Letras", "Traducción, romanización y estilo", listOf("letra", "lyrics", "traduccion", "traducción", "romanizacion", "offset")) { onNavigate(SettingsCategory.LYRICS) }
        ),
        "Apariencia" to listOf(
            HubRowSpec(Icons.Filled.Palette, "Estilo y tema", "${uiState.visualStyle.labelEs} · ${uiState.surfaceMode.labelEs} · ${uiState.playerColorSource.labelEs}", listOf("tema", "amoled", "oscuro", "claro", "material", "liquid", "glass", "acento", "color", "paleta", "esquinas", "texto")) { onNavigate(SettingsCategory.APPEARANCE) },
            HubRowSpec(Icons.Filled.Headphones, "Efectos y pantalla", "Refresco, Aurora, Beat Pulse y protector OLED", listOf("120", "hz", "refresco", "aurora", "beat", "visualizador", "oled", "quemado", "pantalla")) { onNavigate(SettingsCategory.EFFECTS_DISPLAY) }
        ),
        "Biblioteca" to buildList {
            if (showLegacyYtmaMigrationAction) {
                add(
                    HubRowSpec(
                        Icons.Filled.Sync,
                        "Migrar desde YTMA",
                        "Importa tu respaldo y desinstala YTMA conservando descargas",
                        listOf("ytma", "migrar", "migracion", "migración", "desinstalar", "descargas"),
                        onOpenYtmaMigration
                    )
                )
            }
            add(HubRowSpec(Icons.AutoMirrored.Filled.PlaylistAdd, "Importar playlists", "M3U, CSV y enlaces públicos de Spotify", listOf("importar", "m3u", "csv", "spotify", "playlist"), onImportPlaylistClick))
            add(HubRowSpec(Icons.Filled.Download, "Descargas y almacenamiento", uiState.downloadFolderLabel, listOf("descarga", "carpeta", "almacenamiento", "wifi", "wi-fi")) { onNavigate(SettingsCategory.DOWNLOADS) })
            add(HubRowSpec(Icons.Filled.Folder, "Carpetas locales", "Lista blanca y lista negra offline", listOf("local", "flac", "carpeta", "blanca", "negra", "offline"), onOpenLocalFoldersClick))
            add(HubRowSpec(Icons.Filled.Sync, "Respaldo y restauración", "JSON manual y respaldo automático semanal", listOf("respaldo", "backup", "json", "semanal")) { onNavigate(SettingsCategory.BACKUP) })
        },
        "Conexiones y sistema" to buildList {
            add(
                HubRowSpec(
                    Icons.Filled.TrackChanges,
                    "ListenBrainz",
                    uiState.listenBrainzUsername?.let { "Conectado como @$it" } ?: "Scrobbling opcional cifrado",
                    listOf("listenbrainz", "scrobble", "scrobbling", "token", "historial")
                ) { onNavigate(SettingsCategory.LISTENBRAINZ) }
            )
            // Solo visible tras desbloquear con 7 toques en Acerca de OSMA + código 2024.
            if (uiState.secretYoutubeUnlocked) {
                add(
                    HubRowSpec(
                        Icons.Filled.PlayCircle,
                        "OSMA Video",
                        if (uiState.youtubeModeEnabled) "Activo · ${uiState.videoQuality.labelEs}" else "Inactivo · solo música",
                        listOf("youtube", "video", "osma video", "mp4")
                    ) { onNavigate(SettingsCategory.SECRET_YOUTUBE) }
                )
            }
            add(
                HubRowSpec(
                    Icons.Filled.Info,
                    "Actualizaciones y acerca de",
                    "OSMA v$appVersionName",
                    listOf("actualizacion", "actualización", "update", "version", "versión", "acerca")
                ) { onNavigate(SettingsCategory.ABOUT) }
            )
        }
    )

    sections.forEach { (sectionTitle, rows) ->
        val filtered = rows.filter(::matches)
        if (sectionTitle == "Conexiones y sistema" && uiState.secretYoutubeUnlocked &&
            (query.isEmpty() || listOf("youtube", "video", "osma video", "mp4").any { it.contains(query) })
        ) {
            Button(
                onClick = if (uiState.youtubeModeEnabled) onExitOsmaVideo else onGoToOsmaVideo,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(if (uiState.youtubeModeEnabled) "Volver a OSMA Music" else "Ir a OSMA Video")
            }
        }
        if (filtered.isNotEmpty()) {
            OsmaGroupedSection(title = sectionTitle) {
                filtered.forEachIndexed { idx, spec ->
                    OsmaSettingsNavRow(
                        icon = spec.icon,
                        title = spec.title,
                        subtitle = spec.subtitle,
                        accentColor = accentColor,
                        onClick = spec.onClick
                    )
                    if (idx < filtered.lastIndex) {
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.22f),
                            modifier = Modifier.padding(start = 62.dp)
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun SettingsAccountCard(
    uiState: LibraryUiState,
    accentColor: Color,
    onSignInClick: () -> Unit,
    onSignOutClick: () -> Unit
) {
    val shape = RoundedCornerShape(22.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .osmaGlassSurface(shape = shape, accentTint = accentColor)
            .clickable(enabled = !uiState.isSignedIn, onClick = onSignInClick)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (uiState.isSignedIn && !uiState.profile?.avatarUrl.isNullOrBlank()) {
            ArtworkImage(
                candidates = ArtworkCandidates(uiState.profile?.avatarUrl, null),
                contentDescription = uiState.profile?.name,
                modifier = Modifier.size(46.dp).clip(CircleShape)
            )
        } else {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(accentColor.copy(alpha = 0.26f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (uiState.isSignedIn) Icons.Filled.CloudDone else Icons.Filled.Person,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = if (uiState.isSignedIn) (uiState.profile?.name ?: "YouTube Music") else "Sin iniciar sesión",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = if (uiState.isSignedIn) (uiState.profile?.handle ?: "Cuenta conectada") else "Conecta YouTube Music (opcional)",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (uiState.isSignedIn) {
            OutlinedButton(onClick = onSignOutClick) { Text("Salir") }
        } else {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
