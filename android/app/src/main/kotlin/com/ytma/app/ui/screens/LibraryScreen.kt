package com.ytma.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.ytma.app.R
import com.ytma.app.domain.model.ActiveDownloadProgress
import com.ytma.app.domain.model.CollectionSummary
import com.ytma.app.domain.model.DownloadedTrack
import com.ytma.app.domain.model.LibraryTab
import com.ytma.app.domain.model.Track
import com.ytma.app.ui.components.CollectionCard
import com.ytma.app.ui.components.DownloadProgressBar
import com.ytma.app.ui.components.EmptySection
import com.ytma.app.ui.components.ErrorSection
import com.ytma.app.ui.components.LoadingSection
import com.ytma.app.ui.components.TrackRow
import com.ytma.app.ui.state.LibraryUiState

@Composable
fun LibraryScreen(
    uiState: LibraryUiState,
    downloadedTracks: List<DownloadedTrack>,
    activeDownloadProgress: ActiveDownloadProgress?,
    preloadedTrackIds: Set<String>,
    activeTrackId: String?,
    accentColor: Color,
    onOpenAccountSheet: () -> Unit,
    onOpenRecapClick: () -> Unit = {},
    onRequestDeviceAudioScan: () -> Unit = {},
    onCreatePlaylistClick: () -> Unit,
    onSelectTab: (LibraryTab) -> Unit,
    onClearHistory: () -> Unit,
    onRetry: () -> Unit,
    onPlayTrack: (Track) -> Unit,
    onPlayCollection: (List<Track>, Int) -> Unit,
    onPlayNext: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    onDownloadTrack: (Track) -> Unit,
    onRemoveDownload: (String) -> Unit,
    onOpenCollection: (CollectionSummary) -> Unit,
    onOpenArtist: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val downloadedIds = downloadedTracks.map { it.track.id }.toSet()
    val tabs = buildList {
        add(LibraryTab.LIKED)
        add(LibraryTab.PLAYLISTS)
        add(LibraryTab.DOWNLOADS)
        add(LibraryTab.DEVICE)
        add(LibraryTab.HISTORY)
        if (uiState.isSignedIn) add(LibraryTab.ALBUMS)
    }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = stringResource(R.string.nav_library),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onOpenRecapClick) {
                    Icon(
                        imageVector = Icons.Filled.BarChart,
                        contentDescription = "Tu Resumen",
                        tint = accentColor
                    )
                }
                IconButton(onClick = onOpenAccountSheet) {
                    Icon(
                        imageVector = Icons.Filled.AccountCircle,
                        contentDescription = stringResource(R.string.sign_in_title),
                        tint = if (uiState.isSignedIn) accentColor else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(tabs) { tab ->
                val label = when (tab) {
                    LibraryTab.LIKED -> stringResource(R.string.tab_liked)
                    LibraryTab.PLAYLISTS -> stringResource(R.string.tab_playlists)
                    LibraryTab.DOWNLOADS -> stringResource(R.string.tab_downloads)
                    LibraryTab.DEVICE -> "Dispositivo"
                    LibraryTab.HISTORY -> stringResource(R.string.tab_history)
                    LibraryTab.ALBUMS -> stringResource(R.string.tab_albums)
                }
                FilterChip(
                    selected = uiState.selectedTab == tab,
                    onClick = {
                        onSelectTab(tab)
                        if (tab == LibraryTab.DEVICE) onRequestDeviceAudioScan()
                    },
                    label = { Text(label) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = accentColor.copy(alpha = 0.25f),
                        selectedLabelColor = MaterialTheme.colorScheme.onBackground
                    )
                )
            }
        }

        when {
            uiState.isLoading && uiState.selectedTab != LibraryTab.DOWNLOADS -> LoadingSection(Modifier.weight(1f))
            uiState.errorMessage != null -> ErrorSection(uiState.errorMessage, onRetry, Modifier.weight(1f))
            uiState.selectedTab == LibraryTab.LIKED -> TrackListSection(
                tracks = uiState.likedTracks,
                emptyMessage = stringResource(R.string.empty_liked),
                activeTrackId = activeTrackId,
                accentColor = accentColor,
                downloadedIds = downloadedIds,
                preloadedIds = preloadedTrackIds,
                onPlay = { index -> onPlayCollection(uiState.likedTracks, index) },
                onPlayNext = onPlayNext,
                onAddToQueue = onAddToQueue,
                onAddToPlaylist = onAddToPlaylist,
                onDownload = onDownloadTrack,
                onRemoveDownload = onRemoveDownload,
                onStartRadio = onPlayTrack
            )
            uiState.selectedTab == LibraryTab.PLAYLISTS -> PlaylistsTabSection(
                uiState = uiState,
                onCreatePlaylistClick = onCreatePlaylistClick,
                onOpenCollection = onOpenCollection
            )
            uiState.selectedTab == LibraryTab.DOWNLOADS -> DownloadsTabSection(
                downloadFolderLabel = uiState.downloadFolderLabel,
                downloadedTracks = downloadedTracks,
                activeProgress = activeDownloadProgress,
                activeTrackId = activeTrackId,
                accentColor = accentColor,
                onChooseFolderClick = onOpenAccountSheet,
                onPlayCollection = onPlayCollection,
                onPlayNext = onPlayNext,
                onAddToQueue = onAddToQueue,
                onAddToPlaylist = onAddToPlaylist,
                onRemoveDownload = onRemoveDownload,
                onStartRadio = onPlayTrack
            )
            uiState.selectedTab == LibraryTab.DEVICE -> TrackListSection(
                tracks = uiState.deviceTracks,
                emptyMessage = "No se encontró música local en el teléfono o falta permiso de audio.",
                activeTrackId = activeTrackId,
                accentColor = accentColor,
                downloadedIds = uiState.deviceTracks.map { it.id }.toSet(),
                preloadedIds = emptySet(),
                onPlay = { index -> onPlayCollection(uiState.deviceTracks, index) },
                onPlayNext = onPlayNext,
                onAddToQueue = onAddToQueue,
                onAddToPlaylist = onAddToPlaylist,
                onDownload = {},
                onRemoveDownload = {},
                onStartRadio = onPlayTrack,
                onOpenArtist = onOpenArtist
            )
            uiState.selectedTab == LibraryTab.HISTORY -> TrackListSection(
                tracks = uiState.historyTracks,
                emptyMessage = stringResource(R.string.empty_history),
                activeTrackId = activeTrackId,
                accentColor = accentColor,
                downloadedIds = downloadedIds,
                preloadedIds = preloadedTrackIds,
                onClearHistory = onClearHistory,
                onPlay = { index -> onPlayCollection(uiState.historyTracks, index) },
                onPlayNext = onPlayNext,
                onAddToQueue = onAddToQueue,
                onAddToPlaylist = onAddToPlaylist,
                onDownload = onDownloadTrack,
                onRemoveDownload = onRemoveDownload,
                onStartRadio = onPlayTrack,
                onOpenArtist = onOpenArtist
            )
            LibraryTab.ALBUMS == uiState.selectedTab -> CollectionGridSection(uiState.savedAlbums, onOpenCollection)
        }
    }
}

