package com.ytma.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ytma.app.domain.model.FolderFilterMode
import com.ytma.app.domain.model.LocalAudioItem
import com.ytma.app.domain.model.LocalFolderFilterConfig
import com.ytma.app.domain.model.LocalGroupMode
import com.ytma.app.domain.model.LocalLibraryFilter
import com.ytma.app.domain.model.Track
import com.ytma.app.domain.model.TrackSortOrder

private data class LocalSubgroupRow(
    val key: String,
    val title: String,
    val subtitle: String,
    val count: Int,
    val losslessCount: Int
)

@Composable
fun LocalLibraryTabSection(
    items: List<LocalAudioItem>,
    filterConfig: LocalFolderFilterConfig,
    hasScannedDevice: Boolean,
    activeTrackId: String?,
    accentColor: Color,
    onRescanClick: () -> Unit,
    onOpenFoldersFilter: () -> Unit,
    onPlayCollection: (List<Track>, Int, Boolean) -> Unit,
    onPlayNext: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    onStartRadio: (Track) -> Unit,
    onShowDetails: (LocalAudioItem) -> Unit = {}
) {
    var searchQuery by remember { mutableStateOf("") }
    var groupMode by remember { mutableStateOf(LocalGroupMode.SONGS) }
    var selectedSubgroup by remember { mutableStateOf<String?>(null) }
    var sortOrder by remember { mutableStateOf(TrackSortOrder.TITLE_ASC) }
    var sortMenuExpanded by remember { mutableStateOf(false) }

    val totalLossless = remember(items) { items.count { it.isLossless } }
    val activeRulesCount = if (filterConfig.mode == FolderFilterMode.WHITELIST) {
        filterConfig.whitelistFolders.size
    } else {
        filterConfig.blacklistFolders.size
    }
    val modeLabel = if (filterConfig.mode == FolderFilterMode.WHITELIST) {
        "Lista blanca ($activeRulesCount)"
    } else {
        "Lista negra ($activeRulesCount)"
    }

    val showingSubgroupList = (groupMode == LocalGroupMode.FOLDERS ||
        groupMode == LocalGroupMode.ALBUMS ||
        groupMode == LocalGroupMode.ARTISTS) && selectedSubgroup == null

    val subgroups = remember(items, groupMode, searchQuery) {
        if (!showingSubgroupList) {
            emptyList()
        } else {
            val grouped = when (groupMode) {
                LocalGroupMode.FOLDERS -> items.groupBy { it.folderPath }
                LocalGroupMode.ALBUMS -> items.groupBy { it.track.album?.name ?: "Sin álbum" }
                LocalGroupMode.ARTISTS -> items.groupBy { it.track.artistDisplay }
                else -> emptyMap()
            }
            grouped.map { (key, list) ->
                val title = if (groupMode == LocalGroupMode.FOLDERS) LocalLibraryFilter.folderDisplayName(key) else key
                LocalSubgroupRow(
                    key = key,
                    title = title,
                    subtitle = if (groupMode == LocalGroupMode.FOLDERS) key else "${list.size} pistas",
                    count = list.size,
                    losslessCount = list.count { it.isLossless }
                )
            }.filter { row ->
                searchQuery.isBlank() ||
                    row.title.contains(searchQuery, ignoreCase = true) ||
                    row.subtitle.contains(searchQuery, ignoreCase = true)
            }.sortedBy { it.title.lowercase() }
        }
    }

    val displayedItems = remember(items, searchQuery, groupMode, selectedSubgroup, sortOrder) {
        LocalLibraryFilter.filterAndSort(items, searchQuery, groupMode, selectedSubgroup, sortOrder)
    }
    val displayedTracks = remember(displayedItems) { displayedItems.map { it.track } }

    LazyColumn(contentPadding = PaddingValues(bottom = 168.dp)) {
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f))
                    .padding(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${items.size} canciones · $totalLossless FLAC/Sin pérdida",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "Filtro activo: $modeLabel · 100% offline",
                            style = MaterialTheme.typography.labelSmall,
                            color = accentColor
                        )
                    }
                    IconButton(onClick = onRescanClick) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Re-escanear música local")
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onOpenFoldersFilter, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Filled.Folder, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Carpetas (Blanca/Negra)", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }

        item {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(LocalGroupMode.entries) { mode ->
                    FilterChip(
                        selected = groupMode == mode,
                        onClick = { groupMode = mode; selectedSubgroup = null },
                        label = { Text(mode.labelEs) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = accentColor.copy(alpha = 0.25f),
                            selectedLabelColor = MaterialTheme.colorScheme.onBackground
                        )
                    )
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Buscar canción, artista, FLAC o carpeta…") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Box {
                    IconButton(onClick = { sortMenuExpanded = true }) {
                        Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = "Ordenar")
                    }
                    DropdownMenu(expanded = sortMenuExpanded, onDismissRequest = { sortMenuExpanded = false }) {
                        TrackSortOrder.entries.forEach { order ->
                            DropdownMenuItem(
                                text = { Text(if (order == sortOrder) "✓ ${order.labelEs}" else order.labelEs) },
                                onClick = { sortOrder = order; sortMenuExpanded = false }
                            )
                        }
                    }
                }
            }
        }

        if (selectedSubgroup != null) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { selectedSubgroup = null }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver")
                    }
                    Text(
                        text = if (groupMode == LocalGroupMode.FOLDERS) {
                            LocalLibraryFilter.folderDisplayName(selectedSubgroup.orEmpty())
                        } else {
                            selectedSubgroup.orEmpty()
                        },
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        if (!showingSubgroupList && displayedTracks.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(onClick = { onPlayCollection(displayedTracks, 0, false) }) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Reproducir")
                    }
                    OutlinedButton(onClick = { onPlayCollection(displayedTracks, 0, true) }) {
                        Icon(Icons.Filled.Shuffle, contentDescription = null)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Aleatorio")
                    }
                }
            }
        }

        when {
            !hasScannedDevice -> item {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    EmptySection("Escanea tu teléfono para reproducir tu biblioteca local (FLAC, WAV, OPUS, M4A y MP3) sin internet.")
                    Button(onClick = onRescanClick) { Text("Escanear música del teléfono") }
                }
            }
            items.isEmpty() && filterConfig.mode == FolderFilterMode.WHITELIST && filterConfig.whitelistFolders.isEmpty() -> item {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    EmptySection("Tienes la lista blanca activa sin carpetas elegidas.")
                    TextButton(onClick = onOpenFoldersFilter) { Text("Elegir carpetas permitidas", color = accentColor) }
                }
            }
            showingSubgroupList && subgroups.isEmpty() -> item {
                EmptySection("No hay carpetas o grupos que coincidan con el filtro.")
            }
            showingSubgroupList -> items(subgroups, key = { it.key }) { row ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { selectedSubgroup = row.key }
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.Folder, contentDescription = null, tint = accentColor)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(row.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        val flacText = if (row.losslessCount > 0) " · ${row.losslessCount} FLAC" else ""
                        Text(
                            text = "${row.subtitle} · ${row.count} pistas$flacText",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            displayedItems.isEmpty() -> item {
                EmptySection("No se encontraron canciones locales con este filtro o búsqueda.")
            }
            else -> items(displayedItems.size, key = { idx -> "${displayedItems[idx].track.id}_$idx" }) { index ->
                val item = displayedItems[index]
                TrackRow(
                    track = item.track,
                    isActive = item.track.id == activeTrackId,
                    accentColor = accentColor,
                    isDownloaded = true,
                    formatBadge = item.formatBadge,
                    isLosslessBadge = item.isLossless,
                    onPlay = { onPlayCollection(displayedTracks, index, false) },
                    onPlayNext = { onPlayNext(item.track) },
                    onAddToQueue = { onAddToQueue(item.track) },
                    onAddToPlaylist = { onAddToPlaylist(item.track) },
                    onStartRadio = { onStartRadio(item.track) },
                    onShowDetails = { onShowDetails(item) }
                )
            }
        }
    }
}
