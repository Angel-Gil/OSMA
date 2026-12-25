package com.ytma.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ytma.app.R
import com.ytma.app.domain.model.ActiveDownloadProgress
import com.ytma.app.domain.model.CollectionSummary
import com.ytma.app.domain.model.Track
import com.ytma.app.ui.components.CollectionCard
import com.ytma.app.ui.components.EmptySection
import com.ytma.app.ui.components.ErrorSection
import com.ytma.app.ui.components.LoadingSection
import com.ytma.app.ui.components.TrackRow
import com.ytma.app.ui.state.HomeUiState
import com.ytma.app.ui.theme.rememberYtmaWindowMetrics

@Composable
fun HomeScreen(
    uiState: HomeUiState,
    activeTrackId: String?,
    accentColor: Color,
    downloadedTrackIds: Set<String>,
    preloadedTrackIds: Set<String>,
    activeDownloadProgress: ActiveDownloadProgress? = null,
    onSelectChip: (String?) -> Unit,
    onRefresh: () -> Unit,
    onPlayTrack: (Track) -> Unit,
    onPlayNext: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    onDownloadTrack: (Track) -> Unit,
    onRemoveDownload: (String) -> Unit,
    onOpenCollection: (CollectionSummary) -> Unit,
    onOpenArtist: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val metrics = rememberYtmaWindowMetrics()
    val horizontalPad = metrics.horizontalPadding
    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = horizontalPad, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
            IconButton(onClick = onRefresh) {
                Icon(
                    imageVector = Icons.Filled.Refresh,
                    contentDescription = stringResource(R.string.retry),
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }
        }

        if (uiState.chips.isNotEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = horizontalPad),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(items = uiState.chips, key = { it.params }) { chip ->
                    FilterChip(
                        selected = uiState.selectedChipParams == chip.params,
                        onClick = { onSelectChip(chip.params) },
                        label = { Text(text = chip.title) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = accentColor.copy(alpha = 0.28f),
                            selectedLabelColor = MaterialTheme.colorScheme.onBackground
                        )
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
        }

        when {
            uiState.isLoading && uiState.shelves.isEmpty() -> LoadingSection(Modifier.weight(1f))
            uiState.errorMessage != null && uiState.shelves.isEmpty() -> ErrorSection(uiState.errorMessage, onRefresh, Modifier.weight(1f))
            uiState.shelves.isEmpty() -> EmptySection(stringResource(R.string.empty_home), Modifier.weight(1f))
            else -> LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
                items(items = uiState.shelves) { shelf ->
                    if (shelf.title.isNotBlank()) {
                        Text(
                            text = shelf.title,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.padding(horizontal = horizontalPad, vertical = 12.dp)
                        )
                    }
                    if (shelf.collections.isNotEmpty()) {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = horizontalPad),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(items = shelf.collections, key = { it.browseId }) { collection ->
                                CollectionCard(collection = collection, onClick = { onOpenCollection(collection) })
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                    val columns = if (metrics.gridColumns >= 2) 2 else 1
                    shelf.tracks.chunked(columns).forEach { rowTracks ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = (horizontalPad - 8.dp).coerceAtLeast(0.dp)),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            rowTracks.forEach { track ->
                                TrackRow(
                                    track = track,
                                    isActive = track.id == activeTrackId,
                                    accentColor = accentColor,
                                    isDownloaded = track.id in downloadedTrackIds,
                                    isPreloaded = track.id in preloadedTrackIds,
                                    isDownloading = activeDownloadProgress?.currentTrackId == track.id,
                                    downloadingPercent = activeDownloadProgress?.takeIf { it.currentTrackId == track.id }?.percent,
                                    onPlay = { onPlayTrack(track) },
                                    onPlayNext = { onPlayNext(track) },
                                    onAddToQueue = { onAddToQueue(track) },
                                    onAddToPlaylist = { onAddToPlaylist(track) },
                                    onDownload = { onDownloadTrack(track) },
                                    onRemoveDownload = { onRemoveDownload(track.id) },
                                    onStartRadio = { onPlayTrack(track) },
                                    onOpenArtist = onOpenArtist,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (rowTracks.size < columns) {
                                Spacer(modifier = Modifier.weight((columns - rowTracks.size).toFloat()))
                            }
                        }
                    }
                }
            }
        }
    }
}