@Composable
private fun TrackListSection(
    tracks: List<Track>,
    emptyMessage: String,
    activeTrackId: String?,
    accentColor: Color,
    downloadedIds: Set<String>,
    preloadedIds: Set<String>,
    onPlay: (Int) -> Unit,
    onPlayNext: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    onDownload: (Track) -> Unit,
    onRemoveDownload: (String) -> Unit,
    onStartRadio: (Track) -> Unit,
    onOpenArtist: ((String) -> Unit)? = null,
    onClearHistory: (() -> Unit)? = null
) {
    if (tracks.isEmpty()) {
        EmptySection(emptyMessage)
        return
    }
    LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
        if (onClearHistory != null) {
            item {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), Arrangement.End) {
                    TextButton(onClick = onClearHistory) { Text(stringResource(R.string.clear_history)) }
                }
            }
        }
        items(tracks.size, key = { idx -> "${tracks[idx].id}_$idx" }) { index ->
            val track = tracks[index]
            TrackRow(
                track = track,
                isActive = track.id == activeTrackId,
                accentColor = accentColor,
                isDownloaded = track.id in downloadedIds,
                isPreloaded = track.id in preloadedIds,
                onPlay = { onPlay(index) },
                onPlayNext = { onPlayNext(track) },
                onAddToQueue = { onAddToQueue(track) },
                onAddToPlaylist = { onAddToPlaylist(track) },
                onDownload = { onDownload(track) },
                onRemoveDownload = { onRemoveDownload(track.id) },
                onStartRadio = { onStartRadio(track) },
                onOpenArtist = onOpenArtist
            )
        }
    }
}

