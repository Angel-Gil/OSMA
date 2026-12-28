package com.ytma.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Nightlight
import androidx.compose.material.icons.filled.Piano
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Spa
import androidx.compose.material.icons.filled.SportsEsports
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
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
import com.ytma.app.ui.components.ytmaGlassBorderColor
import com.ytma.app.ui.components.ytmaGlassContainerColor
import com.ytma.app.ui.state.SearchUiState
import com.ytma.app.ui.theme.rememberYtmaWindowMetrics

private data class BrowseCategoryCard(
    val label: String,
    val startColor: Color,
    val endColor: Color,
    val icon: ImageVector
)

private val MOOD_CARDS = listOf(
    BrowseCategoryCard("Calma", Color(0xFF455A74), Color(0xFF233041), Icons.Filled.Spa),
    BrowseCategoryCard("Concentración", Color(0xFF5D5D66), Color(0xFF2B2C32), Icons.Filled.Headphones),
    BrowseCategoryCard("Dormir", Color(0xFF4C2B7C), Color(0xFF22133A), Icons.Filled.Nightlight),
    BrowseCategoryCard("Ejercicio", Color(0xFF8C4C22), Color(0xFF44220D), Icons.Filled.FitnessCenter),
    BrowseCategoryCard("Energía", Color(0xFF7B6B2B), Color(0xFF3A3211), Icons.Filled.Bolt),
    BrowseCategoryCard("Fiesta", Color(0xFF6B3680), Color(0xFF31163E), Icons.Filled.GraphicEq),
    BrowseCategoryCard("Gaming", Color(0xFF8E5D36), Color(0xFF3C2412), Icons.Filled.SportsEsports),
    BrowseCategoryCard("Romántico", Color(0xFF8E2F4C), Color(0xFF3F1322), Icons.Filled.Favorite)
)

private val GENRE_CARDS = listOf(
    BrowseCategoryCard("Pop", Color(0xFF1F6E5C), Color(0xFF0E342C), Icons.Filled.MusicNote),
    BrowseCategoryCard("Rock", Color(0xFF7D2E2E), Color(0xFF381313), Icons.Filled.Album),
    BrowseCategoryCard("Reggaetón", Color(0xFF7D431E), Color(0xFF3B1E0B), Icons.Filled.Bolt),
    BrowseCategoryCard("Salsa", Color(0xFF8F3E31), Color(0xFF421A14), Icons.Filled.MusicNote),
    BrowseCategoryCard("Vallenato", Color(0xFF205288), Color(0xFF0E2640), Icons.Filled.Headphones),
    BrowseCategoryCard("Electrónica", Color(0xFF1B5A78), Color(0xFF0C2A39), Icons.Filled.GraphicEq),
    BrowseCategoryCard("Hip-Hop", Color(0xFF5A426E), Color(0xFF291D33), Icons.Filled.Album),
    BrowseCategoryCard("Clásica", Color(0xFF4D5846), Color(0xFF22271F), Icons.Filled.Piano)
)

@OptIn(ExperimentalLayoutApi::class)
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
        Text(
            text = stringResource(R.string.nav_search),
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(horizontal = horizontalPad, vertical = 10.dp)
        )
        OutlinedTextField(
            value = uiState.query,
            onValueChange = onQueryChange,
            placeholder = { Text(stringResource(R.string.search_placeholder)) },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            trailingIcon = {
                if (uiState.query.isNotEmpty()) {
                    IconButton(onClick = onClearQuery) { Icon(Icons.Filled.Close, contentDescription = "Limpiar") }
                }
            },
            shape = RoundedCornerShape(28.dp),
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = MaterialTheme.colorScheme.onBackground,
                unfocusedTextColor = MaterialTheme.colorScheme.onBackground,
                focusedContainerColor = ytmaGlassContainerColor(),
                unfocusedContainerColor = ytmaGlassContainerColor(),
                focusedBorderColor = accentColor.copy(alpha = 0.7f),
                unfocusedBorderColor = ytmaGlassBorderColor(),
                focusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant,
                unfocusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant,
                focusedLeadingIconColor = accentColor,
                unfocusedLeadingIconColor = MaterialTheme.colorScheme.onSurfaceVariant
            ),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onSubmitSearch() }),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = horizontalPad)
        )
        Spacer(modifier = Modifier.height(8.dp))

        if (uiState.query.isNotBlank() || uiState.hasSearched) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = horizontalPad, vertical = 4.dp),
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
                    val selected = uiState.selectedFilter == filter
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectFilter(filter) },
                        label = { Text(label) },
                        shape = RoundedCornerShape(20.dp),
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = ytmaGlassContainerColor(),
                            selectedContainerColor = accentColor.copy(alpha = 0.25f),
                            selectedLabelColor = MaterialTheme.colorScheme.onBackground
                        )
                    )
                }
            }
        }

        when {
            uiState.suggestions.isNotEmpty() && !uiState.isLoading -> LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(bottom = 168.dp)
            ) {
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
            !uiState.hasSearched && uiState.query.isBlank() -> LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = horizontalPad, vertical = 6.dp)
            ) {
                if (uiState.recentSearches.isNotEmpty()) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Búsquedas recientes", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            TextButton(onClick = onClearRecents) { Text("Limpiar", color = accentColor) }
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            uiState.recentSearches.take(8).forEach { recent ->
                                FilterChip(
                                    selected = false,
                                    onClick = { onApplySuggestion(recent) },
                                    label = { Text(recent, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    shape = RoundedCornerShape(20.dp),
                                    trailingIcon = {
                                        Icon(
                                            Icons.Filled.Close,
                                            contentDescription = "Quitar",
                                            modifier = Modifier.size(14.dp).clickable { onRemoveRecent(recent) }
                                        )
                                    }
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                    }
                }
                item {
                    Text(
                        text = "Estados de ánimo",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.padding(bottom = 10.dp)
                    )
                }
                items(MOOD_CARDS.chunked(2)) { pair ->
                    CategoryCardRow(pair = pair, onSelect = onApplySuggestion)
                    Spacer(modifier = Modifier.height(10.dp))
                }
                item {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "Géneros",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.padding(bottom = 10.dp)
                    )
                }
                items(GENRE_CARDS.chunked(2)) { pair ->
                    CategoryCardRow(pair = pair, onSelect = onApplySuggestion)
                    Spacer(modifier = Modifier.height(10.dp))
                }
                item { Spacer(modifier = Modifier.height(156.dp)) }
            }
            uiState.tracks.isEmpty() && uiState.collections.isEmpty() -> EmptySection(stringResource(R.string.no_results), Modifier.weight(1f))
            else -> LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 168.dp)) {
                if (uiState.tracks.isNotEmpty()) {
                    item {
                        Text(
                            text = stringResource(R.string.songs_section),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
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
                            fontWeight = FontWeight.Bold,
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

@Composable
private fun CategoryCardRow(pair: List<BrowseCategoryCard>, onSelect: (String) -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        pair.forEach { card ->
            val shape = RoundedCornerShape(16.dp)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(74.dp)
                    .clip(shape)
                    .background(Brush.horizontalGradient(listOf(card.startColor, card.endColor)))
                    .clickable { onSelect(card.label) }
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Text(
                    text = card.label,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.align(Alignment.TopStart)
                )
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .align(Alignment.BottomEnd)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = card.icon,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.90f),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
        if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
    }
}
