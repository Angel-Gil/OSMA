package com.ytma.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Search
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.ytma.app.R
import com.ytma.app.domain.model.ActiveDownloadProgress
import com.ytma.app.domain.model.CollectionSummary
import com.ytma.app.domain.model.SearchFilter
import com.ytma.app.domain.model.Track
import com.ytma.app.ui.components.CollectionCard
import com.ytma.app.ui.components.EmptySection
import com.ytma.app.ui.components.ErrorSection
import com.ytma.app.ui.components.LoadingSection
import com.ytma.app.ui.components.TrackRow
import com.ytma.app.ui.state.SearchUiState
import com.ytma.app.ui.theme.rememberYtmaWindowMetrics

@Composable
fun SearchScreen(
    uiState: SearchUiState,
    activeTrackId: String?,
    accentColor: Color,
    downloadedTrackIds: Set<String>,
    preloadedTrackIds: Set<String>,
    activeDownloadProgress: ActiveDownloadProgress? = null,
    onQueryChange: (String) -> Unit,
    onSelectFilter: (SearchFilter) -> Unit = {},
    onApplySuggestion: (String) -> Unit = {},
    onRemoveRecent: (String) -> Unit = {},
    onClearRecents: () -> Unit = {},
    onSubmitSearch: () -> Unit,
    onClearQuery: () -> Unit,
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
        OutlinedTextField(
            value = uiState.query,
            onValueChange = onQueryChange,
            placeholder = { Text(stringResource(R.string.search_placeholder)) },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            trailingIcon = {
                if (uiState.query.isNotEmpty()) {
                    IconButton(onClick = onClearQuery) { Icon(Icons.Filled.Close, contentDescription = null) }
                }
            },
            shape = RoundedCornerShape(28.dp),
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = MaterialTheme.colorScheme.onBackground,
                unfocusedTextColor = MaterialTheme.colorScheme.onBackground,
                focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                focusedBorderColor = accentColor,
                unfocusedBorderColor = Color.Transparent,
                focusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant,
                unfocusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant,
                focusedLeadingIconColor = accentColor,
                unfocusedLeadingIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                focusedTrailingIconColor = MaterialTheme.colorScheme.onBackground,
                unfocusedTrailingIconColor = MaterialTheme.colorScheme.onBackground
            ),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onSubmitSearch() }),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = horizontalPad, vertical = 10.dp)
        )

        LazyRow(
            contentPadding = PaddingValues(horizontal = horizontalPad),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val filters = listOf(
                SearchFilter.ALL to "Todo",
                SearchFilter.SONGS to "Canciones",
                SearchFilter.ALBUMS to "Álbumes",
                SearchFilter.PLAYLISTS to "Playlists",
                SearchFilter.ARTISTS to "Artistas"
            )
            items(filters) { (filter, label) ->
                FilterChip(
                    selected = uiState.selectedFilter == filter,
                    onClick = { onSelectFilter(filter) },
                    label = { Text(label) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = accentColor.copy(alpha = 0.25f),
                        selectedLabelColor = MaterialTheme.colorScheme.onBackground
                    )
                )
            }
        }

        when {
            uiState.suggestions.isNotEmpty() && !uiState.isLoading -> LazyColumn(modifier = Modifier.weight(1f)) {
                items(uiState.suggestions) { suggestion ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onApplySuggestion(suggestion) }
                            .padding(horizontal = horizontalPad, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Filled.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(text = suggestion, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            uiState.isLoading -> LoadingSection(Modifier.weight(1f))
            uiState.errorMessage != null -> ErrorSection(uiState.errorMessage, onSubmitSearch, Modifier.weight(1f))
            !uiState.hasSearched -> if (uiState.recentSearches.isEmpty()) {
                EmptySection(stringResource(R.string.empty_search), Modifier.weight(1f))
            } else {
                LazyColumn(modifier = Modifier.weight(1f)) {
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = horizontalPad, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Búsquedas recientes", style = MaterialTheme.typography.titleMedium)
                            TextButton(onClick = onClearRecents) { Text("Limpiar") }
                        }
                    }
                    items(uiState.recentSearches) { recent ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onApplySuggestion(recent) }
                                .padding(start = horizontalPad, end = 6.dp, top = 6.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Filled.History,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(text = recent, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                            IconButton(onClick = { onRemoveRecent(recent) }) {
                                Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
            uiState.tracks.isEmpty() && uiState.collections.isEmpty() -> EmptySection(stringResource(R.string.no_results), Modifier.weight(1f))
            else -> LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
                if (uiState.tracks.isNotEmpty()) {
                    item {
                        Text(
                            text = stringResource(R.string.songs_section),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.padding(horizontal = horizontalPad, vertical = 8.dp)
                        )
                    }
                    items(items = uiState.tracks, key = { it.id }) { track ->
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
                            onOpenArtist = onOpenArtist
                        )
                    }
                }
                if (uiState.collections.isNotEmpty()) {
                    item {
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = stringResource(R.string.collections_section),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.padding(horizontal = horizontalPad, vertical = 8.dp)
                        )
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = horizontalPad),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(items = uiState.collections, key = { it.browseId }) { collection ->
                                CollectionCard(collection = collection, onClick = { onOpenCollection(collection) })
                            }
                        }
                    }
                }
            }
        }
    }
}