@Composable
private fun PlaylistsTabSection(
    uiState: LibraryUiState,
    onCreatePlaylistClick: () -> Unit,
    onOpenCollection: (CollectionSummary) -> Unit
) {
    val localSummaries = uiState.localPlaylists.map { it.toCollectionSummary() }
    LazyColumn(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Button(onClick = onCreatePlaylistClick, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Filled.Add, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.create_playlist))
            }
        }
        if (localSummaries.isEmpty() && uiState.savedPlaylists.isEmpty()) {
            item { EmptySection(stringResource(R.string.empty_playlists)) }
        }
        if (localSummaries.isNotEmpty()) {
            item { Text(stringResource(R.string.local_playlists_section), style = MaterialTheme.typography.titleMedium) }
            items(localSummaries.chunked(2)) { row -> CollectionPairRow(row, onOpenCollection) }
        }
        if (uiState.savedPlaylists.isNotEmpty()) {
            item { Text(stringResource(R.string.cloud_playlists_section), style = MaterialTheme.typography.titleMedium) }
            items(uiState.savedPlaylists.chunked(2)) { row -> CollectionPairRow(row, onOpenCollection) }
        }
        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@Composable
private fun DownloadsTabSection(
    downloadFolderLabel: String,
    downloadedTracks: List<DownloadedTrack>,
    activeProgress: ActiveDownloadProgress?,
    activeTrackId: String?,
    accentColor: Color,
    onChooseFolderClick: () -> Unit,
    onPlayCollection: (List<Track>, Int) -> Unit,
    onPlayNext: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    onRemoveDownload: (String) -> Unit,
    onStartRadio: (Track) -> Unit
) {
    val tracks = downloadedTracks.map { it.track }
    LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.downloads_folder_title), style = MaterialTheme.typography.labelLarge)
                    Text(
                        text = downloadFolderLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(onClick = onChooseFolderClick) { Text(stringResource(R.string.choose_folder)) }
            }
        }
        if (activeProgress != null) {
            item {
                DownloadProgressBar(progress = activeProgress, accentColor = accentColor)
            }
        }
        if (tracks.isEmpty() && activeProgress == null) {
            item { EmptySection(stringResource(R.string.empty_downloads)) }
        } else if (tracks.isNotEmpty()) {
            item {
                Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
                    Button(onClick = { onPlayCollection(tracks, 0) }) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.play_downloads))
                    }
                }
            }
            items(tracks.size, key = { idx -> tracks[idx].id }) { index ->
                val track = tracks[index]
                TrackRow(
                    track = track,
                    isActive = track.id == activeTrackId,
                    accentColor = accentColor,
                    isDownloaded = true,
                    onPlay = { onPlayCollection(tracks, index) },
                    onPlayNext = { onPlayNext(track) },
                    onAddToQueue = { onAddToQueue(track) },
                    onAddToPlaylist = { onAddToPlaylist(track) },
                    onRemoveDownload = { onRemoveDownload(track.id) },
                    onStartRadio = { onStartRadio(track) }
                )
            }
        }
    }
}

@Composable
private fun CollectionGridSection(items: List<CollectionSummary>, onOpenCollection: (CollectionSummary) -> Unit) {
    if (items.isEmpty()) {
        EmptySection(stringResource(R.string.empty_library_section))
        return
    }
    LazyColumn(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        items(items.chunked(2)) { row -> CollectionPairRow(row, onOpenCollection) }
        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@Composable
private fun CollectionPairRow(row: List<CollectionSummary>, onOpenCollection: (CollectionSummary) -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        row.forEach { summary ->
            CollectionCard(collection = summary, onClick = { onOpenCollection(summary) }, modifier = Modifier.weight(1f))
        }
        if (row.size == 1) Spacer(modifier = Modifier.weight(1f))
    }
}
