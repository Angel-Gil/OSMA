package com.ytma.app.ui.screens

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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ytma.app.domain.model.ActiveDownloadProgress
import com.ytma.app.domain.model.ArtworkCandidates
import com.ytma.app.domain.model.CollectionSummary
import com.ytma.app.domain.model.Track
import com.ytma.app.ui.components.ArtworkImage
import com.ytma.app.ui.components.CollectionCard
import com.ytma.app.ui.components.ErrorSection
import com.ytma.app.ui.components.LoadingSection
import com.ytma.app.ui.components.TrackRow
import com.ytma.app.ui.state.ArtistUiState
import com.ytma.app.ui.theme.rememberYtmaWindowMetrics

@Composable
fun ArtistScreen(
    uiState: ArtistUiState,
    activeTrackId: String?,
    downloadedIds: Set<String>,
    preloadedIds: Set<String>,
    activeDownloadProgress: ActiveDownloadProgress?,
    accentColor: Color,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onPlayTracks: (List<Track>, Int) -> Unit,
    onStartRadio: (Track) -> Unit,
    onPlayNext: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    onDownloadTrack: (Track) -> Unit,
    onOpenCollection: (CollectionSummary) -> Unit,
    modifier: Modifier = Modifier
) {
    val metrics = rememberYtmaWindowMetrics()
    Box(modifier = modifier.fillMaxSize()) {
        when {
            uiState.isLoading -> LoadingSection()
            uiState.errorMessage != null && uiState.detail == null ->
                ErrorSection(message = uiState.errorMessage, onRetry = onRetry)
            uiState.detail != null -> {
                val detail = uiState.detail
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 120.dp)
                ) {
                    item(key = "artist_header") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = metrics.horizontalPadding, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = onBack) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Regresar")
                            }
                            ArtworkImage(
                                candidates = ArtworkCandidates(detail.highResArtworkUrl, detail.thumbnails.lastOrNull()?.url),
                                contentDescription = detail.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(if (metrics.isLandscape) 80.dp else 96.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                            )
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = detail.name,
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (detail.subtitle.isNotBlank()) {
                                    Text(
                                        text = detail.subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                        if (detail.topSongs.isNotEmpty()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = metrics.horizontalPadding, vertical = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Button(
                                    onClick = { onPlayTracks(detail.topSongs, 0) },
                                    colors = ButtonDefaults.buttonColors(containerColor = accentColor)
                                ) {
                                    Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = Color.Black)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Reproducir", color = Color.Black)
                                }
                                OutlinedButton(onClick = { onStartRadio(detail.topSongs.first()) }) {
                                    Icon(Icons.Filled.Radio, contentDescription = null)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Radio")
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                    }

                    if (detail.topSongs.isNotEmpty()) {
                        item(key = "top_songs_header") {
                            Text(
                                text = "Canciones populares",
                                style = MaterialTheme.typography.titleLarge,
                                modifier = Modifier.padding(horizontal = metrics.horizontalPadding, vertical = 8.dp)
                            )
                        }
                        itemsIndexed(detail.topSongs, key = { idx, t -> "${t.id}_$idx" }) { idx, track ->
                            val isDownloading = activeDownloadProgress?.currentTrackId == track.id
                            TrackRow(
                                track = track,
                                isActive = track.id == activeTrackId,
                                accentColor = accentColor,
                                isDownloaded = track.id in downloadedIds,
                                isPreloaded = track.id in preloadedIds,
                                isDownloading = isDownloading,
                                downloadingPercent = if (isDownloading) activeDownloadProgress?.percent else null,
                                onPlay = { onPlayTracks(detail.topSongs, idx) },
                                onPlayNext = { onPlayNext(track) },
                                onAddToQueue = { onAddToQueue(track) },
                                onStartRadio = { onStartRadio(track) },
                                onAddToPlaylist = { onAddToPlaylist(track) },
                                onDownload = { onDownloadTrack(track) }
                            )
                        }
                    }

                    if (detail.albums.isNotEmpty()) {
                        item(key = "albums_section") {
                            CollectionStrip(
                                title = "Álbumes",
                                items = detail.albums,
                                horizontalPadding = metrics.horizontalPadding,
                                onOpenCollection = onOpenCollection
                            )
                        }
                    }

                    if (detail.singles.isNotEmpty()) {
                        item(key = "singles_section") {
                            CollectionStrip(
                                title = "Sencillos y EP",
                                items = detail.singles,
                                horizontalPadding = metrics.horizontalPadding,
                                onOpenCollection = onOpenCollection
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CollectionStrip(
    title: String,
    items: List<CollectionSummary>,
    horizontalPadding: androidx.compose.ui.unit.Dp,
    onOpenCollection: (CollectionSummary) -> Unit
) {
    Column(modifier = Modifier.padding(top = 16.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(horizontal = horizontalPadding, vertical = 8.dp)
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = horizontalPadding),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(items, key = { it.browseId }) { item ->
                CollectionCard(collection = item, onClick = { onOpenCollection(item) })
            }
        }
    }
}
