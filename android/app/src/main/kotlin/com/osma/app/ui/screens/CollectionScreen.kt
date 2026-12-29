package com.osma.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.osma.app.R
import com.osma.app.domain.model.ActiveDownloadProgress
import com.osma.app.domain.model.CollectionSummary
import com.osma.app.domain.model.HomeAndListHelper
import com.osma.app.domain.model.Track
import com.osma.app.domain.model.TrackSortOrder
import com.osma.app.ui.components.ArtworkImage
import com.osma.app.ui.components.EmptySection
import com.osma.app.ui.components.ErrorSection
import com.osma.app.ui.components.LoadingSection
import com.osma.app.ui.components.TrackRow
import com.osma.app.ui.state.CollectionUiState
import com.osma.app.ui.theme.OsmaBackground
import com.osma.app.ui.theme.rememberArtworkPalette

@Composable
fun CollectionScreen(
    uiState: CollectionUiState,
    activeTrackId: String?,
    downloadedTrackIds: Set<String>,
    preloadedTrackIds: Set<String>,
    activeDownloadProgress: ActiveDownloadProgress? = null,
    isPinnedToSpeedDial: Boolean = false,
    onTogglePinCollection: (CollectionSummary) -> Unit = {},
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onPlayCollection: (List<Track>, Int, Boolean) -> Unit,
    onDownloadCollection: (String, List<Track>) -> Unit,
    onAddTracksToQueue: (List<Track>) -> Unit = {},
    onAddTracksToPlaylist: (List<Track>) -> Unit = {},
    onExportM3u: (String, List<Track>) -> Unit = { _, _ -> },
    onExportCsv: (String, List<Track>) -> Unit = { _, _ -> },
    onDeleteLocalPlaylist: () -> Unit,
    onRemoveFromLocalPlaylist: (String) -> Unit,
    onPlayNext: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    onDownloadTrack: (Track) -> Unit,
    onRemoveDownload: (String) -> Unit,
    onStartRadio: (Track) -> Unit,
    modifier: Modifier = Modifier
) {
    val detail = uiState.detail
    val palette = rememberArtworkPalette(detail?.summary?.artworkFor(420)?.primaryUrl)
    val headerBrush = Brush.verticalGradient(
        colors = listOf(palette.accent.copy(alpha = 0.28f), palette.deepAmbient, OsmaBackground)
    )

    var searchVisible by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var sortOrder by remember { mutableStateOf(TrackSortOrder.ORIGINAL) }
    var sortMenuExpanded by remember { mutableStateOf(false) }
    var selectionMode by remember { mutableStateOf(false) }
    var selectedTrackIds by remember { mutableStateOf(emptySet<String>()) }

    val displayedTracks = remember(detail?.tracks, searchQuery, sortOrder) {
        HomeAndListHelper.filterAndSortTracks(detail?.tracks.orEmpty(), searchQuery, sortOrder)
    }
    val selectedTracks = remember(detail?.tracks, selectedTrackIds) {
        detail?.tracks.orEmpty().filter { it.id in selectedTrackIds }
    }

    Column(modifier = modifier.fillMaxSize()) {
        if (selectionMode) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { selectionMode = false; selectedTrackIds = emptySet() }) {
                    Icon(Icons.Filled.Close, contentDescription = "Salir de selección")
                }
                Text(
                    text = "${selectedTrackIds.size} selec.",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = { selectedTrackIds = displayedTracks.map { it.id }.toSet() }) {
                    Icon(Icons.Filled.SelectAll, contentDescription = "Seleccionar todas")
                }
                IconButton(
                    onClick = {
                        if (selectedTracks.isNotEmpty()) onPlayCollection(selectedTracks, 0, false)
                        selectionMode = false; selectedTrackIds = emptySet()
                    },
                    enabled = selectedTracks.isNotEmpty()
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = "Reproducir selección")
                }
                IconButton(
                    onClick = {
                        onAddTracksToQueue(selectedTracks)
                        selectionMode = false; selectedTrackIds = emptySet()
                    },
                    enabled = selectedTracks.isNotEmpty()
                ) {
                    Icon(Icons.AutoMirrored.Filled.QueueMusic, contentDescription = "Añadir a cola")
                }
                IconButton(
                    onClick = {
                        onAddTracksToPlaylist(selectedTracks)
                        selectionMode = false; selectedTrackIds = emptySet()
                    },
                    enabled = selectedTracks.isNotEmpty()
                ) {
                    Icon(Icons.AutoMirrored.Filled.PlaylistAdd, contentDescription = "Añadir a playlist")
                }
                IconButton(
                    onClick = {
                        onDownloadCollection(detail?.summary?.title.orEmpty(), selectedTracks)
                        selectionMode = false; selectedTrackIds = emptySet()
                    },
                    enabled = selectedTracks.isNotEmpty()
                ) {
                    Icon(Icons.Filled.Download, contentDescription = "Descargar selección")
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, tint = MaterialTheme.colorScheme.onBackground)
                }
                Text(
                    text = detail?.summary?.title.orEmpty(),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    modifier = Modifier.weight(1f)
                )
                if (detail != null) {
                    IconButton(onClick = { searchVisible = !searchVisible; if (!searchVisible) searchQuery = "" }) {
                        Icon(Icons.Filled.Search, contentDescription = "Buscar en lista", tint = MaterialTheme.colorScheme.onBackground)
                    }
                    Box {
                        IconButton(onClick = { sortMenuExpanded = true }) {
                            Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = "Ordenar", tint = MaterialTheme.colorScheme.onBackground)
                        }
                        DropdownMenu(expanded = sortMenuExpanded, onDismissRequest = { sortMenuExpanded = false }) {
                            TrackSortOrder.entries.forEach { order ->
                                DropdownMenuItem(
                                    text = { Text(if (order == sortOrder) "✓ ${order.labelEs}" else order.labelEs) },
                                    onClick = { sortOrder = order; sortMenuExpanded = false }
                                )
                            }
                            if (detail.tracks.isNotEmpty()) {
                                DropdownMenuItem(
                                    text = { Text("Exportar .m3u") },
                                    onClick = { sortMenuExpanded = false; onExportM3u(detail.summary.title, detail.tracks) }
                                )
                                DropdownMenuItem(
                                    text = { Text("Exportar .csv") },
                                    onClick = { sortMenuExpanded = false; onExportCsv(detail.summary.title, detail.tracks) }
                                )
                            }
                        }
                    }
                    IconButton(onClick = { selectionMode = true }) {
                        Icon(Icons.Filled.Checklist, contentDescription = "Selección múltiple", tint = MaterialTheme.colorScheme.onBackground)
                    }
                    IconButton(onClick = { onTogglePinCollection(detail.summary) }) {
                        Icon(
                            Icons.Filled.PushPin,
                            contentDescription = "Fijar en Inicio",
                            tint = if (isPinnedToSpeedDial) palette.accent else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (uiState.isLocalPlaylist && detail != null) {
                    IconButton(onClick = onDeleteLocalPlaylist) {
                        Icon(
                            Icons.Filled.Delete,
                            contentDescription = stringResource(R.string.delete_playlist),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        if (searchVisible && !selectionMode) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Filtrar canciones o artistas…") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Filled.Close, contentDescription = "Limpiar búsqueda", modifier = Modifier.size(18.dp))
                        }
                    }
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
            )
        }
        if (detail != null && !selectionMode && (sortOrder != TrackSortOrder.ORIGINAL || searchQuery.isNotBlank())) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Mostrando ${displayedTracks.size} de ${detail.tracks.size} · ${sortOrder.labelEs}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                TextButton(
                    onClick = {
                        searchQuery = ""
                        sortOrder = TrackSortOrder.ORIGINAL
                    }
                ) {
                    Text("Restablecer")
                }
            }
        }

        when {
            uiState.isLoading && detail == null -> LoadingSection(Modifier.weight(1f))
            uiState.errorMessage != null && detail == null -> ErrorSection(uiState.errorMessage, onRetry, Modifier.weight(1f))
            detail == null -> EmptySection(stringResource(R.string.empty_collection))
            else -> LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(headerBrush)
                            .padding(horizontal = 24.dp, vertical = 14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        ArtworkImage(
                            candidates = detail.summary.artworkFor(720),
                            contentDescription = detail.summary.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(196.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = detail.summary.title,
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onBackground,
                            textAlign = TextAlign.Center
                        )
                        if (detail.summary.subtitle.isNotBlank()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = detail.summary.subtitle,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Button(
                                onClick = { onPlayCollection(displayedTracks, 0, false) },
                                enabled = displayedTracks.isNotEmpty(),
                                colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.onAccent)
                            ) {
                                Icon(Icons.Filled.PlayArrow, contentDescription = null)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(stringResource(R.string.play_all))
                            }
                            OutlinedButton(
                                onClick = { onPlayCollection(displayedTracks, 0, true) },
                                enabled = displayedTracks.isNotEmpty()
                            ) {
                                Icon(Icons.Filled.Shuffle, contentDescription = null)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(stringResource(R.string.shuffle))
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = { onDownloadCollection(detail.summary.title, displayedTracks) },
                            enabled = displayedTracks.isNotEmpty()
                        ) {
                            Icon(Icons.Filled.Download, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.download_playlist))
                        }
                    }
                }
                if (displayedTracks.isEmpty()) {
                    item { EmptySection(stringResource(R.string.empty_collection)) }
                } else {
                    itemsIndexed(displayedTracks, key = { index, track -> "${track.id}_$index" }) { index, track ->
                        TrackRow(
                            track = track,
                            isActive = track.id == activeTrackId,
                            accentColor = palette.accent,
                            isDownloaded = track.id in downloadedTrackIds,
                            isPreloaded = track.id in preloadedTrackIds,
                            isDownloading = activeDownloadProgress?.currentTrackId == track.id,
                            downloadingPercent = activeDownloadProgress?.takeIf { it.currentTrackId == track.id }?.percent,
                            selectionMode = selectionMode,
                            isSelected = track.id in selectedTrackIds,
                            onToggleSelect = {
                                selectedTrackIds = if (track.id in selectedTrackIds) {
                                    selectedTrackIds - track.id
                                } else {
                                    selectedTrackIds + track.id
                                }
                            },
                            onLongClick = {
                                if (!selectionMode) {
                                    selectionMode = true
                                    selectedTrackIds = setOf(track.id)
                                }
                            },
                            onPlay = { onPlayCollection(displayedTracks, index, false) },
                            onPlayNext = { onPlayNext(track) },
                            onAddToQueue = { onAddToQueue(track) },
                            onAddToPlaylist = { onAddToPlaylist(track) },
                            onDownload = { onDownloadTrack(track) },
                            onRemoveDownload = { onRemoveDownload(track.id) },
                            onRemoveFromPlaylist = if (uiState.isLocalPlaylist) {
                                { onRemoveFromLocalPlaylist(track.id) }
                            } else null,
                            onStartRadio = { onStartRadio(track) }
                        )
                    }
                }
            }
        }
    }
}
