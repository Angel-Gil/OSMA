package com.osma.app.ui.components

import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.WbTwilight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.osma.app.domain.model.PlaybackState
import com.osma.app.domain.model.VideoCaptionTrack
import com.osma.app.domain.model.VideoCodecPreference
import com.osma.app.domain.model.VideoQuality
import com.osma.app.domain.model.VideoResizeMode

private enum class VideoSheetPage {
    ROOT,
    QUALITY,
    CODEC,
    SUBTITLES,
    AUDIO_TRACK,
    SPEED,
    RESIZE
}

private val FLOW_VIDEO_SPEEDS = listOf(0.25f, 0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f)

/**
 * Hoja de controles estilo Flow exclusiva para OSMA Video (calidad, códec, subtítulos,
 * pista de audio, velocidad, ajuste de pantalla, modo ambiente y repetición).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun YoutubeVideoControlsSheet(
    playbackState: PlaybackState,
    currentQuality: VideoQuality,
    resizeMode: VideoResizeMode,
    ambientModeEnabled: Boolean,
    accentColor: Color,
    onSelectQuality: (VideoQuality) -> Unit,
    onSelectCodec: (VideoCodecPreference) -> Unit,
    onSelectCaption: (VideoCaptionTrack?) -> Unit,
    onSelectAudioTrack: (String?) -> Unit,
    onSetPlaybackSpeed: (Float) -> Unit,
    onSelectResizeMode: (VideoResizeMode) -> Unit,
    onToggleAmbientMode: (Boolean) -> Unit,
    onToggleLoop: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var page by remember { mutableStateOf(VideoSheetPage.ROOT) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 24.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (page != VideoSheetPage.ROOT) {
                    IconButton(onClick = { page = VideoSheetPage.ROOT }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver")
                    }
                } else {
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text(
                    text = when (page) {
                        VideoSheetPage.ROOT -> "Ajustes de video"
                        VideoSheetPage.QUALITY -> "Calidad de video"
                        VideoSheetPage.CODEC -> "Códec de video"
                        VideoSheetPage.SUBTITLES -> "Subtítulos"
                        VideoSheetPage.AUDIO_TRACK -> "Pista de audio"
                        VideoSheetPage.SPEED -> "Velocidad de reproducción"
                        VideoSheetPage.RESIZE -> "Ajuste de pantalla"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))

            when (page) {
                VideoSheetPage.ROOT -> {
                    val qualityValue = if (playbackState.activeVideoHeight > 0) {
                        "${currentQuality.labelEs} (${playbackState.activeVideoHeight}p)"
                    } else {
                        currentQuality.labelEs
                    }
                    val codecValue = if (playbackState.activeVideoCodec.isNotBlank()) {
                        "${playbackState.videoCodecPreference.labelEs} (${playbackState.activeVideoCodec})"
                    } else {
                        playbackState.videoCodecPreference.labelEs
                    }
                    val activeCaptionLabel = playbackState.selectedCaptionLanguage?.let { code ->
                        playbackState.videoCaptionTracks.firstOrNull { it.languageCode == code }?.name ?: code
                    } ?: "Desactivados"
                    val activeAudioLabel = playbackState.selectedVideoAudioTrackId?.let { id ->
                        playbackState.videoAudioTracks.firstOrNull { it.id == id }?.displayName
                    } ?: playbackState.videoAudioTracks.firstOrNull { it.isOriginal }?.displayName ?: "Original"
                    val speedLabel = formatSpeed(playbackState.playbackSpeed)

                    VideoControlNavRow(Icons.Filled.HighQuality, "Calidad", qualityValue) { page = VideoSheetPage.QUALITY }
                    VideoControlNavRow(Icons.Filled.Memory, "Códec de video", codecValue) { page = VideoSheetPage.CODEC }
                    VideoControlNavRow(
                        Icons.Filled.ClosedCaption,
                        "Subtítulos",
                        if (playbackState.videoCaptionTracks.isEmpty()) "No disponibles" else activeCaptionLabel
                    ) { if (playbackState.videoCaptionTracks.isNotEmpty()) page = VideoSheetPage.SUBTITLES }
                    if (playbackState.videoAudioTracks.size > 1) {
                        VideoControlNavRow(Icons.Filled.Language, "Pista de audio", activeAudioLabel) {
                            page = VideoSheetPage.AUDIO_TRACK
                        }
                    }
                    VideoControlNavRow(Icons.Filled.Speed, "Velocidad", speedLabel) { page = VideoSheetPage.SPEED }
                    VideoControlNavRow(Icons.Filled.AspectRatio, "Ajuste de pantalla", resizeMode.labelEs) {
                        page = VideoSheetPage.RESIZE
                    }
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 4.dp),
                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)
                    )
                    VideoControlSwitchRow(
                        icon = Icons.Filled.WbTwilight,
                        title = "Modo ambiente",
                        subtitle = "Iluminación suave según los colores del video",
                        checked = ambientModeEnabled,
                        onCheckedChange = onToggleAmbientMode
                    )
                    VideoControlSwitchRow(
                        icon = Icons.Filled.RepeatOne,
                        title = "Repetir video",
                        subtitle = "Reproduce este video en bucle",
                        checked = playbackState.videoLoopEnabled,
                        onCheckedChange = onToggleLoop
                    )
                }

                VideoSheetPage.QUALITY -> {
                    VideoQuality.entries.forEach { q ->
                        VideoOptionRow(
                            label = q.labelEs,
                            selected = q == currentQuality,
                            accentColor = accentColor,
                            onClick = { onSelectQuality(q); onDismiss() }
                        )
                    }
                }

                VideoSheetPage.CODEC -> {
                    VideoCodecPreference.entries.forEach { codec ->
                        val availableHint = when (codec) {
                            VideoCodecPreference.AUTO -> "Elige automáticamente la mejor opción"
                            VideoCodecPreference.AV1 -> codecHint("AV1", playbackState.availableVideoCodecs, "Menor consumo de datos")
                            VideoCodecPreference.VP9 -> codecHint("VP9", playbackState.availableVideoCodecs, "Alta calidad y equilibrio")
                            VideoCodecPreference.AVC -> codecHint("H.264", playbackState.availableVideoCodecs, "Máxima compatibilidad")
                        }
                        VideoOptionRow(
                            label = codec.labelEs,
                            subtitle = availableHint,
                            selected = codec == playbackState.videoCodecPreference,
                            accentColor = accentColor,
                            onClick = { onSelectCodec(codec); onDismiss() }
                        )
                    }
                }

                VideoSheetPage.SUBTITLES -> {
                    VideoOptionRow(
                        label = "Desactivados",
                        selected = playbackState.selectedCaptionLanguage == null,
                        accentColor = accentColor,
                        onClick = { onSelectCaption(null); onDismiss() }
                    )
                    playbackState.videoCaptionTracks.forEach { track ->
                        val suffix = if (track.isAutoGenerated) " (Auto)" else ""
                        VideoOptionRow(
                            label = "${track.name}$suffix",
                            subtitle = track.languageCode.uppercase(),
                            selected = playbackState.selectedCaptionLanguage == track.languageCode,
                            accentColor = accentColor,
                            onClick = { onSelectCaption(track); onDismiss() }
                        )
                    }
                }

                VideoSheetPage.AUDIO_TRACK -> {
                    playbackState.videoAudioTracks.forEach { track ->
                        val tag = if (track.isOriginal) "Original" else track.languageCode.uppercase()
                        VideoOptionRow(
                            label = track.displayName,
                            subtitle = tag,
                            selected = playbackState.selectedVideoAudioTrackId == track.id,
                            accentColor = accentColor,
                            onClick = { onSelectAudioTrack(track.id); onDismiss() }
                        )
                    }
                }

                VideoSheetPage.SPEED -> {
                    FLOW_VIDEO_SPEEDS.forEach { speed ->
                        VideoOptionRow(
                            label = formatSpeed(speed),
                            selected = kotlin.math.abs(playbackState.playbackSpeed - speed) < 0.01f,
                            accentColor = accentColor,
                            onClick = { onSetPlaybackSpeed(speed); onDismiss() }
                        )
                    }
                }

                VideoSheetPage.RESIZE -> {
                    VideoResizeMode.entries.forEach { mode ->
                        val desc = if (mode == VideoResizeMode.FIT) {
                            "Muestra todo el cuadro sin recortar"
                        } else {
                            "Expande para llenar la pantalla sin franjas"
                        }
                        VideoOptionRow(
                            label = mode.labelEs,
                            subtitle = desc,
                            selected = mode == resizeMode,
                            accentColor = accentColor,
                            onClick = { onSelectResizeMode(mode); onDismiss() }
                        )
                    }
                }
            }
        }
    }
}

private fun codecHint(label: String, available: List<String>, defaultHint: String): String =
    when {
        available.isEmpty() -> defaultHint
        label in available -> "$defaultHint · Disponible"
        else -> "No listado; usará respaldo"
    }

private fun formatSpeed(speed: Float): String =
    if (speed % 1f == 0f) "${speed.toInt()}x" else "${speed}x"

@Composable
private fun VideoControlNavRow(
    icon: ImageVector,
    title: String,
    value: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(22.dp))
        Spacer(modifier = Modifier.width(16.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.width(4.dp))
        Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun VideoControlSwitchRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(22.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun VideoOptionRow(
    label: String,
    subtitle: String? = null,
    selected: Boolean,
    accentColor: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (selected) {
            Icon(Icons.Filled.Check, contentDescription = null, tint = accentColor, modifier = Modifier.size(20.dp))
        } else {
            Spacer(modifier = Modifier.size(20.dp))
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                color = if (selected) accentColor else MaterialTheme.colorScheme.onSurface
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
    Spacer(modifier = Modifier.height(1.dp))
}
