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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.osma.app.domain.model.ActiveDownloadProgress
import com.osma.app.domain.model.ArtworkCandidates
import com.osma.app.domain.model.CollectionSummary
import com.osma.app.domain.model.Track
import com.osma.app.ui.components.ArtworkImage
import com.osma.app.ui.components.CollectionCard
import com.osma.app.ui.components.ErrorSection
import com.osma.app.ui.components.LoadingSection
import com.osma.app.ui.components.TrackRow
import com.osma.app.ui.components.OsmaCircleIconButton
import com.osma.app.ui.components.osmaGlassSurface
import com.osma.app.ui.state.ArtistUiState
import com.osma.app.ui.theme.contrastOnColor
import com.osma.app.ui.theme.rememberOsmaWindowMetrics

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
    onStartArtistRadio: (String?, List<Track>) -> Unit = { _, tracks -> tracks.firstOrNull()?.let(onStartRadio) },
    onPlayNext: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    onDownloadTrack: (Track) -> Unit,
    onOpenCollection: (CollectionSummary) -> Unit,
    modifier: Modifier = Modifier
) {
    val metrics = rememberOsmaWindowMetrics()
    val bgColor = MaterialTheme.colorScheme.background
    val heroHeight = if (metrics.isLandscape) 240.dp else 360.dp
    var menuExpanded by remember { mutableStateOf(false) }

    Box(modifier = modifier.fillMaxSize()) {
        when {
            uiState.isLoading -> LoadingSection()
            uiState.errorMessage != null && uiState.detail == null ->
                ErrorSection(message = uiState.errorMessage, onRetry = onRetry)
            uiState.detail != null -> {
                val detail = uiState.detail
                val latestRelease = detail.singles.firstOrNull() ?: detail.albums.firstOrNull()

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 168.dp)
                ) {
                    item(key = "artist_hero") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(heroHeight)
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                        ) {
                            ArtworkImage(
                                candidates = ArtworkCandidates(detail.highResArtworkUrl, detail.thumbnails.lastOrNull()?.url),
                                contentDescription = detail.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.verticalGradient(
                                            0f to Color.Black.copy(alpha = 0.28f),
                                            0.42f to Color.Transparent,
                                            0.76f to bgColor.copy(alpha = 0.72f),
                                            1f to bgColor
                                        )
                                    )
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .align(Alignment.TopCenter)
                                    .padding(horizontal = metrics.horizontalPadding, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OsmaCircleIconButton(
                                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Regresar",
                                    onClick = onBack,
                                    size = 42.dp
                                )
                                Box {
                                    OsmaCircleIconButton(
                                        icon = Icons.Filled.MoreVert,
                                        contentDescription = "Más opciones",
                                        onClick = { menuExpanded = true },
                                        size = 42.dp
                                    )
                                    DropdownMenu(
                                        expanded = menuExpanded,
                                        onDismissRequest = { menuExpanded = false }
                                    ) {
                                        if (detail.topSongs.isNotEmpty() || !detail.radioPlaylistId.isNullOrBlank()) {
                                            if (detail.topSongs.isNotEmpty()) {
                                                DropdownMenuItem(
                                                    text = { Text("Reproducir todo") },
                                                    onClick = {
                                                        menuExpanded = false
                                                        onPlayTracks(detail.topSongs, 0)
                                                    }
                                                )
                                                DropdownMenuItem(
                                                    text = { Text("Reproducción aleatoria") },
                                                    onClick = {
                                                        menuExpanded = false
                                                        onPlayTracks(detail.topSongs.shuffled(), 0)
                                                    }
                                                )
                                            }
                                            DropdownMenuItem(
                                                text = { Text("Iniciar radio") },
                                                onClick = {
                                                    menuExpanded = false
                                                    onStartArtistRadio(detail.radioPlaylistId, detail.topSongs)
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                            Column(
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .fillMaxWidth()
                                    .padding(horizontal = metrics.horizontalPadding, vertical = 12.dp)
                            ) {
                                Text(
                                    text = detail.name,
                                    style = MaterialTheme.typography.headlineLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (detail.subtitle.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = detail.subtitle,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        if (detail.topSongs.isNotEmpty() || !detail.radioPlaylistId.isNullOrBlank()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = metrics.horizontalPadding, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                OutlinedButton(
                                    onClick = { onStartArtistRadio(detail.radioPlaylistId, detail.topSongs) },
                                    shape = RoundedCornerShape(24.dp)
                                ) {
                                    Icon(Icons.Filled.Radio, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Radio")
                                }
                                if (detail.topSongs.isNotEmpty()) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        OsmaCircleIconButton(
                                            icon = Icons.Filled.Shuffle,
                                            contentDescription = "Aleatorio",
                                            onClick = { onPlayTracks(detail.topSongs.shuffled(), 0) },
                                            size = 44.dp
                                        )
                                        FilledIconButton(
                                            onClick = { onPlayTracks(detail.topSongs, 0) },
                                            shape = CircleShape,
                                            colors = IconButtonDefaults.filledIconButtonColors(
                                                containerColor = accentColor,
                                                contentColor = contrastOnColor(accentColor)
                                            ),
                                            modifier = Modifier.size(54.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.PlayArrow,
                                                contentDescription = "Reproducir",
                                                modifier = Modifier.size(30.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (latestRelease != null) {
                            LatestReleaseCard(
                                release = latestRelease,
                                accentColor = accentColor,
                                onClick = { onOpenCollection(latestRelease) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = metrics.horizontalPadding, vertical = 8.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                    }

                    if (detail.topSongs.isNotEmpty()) {
                        item(key = "top_songs_header") {
                            Text(
                                text = "Canciones populares",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = metrics.horizontalPadding, vertical = 10.dp)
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
private fun LatestReleaseCard(
    release: CollectionSummary,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cardShape = RoundedCornerShape(22.dp)
    Row(
        modifier = modifier
            .osmaGlassSurface(shape = cardShape)
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ArtworkImage(
            candidates = release.artworkFor(360),
            contentDescription = release.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(68.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(
                text = "Último lanzamiento",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = release.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (release.subtitle.isNotBlank()) {
                Text(
                    text = release.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(CircleShape)
                .background(accentColor)
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.PlayArrow,
                contentDescription = "Abrir lanzamiento",
                tint = contrastOnColor(accentColor),
                modifier = Modifier.size(24.dp)
            )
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
            fontWeight = FontWeight.Bold,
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
