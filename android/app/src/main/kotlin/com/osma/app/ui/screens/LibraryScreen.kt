package com.osma.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.osma.app.R
import com.osma.app.domain.model.ActiveDownloadProgress
import com.osma.app.domain.model.CollectionSummary
import com.osma.app.domain.model.DownloadedTrack
import com.osma.app.domain.model.LibraryTab
import com.osma.app.domain.model.SmartPlaylistBuilder
import com.osma.app.domain.model.SmartPlaylistKind
import com.osma.app.domain.model.Track
import com.osma.app.ui.components.CollectionCard
import com.osma.app.ui.components.DownloadProgressBar
import com.osma.app.ui.components.EmptySection
import com.osma.app.ui.components.ErrorSection
import com.osma.app.ui.components.LoadingSection
import com.osma.app.ui.components.LocalLibraryTabSection
import com.osma.app.ui.components.TrackRow
import com.osma.app.ui.components.OsmaCircleIconButton
import com.osma.app.ui.components.OsmaPillActionButton
import com.osma.app.ui.components.osmaGlassBorderColor
import com.osma.app.ui.components.osmaGlassContainerColor
import com.osma.app.ui.state.LibraryUiState
import com.osma.app.ui.theme.rememberOsmaWindowMetrics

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
    onOpenLocalFoldersFilter: () -> Unit = {},
    onCreatePlaylistClick: () -> Unit,
    onImportPlaylistClick: () -> Unit = {},
    onSelectTab: (LibraryTab) -> Unit,
    onClearHistory: () -> Unit,
    onRetry: () -> Unit,
    onPlayTrack: (Track) -> Unit,
    onPlayCollection: (List<Track>, Int) -> Unit,
    onPlayCollectionWithShuffle: (List<Track>, Int, Boolean) -> Unit = { tracks, idx, _ -> onPlayCollection(tracks, idx) },
    onPlayNext: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    onDownloadTrack: (Track) -> Unit,
    onRemoveDownload: (String) -> Unit,
    onOpenCollection: (CollectionSummary) -> Unit,
    onOpenArtist: (String) -> Unit = {},
    onShowTrackDetails: (Track) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val metrics = rememberOsmaWindowMetrics()
    val horizontalPad = metrics.horizontalPadding
    val downloadedIds = downloadedTracks.map { it.track.id }.toSet()
    var libraryQuery by remember { mutableStateOf("") }
    val normalizedQuery = libraryQuery.trim().lowercase()

    val tabs = buildList {
        add(LibraryTab.PLAYLISTS)
        add(LibraryTab.LIKED)
        add(LibraryTab.DOWNLOADS)
        add(LibraryTab.DEVICE)
        add(LibraryTab.HISTORY)
        if (uiState.isSignedIn) add(LibraryTab.ALBUMS)
    }

    val filteredLiked = remember(uiState.likedTracks, normalizedQuery) {
        if (normalizedQuery.isEmpty()) uiState.likedTracks
        else uiState.likedTracks.filter {
            it.title.lowercase().contains(normalizedQuery) || it.artistDisplay.lowercase().contains(normalizedQuery)
        }
    }
    val filteredHistory = remember(uiState.historyTracks, normalizedQuery) {
        if (normalizedQuery.isEmpty()) uiState.historyTracks
        else uiState.historyTracks.filter {
            it.title.lowercase().contains(normalizedQuery) || it.artistDisplay.lowercase().contains(normalizedQuery)
        }
    }
    val filteredDownloads = remember(downloadedTracks, normalizedQuery) {
        if (normalizedQuery.isEmpty()) downloadedTracks
        else downloadedTracks.filter {
            it.track.title.lowercase().contains(normalizedQuery) || it.track.artistDisplay.lowercase().contains(normalizedQuery)
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = horizontalPad, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = stringResource(R.string.nav_library),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OsmaCircleIconButton(
                    icon = Icons.Filled.BarChart,
                    contentDescription = "Tu Resumen",
                    onClick = onOpenRecapClick,
                    size = 38.dp,
                    iconSize = 19.dp,
                    isHighlighted = true,
                    accentColor = accentColor
                )
                OsmaCircleIconButton(
                    icon = Icons.Filled.Settings,
                    contentDescription = "Ajustes",
                    onClick = onOpenAccountSheet,
                    size = 38.dp,
                    iconSize = 19.dp
                )
            }
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = horizontalPad, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(tabs) { tab ->
                val selected = uiState.selectedTab == tab
                val label = when (tab) {
                    LibraryTab.PLAYLISTS -> stringResource(R.string.tab_playlists)
                    LibraryTab.LIKED -> stringResource(R.string.tab_liked)
                    LibraryTab.DOWNLOADS -> stringResource(R.string.tab_downloads)
                    LibraryTab.DEVICE -> "Local"
                    LibraryTab.HISTORY -> stringResource(R.string.tab_history)
                    LibraryTab.ALBUMS -> stringResource(R.string.tab_albums)
                }
                FilterChip(
                    selected = selected,
                    onClick = {
                        onSelectTab(tab)
                        if (tab == LibraryTab.DEVICE) onRequestDeviceAudioScan()
                    },
                    label = { Text(label, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal) },
                    shape = RoundedCornerShape(20.dp),
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = osmaGlassContainerColor(),
                        selectedContainerColor = MaterialTheme.colorScheme.onBackground,
                        labelColor = MaterialTheme.colorScheme.onBackground,
                        selectedLabelColor = MaterialTheme.colorScheme.background
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = selected,
                        borderColor = osmaGlassBorderColor(),
                        selectedBorderColor = Color.Transparent
                    )
                )
            }
        }

        if (uiState.selectedTab != LibraryTab.DEVICE && uiState.selectedTab != LibraryTab.ALBUMS) {
            OutlinedTextField(
                value = libraryQuery,
                onValueChange = { libraryQuery = it },
                placeholder = { Text("Buscar en biblioteca…") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                trailingIcon = {
                    if (libraryQuery.isNotEmpty()) {
                        IconButton(onClick = { libraryQuery = "" }) {
                            Icon(Icons.Filled.Close, contentDescription = "Limpiar", modifier = Modifier.size(18.dp))
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(24.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = osmaGlassContainerColor(),
                    unfocusedContainerColor = osmaGlassContainerColor(),
                    focusedBorderColor = accentColor.copy(alpha = 0.6f),
                    unfocusedBorderColor = osmaGlassBorderColor()
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = horizontalPad, vertical = 6.dp)
            )
        }

        when {
            uiState.isLoading && uiState.selectedTab != LibraryTab.DOWNLOADS && uiState.selectedTab != LibraryTab.DEVICE -> LoadingSection(Modifier.weight(1f))
            uiState.errorMessage != null && uiState.selectedTab != LibraryTab.DOWNLOADS && uiState.selectedTab != LibraryTab.DEVICE -> ErrorSection(uiState.errorMessage, onRetry, Modifier.weight(1f))
            uiState.selectedTab == LibraryTab.LIKED -> TrackListSection(
                tracks = filteredLiked,
                emptyMessage = stringResource(R.string.empty_liked),
                activeTrackId = activeTrackId,
                accentColor = accentColor,
                downloadedIds = downloadedIds,
                preloadedIds = preloadedTrackIds,
                onPlay = { index -> onPlayCollection(filteredLiked, index) },
                onPlayNext = onPlayNext,
                onAddToQueue = onAddToQueue,
                onAddToPlaylist = onAddToPlaylist,
                onDownload = onDownloadTrack,
                onRemoveDownload = onRemoveDownload,
                onStartRadio = onPlayTrack,
                onShowTrackDetails = onShowTrackDetails
            )
            uiState.selectedTab == LibraryTab.PLAYLISTS -> PlaylistsTabSection(
                uiState = uiState,
                downloadsCount = downloadedTracks.size,
                query = normalizedQuery,
                accentColor = accentColor,
                horizontalPad = horizontalPad,
                onSelectTab = onSelectTab,
                onCreatePlaylistClick = onCreatePlaylistClick,
                onImportPlaylistClick = onImportPlaylistClick,
                onOpenCollection = onOpenCollection
            )
            uiState.selectedTab == LibraryTab.DOWNLOADS -> DownloadsTabSection(
                downloadFolderLabel = uiState.downloadFolderLabel,
                downloadedTracks = filteredDownloads,
                activeProgress = activeDownloadProgress,
                activeTrackId = activeTrackId,
                accentColor = accentColor,
                onChooseFolderClick = onOpenAccountSheet,
                onPlayCollection = onPlayCollection,
                onPlayNext = onPlayNext,
                onAddToQueue = onAddToQueue,
                onAddToPlaylist = onAddToPlaylist,
                onRemoveDownload = onRemoveDownload,
                onStartRadio = onPlayTrack,
                onShowTrackDetails = onShowTrackDetails
            )
            uiState.selectedTab == LibraryTab.DEVICE -> LocalLibraryTabSection(
                items = uiState.localAudioItems,
                filterConfig = uiState.localFolderFilter,
                hasScannedDevice = uiState.hasScannedDevice,
                activeTrackId = activeTrackId,
                accentColor = accentColor,
                onRescanClick = onRequestDeviceAudioScan,
                onOpenFoldersFilter = onOpenLocalFoldersFilter,
                onPlayCollection = onPlayCollectionWithShuffle,
                onPlayNext = onPlayNext,
                onAddToQueue = onAddToQueue,
                onAddToPlaylist = onAddToPlaylist,
                onStartRadio = onPlayTrack,
                onShowDetails = { item -> onShowTrackDetails(item.track) }
            )
            uiState.selectedTab == LibraryTab.HISTORY -> TrackListSection(
                tracks = filteredHistory,
                emptyMessage = stringResource(R.string.empty_history),
                activeTrackId = activeTrackId,
                accentColor = accentColor,
                downloadedIds = downloadedIds,
                preloadedIds = preloadedTrackIds,
                onClearHistory = onClearHistory,
                onPlay = { index -> onPlayCollection(filteredHistory, index) },
                onPlayNext = onPlayNext,
                onAddToQueue = onAddToQueue,
                onAddToPlaylist = onAddToPlaylist,
                onDownload = onDownloadTrack,
                onRemoveDownload = onRemoveDownload,
                onStartRadio = onPlayTrack,
                onOpenArtist = onOpenArtist,
                onShowTrackDetails = onShowTrackDetails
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
    onShowTrackDetails: ((Track) -> Unit)? = null,
    onClearHistory: (() -> Unit)? = null
) {
    if (tracks.isEmpty()) {
        EmptySection(emptyMessage)
        return
    }
    LazyColumn(contentPadding = PaddingValues(bottom = 168.dp)) {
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
                onOpenArtist = onOpenArtist,
                onShowDetails = onShowTrackDetails?.let { callback -> { callback(track) } }
            )
        }
    }
}

@Composable
private fun PlaylistsTabSection(
    uiState: LibraryUiState,
    downloadsCount: Int,
    query: String,
    accentColor: Color,
    horizontalPad: androidx.compose.ui.unit.Dp,
    onSelectTab: (LibraryTab) -> Unit,
    onCreatePlaylistClick: () -> Unit,
    onImportPlaylistClick: () -> Unit,
    onOpenCollection: (CollectionSummary) -> Unit
) {
    val localSummaries = uiState.localPlaylists.map { it.toCollectionSummary() }
        .filter { query.isEmpty() || it.title.lowercase().contains(query) }
    val cloudSummaries = uiState.savedPlaylists
        .filter { query.isEmpty() || it.title.lowercase().contains(query) }
    val smartTiles = listOf(
        Triple(
            SmartPlaylistKind.MOST_PLAYED,
            uiState.smartMostPlayedCount,
            Brush.linearGradient(listOf(Color(0xFFE85D3F), Color(0xFFF5A623)))
        ),
        Triple(
            SmartPlaylistKind.RECENT_DOWNLOADS,
            downloadsCount,
            Brush.linearGradient(listOf(Color(0xFF0E9F6E), Color(0xFF1E6F8C)))
        ),
        Triple(
            SmartPlaylistKind.NOT_PLAYED_30_DAYS,
            uiState.smartForgottenCount,
            Brush.linearGradient(listOf(Color(0xFF4F46E5), Color(0xFF06B6D4)))
        )
    ).filter { (kind, _, _) ->
        query.isEmpty() || kind.titleEs.lowercase().contains(query) || kind.subtitleEs.lowercase().contains(query)
    }

    LazyColumn(
        contentPadding = PaddingValues(start = horizontalPad, end = horizontalPad, top = 6.dp, bottom = 168.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OsmaPillActionButton(
                    label = "Importar",
                    icon = Icons.AutoMirrored.Filled.PlaylistAdd,
                    onClick = onImportPlaylistClick
                )
                OsmaPillActionButton(
                    label = "Nueva",
                    icon = Icons.Filled.Add,
                    onClick = onCreatePlaylistClick,
                    isHighlighted = true,
                    accentColor = accentColor
                )
            }
        }
        if (query.isEmpty()) {
            item {
                LibraryShortcutTile(
                    title = "Favoritos",
                    subtitle = "Lista automática · ${uiState.likedTracks.size} canciones",
                    icon = Icons.Filled.Favorite,
                    badgeBrush = Brush.linearGradient(listOf(Color(0xFF8E63F5), Color(0xFFF06CA8))),
                    onClick = { onSelectTab(LibraryTab.LIKED) }
                )
            }
            item {
                LibraryShortcutTile(
                    title = "Historial",
                    subtitle = "Lista automática · ${uiState.historyTracks.size} canciones",
                    icon = Icons.Filled.History,
                    badgeBrush = Brush.linearGradient(listOf(Color(0xFF6B3F3B), Color(0xFF3E2623))),
                    onClick = { onSelectTab(LibraryTab.HISTORY) }
                )
            }
            item {
                LibraryShortcutTile(
                    title = stringResource(R.string.create_playlist),
                    subtitle = "Crea una colección local sin cuenta",
                    icon = Icons.Filled.Add,
                    badgeBrush = Brush.linearGradient(listOf(accentColor.copy(alpha = 0.35f), accentColor.copy(alpha = 0.18f))),
                    onClick = onCreatePlaylistClick
                )
            }
        }
        if (smartTiles.isNotEmpty()) {
            item {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Listas inteligentes",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }
            items(smartTiles, key = { it.first.browseId }) { (kind, count, brush) ->
                val icon = when (kind) {
                    SmartPlaylistKind.MOST_PLAYED -> Icons.Filled.Whatshot
                    SmartPlaylistKind.RECENT_DOWNLOADS -> Icons.Filled.DownloadDone
                    SmartPlaylistKind.NOT_PLAYED_30_DAYS -> Icons.Filled.AutoAwesome
                }
                val subtitle = if (count > 0) "${kind.subtitleEs} · $count canciones" else kind.subtitleEs
                LibraryShortcutTile(
                    title = kind.titleEs,
                    subtitle = subtitle,
                    icon = icon,
                    badgeBrush = brush,
                    onClick = { onOpenCollection(SmartPlaylistBuilder.toCollectionSummary(kind, emptyList())) }
                )
            }
        }
        if (localSummaries.isNotEmpty()) {
            item {
                Spacer(modifier = Modifier.height(6.dp))
                Text(stringResource(R.string.local_playlists_section), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            }
            items(localSummaries.chunked(2)) { row -> CollectionPairRow(row, onOpenCollection) }
        }
        if (cloudSummaries.isNotEmpty()) {
            item {
                Spacer(modifier = Modifier.height(6.dp))
                Text(stringResource(R.string.cloud_playlists_section), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            }
            items(cloudSummaries.chunked(2)) { row -> CollectionPairRow(row, onOpenCollection) }
        }
    }
}

@Composable
private fun LibraryShortcutTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    badgeBrush: Brush,
    onClick: () -> Unit
) {
    val rowShape = RoundedCornerShape(16.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(rowShape)
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(54.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(badgeBrush),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(26.dp))
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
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
    onStartRadio: (Track) -> Unit,
    onShowTrackDetails: ((Track) -> Unit)? = null
) {
    val tracks = downloadedTracks.map { it.track }
    LazyColumn(contentPadding = PaddingValues(bottom = 168.dp)) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(osmaGlassContainerColor())
                    .border(1.dp, osmaGlassBorderColor(), RoundedCornerShape(16.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.downloads_folder_title), style = MaterialTheme.typography.labelLarge)
                    Text(downloadFolderLabel, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                TextButton(onClick = onChooseFolderClick) { Text(stringResource(R.string.choose_folder), color = accentColor) }
            }
        }
        if (activeProgress != null) {
            item { DownloadProgressBar(progress = activeProgress, accentColor = accentColor) }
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
                    onStartRadio = { onStartRadio(track) },
                    onShowDetails = onShowTrackDetails?.let { callback -> { callback(track) } }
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
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 168.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        items(items.chunked(2)) { row -> CollectionPairRow(row, onOpenCollection) }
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
