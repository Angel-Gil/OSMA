package com.osma.app.ui.components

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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.osma.app.R
import com.osma.app.domain.model.PlaybackState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QueueBottomSheet(
    playbackState: PlaybackState,
    onDismiss: () -> Unit,
    onSelectIndex: (Int) -> Unit,
    onRemoveIndex: (Int) -> Unit,
    onMoveIndex: (Int, Int) -> Unit = { _, _ -> },
    onClearUpcoming: () -> Unit = {},
    onSaveQueueAsPlaylist: () -> Unit = {},
    onToggleAutoplay: (Boolean) -> Unit = {},
    onToggleSmartShuffle: (Boolean) -> Unit = {},
    onToggleShuffle: () -> Unit = {}
) {
    val accent = MaterialTheme.colorScheme.primary
    val remainingSecs = playbackState.queue
        .drop((playbackState.currentIndex + 1).coerceAtLeast(0))
        .sumOf { it.durationSeconds ?: 0 }
    val remainingLabel = formatQueueDuration(remainingSecs)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.queue_title),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "${playbackState.queue.size} canciones · $remainingLabel",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                OsmaCircleIconButton(Icons.Filled.Close, "Cerrar", onDismiss, size = 38.dp, iconSize = 18.dp)
            }
            Spacer(modifier = Modifier.height(10.dp))

            if (playbackState.queue.isNotEmpty()) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item {
                        OsmaPillActionButton(
                            label = "Aleatorio",
                            icon = Icons.Filled.Shuffle,
                            isHighlighted = playbackState.shuffleEnabled,
                            accentColor = accent,
                            onClick = onToggleShuffle
                        )
                    }
                    item {
                        OsmaPillActionButton(
                            label = "Guardar playlist",
                            icon = Icons.AutoMirrored.Filled.PlaylistAdd,
                            onClick = onSaveQueueAsPlaylist
                        )
                    }
                    item {
                        OsmaPillActionButton(
                            label = "Smart Shuffle",
                            icon = Icons.Filled.AutoAwesome,
                            isHighlighted = playbackState.smartShuffleEnabled,
                            accentColor = accent,
                            onClick = { onToggleSmartShuffle(!playbackState.smartShuffleEnabled) }
                        )
                    }
                    item {
                        OsmaPillActionButton(
                            label = "Limpiar",
                            icon = Icons.Filled.DeleteSweep,
                            onClick = onClearUpcoming
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Autoplay", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text("Seguir reproduciendo canciones similares", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = playbackState.autoplayEnabled, onCheckedChange = onToggleAutoplay)
            }
            Spacer(modifier = Modifier.height(6.dp))

            if (playbackState.queue.isEmpty()) {
                EmptySection(message = stringResource(R.string.empty_queue))
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().height(390.dp),
                    contentPadding = PaddingValues(bottom = 20.dp)
                ) {
                    itemsIndexed(
                        items = playbackState.queue,
                        key = { index, track -> "${track.id}_$index" }
                    ) { index, track ->
                        val isCurrent = index == playbackState.currentIndex
                        val rowContent: @Composable () -> Unit = {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 3.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (isCurrent) accent.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surface)
                                    .then(
                                        if (isCurrent) Modifier.border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                                        else Modifier
                                    )
                                    .clickable { onSelectIndex(index) }
                                    .padding(start = 8.dp, end = 4.dp, top = 7.dp, bottom = 7.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(modifier = Modifier.size(44.dp)) {
                                    ArtworkImage(
                                        candidates = track.artworkFor(240),
                                        contentDescription = track.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(10.dp))
                                    )
                                    if (isCurrent) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(Color(0x88000000)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            PlayingEqualizerBars(accentColor = Color.White, isPlaying = playbackState.isPlaying)
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = track.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isCurrent) accent else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = track.artistDisplay,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (index > 0) {
                                    IconButton(onClick = { onMoveIndex(index, index - 1) }, modifier = Modifier.size(32.dp)) {
                                        Icon(Icons.Filled.ArrowUpward, contentDescription = "Subir", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(17.dp))
                                    }
                                }
                                if (index < playbackState.queue.lastIndex) {
                                    IconButton(onClick = { onMoveIndex(index, index + 1) }, modifier = Modifier.size(32.dp)) {
                                        Icon(Icons.Filled.ArrowDownward, contentDescription = "Bajar", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(17.dp))
                                    }
                                }
                                if (!isCurrent) {
                                    IconButton(onClick = { onRemoveIndex(index) }, modifier = Modifier.size(32.dp)) {
                                        Icon(Icons.Filled.Close, contentDescription = "Quitar", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(17.dp))
                                    }
                                }
                            }
                        }

                        if (isCurrent) {
                            rowContent()
                        } else {
                            val dismissState = rememberSwipeToDismissBoxState(
                                confirmValueChange = { value ->
                                    if (value == SwipeToDismissBoxValue.EndToStart) {
                                        onRemoveIndex(index)
                                        true
                                    } else {
                                        false
                                    }
                                }
                            )
                            SwipeToDismissBox(
                                state = dismissState,
                                enableDismissFromStartToEnd = false,
                                backgroundContent = {
                                    if (dismissState.dismissDirection == SwipeToDismissBoxValue.EndToStart) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .padding(horizontal = 14.dp, vertical = 3.dp)
                                                .clip(RoundedCornerShape(14.dp))
                                                .background(Color(0x66E53935))
                                                .padding(end = 20.dp),
                                            contentAlignment = Alignment.CenterEnd
                                        ) {
                                            Icon(Icons.Filled.Close, contentDescription = null, tint = Color.White)
                                        }
                                    } else {
                                        Box(modifier = Modifier.fillMaxSize())
                                    }
                                }
                            ) {
                                rowContent()
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun formatQueueDuration(totalSeconds: Int): String {
    if (totalSeconds <= 0) return "—"
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    return if (hours > 0) "${hours} h ${minutes} min" else "${minutes} min"
}
