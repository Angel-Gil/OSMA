package com.ytma.app.ui.components

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ytma.app.domain.model.DeepLinkParser
import com.ytma.app.domain.model.Track
import com.ytma.app.media.DeviceAudioScanner

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NowPlayingOptionsSheet(
    track: Track,
    isLiked: Boolean,
    isDownloaded: Boolean,
    equalizerEnabled: Boolean,
    isPinnedToSpeedDial: Boolean,
    accentColor: Color,
    onDismiss: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onToggleLike: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenAudioTuning: () -> Unit,
    onOpenCastSheet: () -> Unit,
    onOpenAlbum: ((String) -> Unit)?,
    onOpenArtist: ((String) -> Unit)?,
    onStartRadio: () -> Unit,
    onDownloadTrack: () -> Unit,
    onTogglePinSpeedDial: () -> Unit,
    onOpenTrackDetails: () -> Unit
) {
    val context = LocalContext.current
    val isLocalTrack = DeviceAudioScanner.isDeviceTrack(track.id)
    var showShareChoices by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 6.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                ArtworkImage(
                    candidates = track.artworkFor(240),
                    contentDescription = track.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(48.dp).clip(RoundedCornerShape(12.dp))
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(track.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(track.artistDisplay, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Spacer(modifier = Modifier.height(16.dp))

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                QuickCircleAction("Siguiente", Icons.AutoMirrored.Filled.PlaylistPlay) { onDismiss(); onPlayNext() }
                QuickCircleAction("A la cola", Icons.AutoMirrored.Filled.QueueMusic) { onDismiss(); onAddToQueue() }
                QuickCircleAction("Playlist", Icons.AutoMirrored.Filled.PlaylistAdd) { onDismiss(); onAddToPlaylist() }
                if (!isLocalTrack) {
                    QuickCircleAction("Compartir", Icons.Filled.Share) { showShareChoices = !showShareChoices }
                }
            }
            if (showShareChoices && !isLocalTrack) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = {
                            val url = DeepLinkParser.buildYoutubeMusicUrl(track.id)
                            shareSheetText(context, "${track.title} — ${track.artistDisplay}\n$url")
                            onDismiss()
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text("YouTube") }
                    OutlinedButton(
                        onClick = {
                            val deepLink = DeepLinkParser.buildYtmaDeepLink(track)
                            shareSheetText(context, "${track.title} — ${track.artistDisplay}\n$deepLink")
                            onDismiss()
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text("Abrir en YTMA") }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                YtmaPillActionButton(
                    label = if (isLiked) "Te gusta" else "Me gusta",
                    icon = if (isLiked) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                    isHighlighted = isLiked,
                    accentColor = accentColor,
                    onClick = onToggleLike,
                    modifier = Modifier.weight(1f)
                )
                YtmaPillActionButton(
                    label = "Ecualizador",
                    icon = Icons.Filled.GraphicEq,
                    isHighlighted = equalizerEnabled,
                    accentColor = accentColor,
                    onClick = { onDismiss(); onOpenEqualizer() },
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(14.dp))
            YtmaGroupedSection(title = "") {
                SheetActionRow(Icons.Filled.Tune, "Velocidad, tono y Crossfade") { onDismiss(); onOpenAudioTuning() }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.22f))
                SheetActionRow(Icons.Filled.Repeat, "Repetir tramo (A-B)") { onDismiss(); onOpenAudioTuning() }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.22f))
                SheetActionRow(Icons.Filled.Cast, "Enviar a dispositivo (DLNA / Cast)") { onDismiss(); onOpenCastSheet() }
            }

            val albumId = track.album?.browseId
            val artistId = track.artists.firstOrNull()?.browseId
            if (!albumId.isNullOrBlank() || !artistId.isNullOrBlank() || !isLocalTrack) {
                Spacer(modifier = Modifier.height(12.dp))
                YtmaGroupedSection(title = "") {
                    var needsDivider = false
                    if (!albumId.isNullOrBlank() && onOpenAlbum != null) {
                        SheetActionRow(Icons.Filled.Album, "Ir al álbum") { onDismiss(); onOpenAlbum(albumId) }
                        needsDivider = true
                    }
                    if (!artistId.isNullOrBlank() && onOpenArtist != null) {
                        if (needsDivider) HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.22f))
                        SheetActionRow(Icons.Filled.Person, "Ir al artista") { onDismiss(); onOpenArtist(artistId) }
                        needsDivider = true
                    }
                    if (!isLocalTrack) {
                        if (needsDivider) HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.22f))
                        SheetActionRow(Icons.Filled.Radio, "Iniciar radio") { onDismiss(); onStartRadio() }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            YtmaGroupedSection(title = "") {
                if (!isLocalTrack) {
                    SheetActionRow(
                        if (isDownloaded) Icons.Filled.DownloadDone else Icons.Filled.Download,
                        if (isDownloaded) "Ya descargada" else "Descargar canción"
                    ) {
                        onDismiss()
                        if (!isDownloaded) onDownloadTrack()
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.22f))
                }
                SheetActionRow(
                    Icons.Filled.PushPin,
                    if (isPinnedToSpeedDial) "Quitar de Accesos rápidos" else "Fijar en Accesos rápidos"
                ) { onDismiss(); onTogglePinSpeedDial() }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.22f))
                SheetActionRow(Icons.Filled.Info, "Detalles y metadatos") { onDismiss(); onOpenTrackDetails() }
            }
            Spacer(modifier = Modifier.height(22.dp))
        }
    }
}

@Composable
private fun QuickCircleAction(label: String, icon: ImageVector, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(72.dp)) {
        YtmaCircleIconButton(icon = icon, contentDescription = label, onClick = onClick, size = 48.dp, iconSize = 22.dp)
        Spacer(modifier = Modifier.height(5.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    }
}

@Composable
private fun SheetActionRow(icon: ImageVector, label: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onBackground, modifier = Modifier.size(20.dp))
        Spacer(modifier = Modifier.width(14.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onBackground)
    }
}

private fun shareSheetText(context: android.content.Context, text: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(intent, "Compartir canción"))
}
