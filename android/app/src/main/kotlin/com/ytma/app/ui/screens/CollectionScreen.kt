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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shuffle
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ytma.app.R
import com.ytma.app.domain.model.ActiveDownloadProgress
import com.ytma.app.domain.model.Track
import com.ytma.app.ui.components.ArtworkImage
import com.ytma.app.ui.components.EmptySection
import com.ytma.app.ui.components.ErrorSection
import com.ytma.app.ui.components.LoadingSection
import com.ytma.app.ui.components.TrackRow
import com.ytma.app.ui.state.CollectionUiState
import com.ytma.app.ui.theme.YtmaBackground
import com.ytma.app.ui.theme.rememberArtworkPalette

@Composable
fun CollectionScreen(
    uiState: CollectionUiState,
    activeTrackId: String?,
    downloadedTrackIds: Set<String>,
    preloadedTrackIds: Set<String>,
    activeDownloadProgress: ActiveDownloadProgress? = null,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onPlayCollection: (List<Track>, Int, Boolean) -> Unit,
    onDownloadCollection: (String, List<Track>) -> Unit,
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
        colors = listOf(palette.accent.copy(alpha = 0.28f), palette.deepAmbient, YtmaBackground)
    )

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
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
                                onClick = { onPlayCollection(detail.tracks, 0, false) },
                                enabled = detail.tracks.isNotEmpty(),
                                colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.onAccent)
                            ) {
                                Icon(Icons.Filled.PlayArrow, contentDescription = null)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(stringResource(R.string.play_all))
                            }
                            OutlinedButton(
                                onClick = { onPlayCollection(detail.tracks, 0, true) },
                                enabled = detail.tracks.isNotEmpty()
                            ) {
                                Icon(Icons.Filled.Shuffle, contentDescription = null)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(stringResource(R.string.shuffle))
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = { onDownloadCollection(detail.summary.title, detail.tracks) },
                            enabled = detail.tracks.isNotEmpty()
                        ) {
                            Icon(Icons.Filled.Download, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.download_playlist))
                        }
                    }
                }
                if (detail.tracks.isEmpty()) {
                    item { EmptySection(stringResource(R.string.empty_collection)) }
                } else {
                    itemsIndexed(detail.tracks, key = { index, track -> "${track.id}_$index" }) { index, track ->
                        TrackRow(
                            track = track,
                            isActive = track.id == activeTrackId,
                            accentColor = palette.accent,
                            isDownloaded = track.id in downloadedTrackIds,
                            isPreloaded = track.id in preloadedTrackIds,
                            isDownloading = activeDownloadProgress?.currentTrackId == track.id,
                            downloadingPercent = activeDownloadProgress?.takeIf { it.currentTrackId == track.id }?.percent,
                            onPlay = { onPlayCollection(detail.tracks, index, false) },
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
