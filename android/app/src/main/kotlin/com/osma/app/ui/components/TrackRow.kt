package com.osma.app.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.OfflinePin
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.osma.app.R
import com.osma.app.domain.model.Track
import com.osma.app.ui.theme.OsmaCacheBadge
import com.osma.app.ui.theme.OsmaLocalBadge

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun TrackRow(
    track: Track,
    onPlay: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onStartRadio: () -> Unit,
    modifier: Modifier = Modifier,
    isActive: Boolean = false,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    isDownloaded: Boolean = false,
    isPreloaded: Boolean = false,
    isDownloading: Boolean = false,
    downloadingPercent: Int? = null,
    formatBadge: String? = null,
    isLosslessBadge: Boolean = false,
    enableSwipePlayNext: Boolean = true,
    selectionMode: Boolean = false,
    isSelected: Boolean = false,
    onToggleSelect: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    isPinnedToSpeedDial: Boolean = false,
    onTogglePinSpeedDial: (() -> Unit)? = null,
    onAddToPlaylist: (() -> Unit)? = null,
    onDownload: (() -> Unit)? = null,
    onRemoveFromPlaylist: (() -> Unit)? = null,
    onRemoveDownload: (() -> Unit)? = null,
    onOpenArtist: ((String) -> Unit)? = null,
    onShowDetails: (() -> Unit)? = null
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current
    val subtitle = listOfNotNull(track.artistDisplay, track.formattedDuration).joinToString(" · ")

    val rowContent: @Composable () -> Unit = {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 2.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(
                    when {
                        isSelected -> accentColor.copy(alpha = 0.22f)
                        isActive -> accentColor.copy(alpha = 0.14f)
                        else -> Color.Transparent
                    }
                )
                .combinedClickable(
                    onClick = { if (selectionMode && onToggleSelect != null) onToggleSelect() else onPlay() },
                    onLongClick = onLongClick
                )
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ArtworkImage(
                candidates = track.artworkFor(240),
                contentDescription = track.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isActive) {
                        PlayingEqualizerBars(
                            accentColor = accentColor,
                            isPlaying = true,
                            modifier = Modifier.padding(end = 6.dp)
                        )
                    }
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = if (isActive) accentColor else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isDownloading) {
                        CircularProgressIndicator(
                            modifier = Modifier.padding(end = 6.dp).size(12.dp),
                            strokeWidth = 1.8.dp,
                            color = accentColor
                        )
                        if (downloadingPercent != null) {
                            Text(
                                text = "$downloadingPercent% · ",
                                style = MaterialTheme.typography.labelSmall,
                                color = accentColor
                            )
                        }
                    } else if (isDownloaded) {
                        Icon(
                            imageVector = Icons.Filled.DownloadDone,
                            contentDescription = null,
                            tint = OsmaLocalBadge,
                            modifier = Modifier.size(14.dp).padding(end = 4.dp)
                        )
                    } else if (isPreloaded) {
                        Icon(
                            imageVector = Icons.Filled.OfflinePin,
                            contentDescription = null,
                            tint = OsmaCacheBadge,
                            modifier = Modifier.size(14.dp).padding(end = 4.dp)
                        )
                    }
                    if (track.isExplicit) {
                        Box(
                            modifier = Modifier
                                .padding(end = 6.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .padding(horizontal = 4.dp, vertical = 1.dp)
                        ) {
                            Text(
                                text = "E",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    if (!formatBadge.isNullOrBlank()) {
                        val isLight = isOsmaLightSurface()
                        Box(
                            modifier = Modifier
                                .padding(end = 6.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(
                                    if (isLosslessBadge) {
                                        if (isLight) Color(0x289A6B00) else Color(0x33E8B85A)
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant
                                    }
                                )
                                .padding(horizontal = 5.dp, vertical = 1.dp)
                        ) {
                            Text(
                                text = formatBadge,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isLosslessBadge) {
                                    if (isLight) Color(0xFF9A6B00) else Color(0xFFE8B85A)
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (selectionMode && onToggleSelect != null) {
                Checkbox(checked = isSelected, onCheckedChange = { onToggleSelect() })
            } else {
                Box {
                    IconButton(onClick = { menuExpanded = true }) {
                        Icon(
                            imageVector = Icons.Filled.MoreVert,
                            contentDescription = track.title,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.play_next)) },
                            onClick = { menuExpanded = false; onPlayNext() }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.add_to_queue)) },
                            onClick = { menuExpanded = false; onAddToQueue() }
                        )
                        if (onAddToPlaylist != null) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.add_to_playlist)) },
                                onClick = { menuExpanded = false; onAddToPlaylist() }
                            )
                        }
                        if (onTogglePinSpeedDial != null) {
                            DropdownMenuItem(
                                text = { Text(if (isPinnedToSpeedDial) "Quitar de Inicio" else "Fijar en Inicio") },
                                onClick = { menuExpanded = false; onTogglePinSpeedDial() }
                            )
                        }
                        if (onDownload != null && !isDownloaded) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.download_track)) },
                                onClick = { menuExpanded = false; onDownload() }
                            )
                        }
                        if (onRemoveDownload != null && isDownloaded) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.remove_download)) },
                                onClick = { menuExpanded = false; onRemoveDownload() }
                            )
                        }
                        if (onRemoveFromPlaylist != null) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.remove_from_playlist)) },
                                onClick = { menuExpanded = false; onRemoveFromPlaylist() }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.start_radio)) },
                            onClick = { menuExpanded = false; onStartRadio() }
                        )
                        val artistBrowseId = track.artists.firstOrNull()?.browseId
                        if (onOpenArtist != null && !artistBrowseId.isNullOrBlank()) {
                            DropdownMenuItem(
                                text = { Text("Ir al artista") },
                                onClick = { menuExpanded = false; onOpenArtist(artistBrowseId) }
                            )
                        }
                        if (onShowDetails != null) {
                            DropdownMenuItem(
                                text = { Text("Detalles y metadatos") },
                                onClick = { menuExpanded = false; onShowDetails() }
                            )
                        }
                    }
                }
            }
        }
    }

    if (!enableSwipePlayNext || selectionMode) {
        Box(modifier = modifier) { rowContent() }
    } else {
        val swipeState = rememberSwipeToDismissBoxState(
            confirmValueChange = { value ->
                if (value == SwipeToDismissBoxValue.StartToEnd) {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onPlayNext()
                }
                false
            }
        )
        SwipeToDismissBox(
            state = swipeState,
            modifier = modifier,
            enableDismissFromStartToEnd = true,
            enableDismissFromEndToStart = false,
            backgroundContent = {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(accentColor.copy(alpha = 0.25f))
                        .padding(start = 18.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.PlaylistPlay,
                        contentDescription = stringResource(R.string.play_next),
                        tint = accentColor
                    )
                }
            }
        ) {
            rowContent()
        }
    }
}
