package com.osma.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.osma.app.domain.model.AudioQualityFormatter
import com.osma.app.domain.model.DeepLinkParser
import com.osma.app.domain.model.DownloadedTrack
import com.osma.app.domain.model.LocalAudioItem
import com.osma.app.domain.model.LocalTrackTechnicalInfo
import com.osma.app.domain.model.StreamInfo
import com.osma.app.domain.model.StreamSourceType
import com.osma.app.domain.model.Track
import com.osma.app.media.DeviceAudioScanner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

/**
 * Muestra ubicación de archivo, parámetros técnicos de audio (FLAC/Opus/AAC/kbps)
 * y metadatos embebidos o de streaming de una pista.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrackMetadataSheet(
    track: Track,
    activeStream: StreamInfo?,
    localItem: LocalAudioItem?,
    downloadedTrack: DownloadedTrack?,
    accentColor: Color,
    onFilterByFolder: ((String) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val inspectUri = localItem?.contentUri ?: downloadedTrack?.localUri
    var isInspecting by remember(inspectUri) { mutableStateOf(inspectUri != null) }
    var technicalInfo by remember(inspectUri) { mutableStateOf<LocalTrackTechnicalInfo?>(null) }

    LaunchedEffect(inspectUri) {
        if (inspectUri == null) {
            isInspecting = false
            technicalInfo = null
            return@LaunchedEffect
        }
        isInspecting = true
        technicalInfo = withContext(Dispatchers.IO) {
            DeviceAudioScanner.inspectTechnicalDetails(context, inspectUri)
        }
        isInspecting = false
    }

    val qualityBadge = AudioQualityFormatter.formatCompactBadge(activeStream, localItem)

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 10.dp)
        ) {
            Text(
                text = "Detalles y metadatos",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = track.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = track.artistDisplay,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (!qualityBadge.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = qualityBadge,
                    style = MaterialTheme.typography.labelMedium,
                    color = accentColor,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(accentColor.copy(alpha = 0.16f))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }

            if (localItem != null || downloadedTrack != null) {
                HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))
                Text("Ubicación y archivo", style = MaterialTheme.typography.titleSmall, color = accentColor)
                Spacer(modifier = Modifier.height(6.dp))
                if (localItem != null) {
                    MetadataDetailRow("Carpeta", localItem.folderPath)
                    if (localItem.displayName.isNotBlank()) {
                        MetadataDetailRow("Archivo", localItem.displayName)
                    }
                    MetadataDetailRow("Tamaño", AudioQualityFormatter.formatFileSize(localItem.fileSizeBytes))
                    MetadataDetailRow("Tipo MIME", localItem.mimeType)
                    if (onFilterByFolder != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = { onFilterByFolder(localItem.folderPath); onDismiss() },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Administrar esta carpeta en filtros")
                        }
                    }
                } else if (downloadedTrack != null) {
                    MetadataDetailRow("Archivo", downloadedTrack.fileName)
                    MetadataDetailRow("Tamaño", AudioQualityFormatter.formatFileSize(downloadedTrack.sizeBytes))
                    MetadataDetailRow("Ubicación", downloadedTrack.localUri)
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Calidad de audio", style = MaterialTheme.typography.titleSmall, color = accentColor)
                if (isInspecting) {
                    CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 1.8.dp, color = accentColor)
                }
            }
            Spacer(modifier = Modifier.height(6.dp))

            if (localItem != null || downloadedTrack != null) {
                val tech = technicalInfo
                val formatLabel = localItem?.formatBadge ?: tech?.codecLabel ?: downloadedTrack?.fileName?.substringAfterLast('.', "")?.uppercase(Locale.US)
                if (!formatLabel.isNullOrBlank()) {
                    MetadataDetailRow("Formato", if (localItem?.isLossless == true) "$formatLabel (Sin pérdida)" else formatLabel)
                }
                tech?.sampleRateHz?.let { hz ->
                    val formatted = String.format(Locale.US, "%.1f kHz", hz / 1000.0)
                    MetadataDetailRow("Muestreo", formatted)
                }
                val bitrate = tech?.bitrateKbps ?: activeStream?.let(AudioQualityFormatter::resolveBitrateKbps)
                bitrate?.let { MetadataDetailRow("Bitrate", "$it kbps") }
                tech?.channelCount?.let { ch ->
                    val label = when (ch) {
                        1 -> "Mono (1 canal)"
                        2 -> "Estéreo (2 canales)"
                        else -> "$ch canales"
                    }
                    MetadataDetailRow("Canales", label)
                }
            } else if (activeStream != null) {
                val codec = AudioQualityFormatter.inferCodecLabel(activeStream)
                val kbps = AudioQualityFormatter.resolveBitrateKbps(activeStream)
                MetadataDetailRow("Códec", codec)
                MetadataDetailRow("Bitrate", kbps?.let { "$it kbps" } ?: "Adaptativo / Desconocido")
                if (activeStream.itag > 0) {
                    MetadataDetailRow("Itag YouTube", activeStream.itag.toString())
                }
                MetadataDetailRow("Origen", activeStream.detailedSourceLabel)
                val protocol = when {
                    activeStream.sourceType == StreamSourceType.TEMP_PRELOADED -> "Caché temporal"
                    activeStream.sourceType == StreamSourceType.OFFLINE_DOWNLOAD -> "Descarga local"
                    activeStream.isHls -> "HLS (segmentado)"
                    else -> "Progresivo"
                }
                MetadataDetailRow("Protocolo", protocol)
                activeStream.loudnessDb?.let { db ->
                    MetadataDetailRow("Volumen (Loudness)", String.format(Locale.US, "%.1f dB", db))
                }
                MetadataDetailRow("MIME", activeStream.mimeType)
            } else {
                Text(
                    text = "Reproduce esta canción para consultar códec, bitrate e itag exactos del stream.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))
            Text("Metadatos", style = MaterialTheme.typography.titleSmall, color = accentColor)
            Spacer(modifier = Modifier.height(6.dp))
            track.album?.name?.takeIf { it.isNotBlank() }?.let { MetadataDetailRow("Álbum", it) }
            track.formattedDuration?.let { MetadataDetailRow("Duración", it) }
            technicalInfo?.albumArtist?.let { MetadataDetailRow("Artista del álbum", it) }
            technicalInfo?.year?.let { MetadataDetailRow("Año", it) }
            technicalInfo?.genre?.let { MetadataDetailRow("Género", it) }
            technicalInfo?.trackNumber?.let { MetadataDetailRow("Nº de pista", it) }
            technicalInfo?.composer?.let { MetadataDetailRow("Compositor", it) }
            if (!DeviceAudioScanner.isDeviceTrack(track.id)) {
                MetadataDetailRow("Enlace", DeepLinkParser.buildYoutubeMusicUrl(track.id))
            }
            Spacer(modifier = Modifier.height(22.dp))
        }
    }
}

@Composable
private fun MetadataDetailRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.36f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.weight(0.64f)
        )
    }
}
