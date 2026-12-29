package com.osma.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.osma.app.domain.model.PlaylistMatchItem
import com.osma.app.domain.model.Track

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaylistImportDialog(
    initialTitle: String,
    initialSpotifyUrl: String,
    isMatching: Boolean,
    matchProgress: Pair<Int, Int>,
    matchedItems: List<PlaylistMatchItem>,
    errorMessage: String?,
    accentColor: Color,
    onPickFileClick: () -> Unit,
    onImportSpotifyUrl: (String) -> Unit,
    onSelectCandidate: (Int, Int?) -> Unit,
    onConfirmSave: (String, List<Track>) -> Unit,
    onDismiss: () -> Unit
) {
    var playlistTitle by remember(initialTitle) { mutableStateOf(initialTitle) }
    var spotifyUrl by remember(initialSpotifyUrl) { mutableStateOf(initialSpotifyUrl) }

    val confidentCount = matchedItems.count { !it.isDoubtful && it.selectedCandidateIndex != null }
    val doubtfulItems = matchedItems.withIndex().filter { it.value.isDoubtful }
    val finalTracks = matchedItems.mapNotNull { item ->
        val idx = item.selectedCandidateIndex ?: return@mapNotNull null
        item.candidates.getOrNull(idx)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp)
        ) {
            Text("Importar playlist", style = MaterialTheme.typography.titleLarge)
            Text(
                text = "Desde archivo .m3u / .csv o enlace público de Spotify.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(10.dp))

            OutlinedButton(
                onClick = onPickFileClick,
                enabled = !isMatching,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Elegir archivo .m3u o .csv")
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = spotifyUrl,
                    onValueChange = { spotifyUrl = it },
                    placeholder = { Text("https://open.spotify.com/playlist/...") },
                    singleLine = true,
                    enabled = !isMatching,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                TextButton(
                    onClick = { onImportSpotifyUrl(spotifyUrl.trim()) },
                    enabled = !isMatching && spotifyUrl.isNotBlank()
                ) {
                    Text("Cargar", color = accentColor)
                }
            }

            if (isMatching) {
                Spacer(modifier = Modifier.height(12.dp))
                val (done, total) = matchProgress
                Text(
                    text = if (total > 0) "Buscando coincidencias ($done/$total)…" else "Leyendo playlist…",
                    style = MaterialTheme.typography.labelMedium
                )
                Spacer(modifier = Modifier.height(6.dp))
                if (total > 0) {
                    LinearProgressIndicator(progress = { done.toFloat() / total.toFloat() }, modifier = Modifier.fillMaxWidth())
                } else {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
            }

            if (!errorMessage.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(errorMessage, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }

            if (matchedItems.isNotEmpty() && !isMatching) {
                HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))
                OutlinedTextField(
                    value = playlistTitle,
                    onValueChange = { playlistTitle = it },
                    label = { Text("Nombre de la playlist") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Seguras: $confidentCount · Dudosas: ${doubtfulItems.size} · Total a guardar: ${finalTracks.size}",
                    style = MaterialTheme.typography.labelMedium,
                    color = accentColor
                )

                if (doubtfulItems.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text("Revisa las coincidencias dudosas:", style = MaterialTheme.typography.titleSmall)
                    doubtfulItems.forEach { (itemIndex, item) ->
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "${item.source.title} — ${item.source.artist.ifBlank { "?" }}",
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        item.candidates.take(3).forEachIndexed { candIdx, cand ->
                            FilterChip(
                                selected = item.selectedCandidateIndex == candIdx,
                                onClick = { onSelectCandidate(itemIndex, candIdx) },
                                label = {
                                    Text(
                                        text = "${cand.title} · ${cand.artistDisplay}",
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            )
                        }
                        FilterChip(
                            selected = item.selectedCandidateIndex == null,
                            onClick = { onSelectCandidate(itemIndex, null) },
                            label = { Text("Omitir") }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) { Text("Cancelar") }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            onConfirmSave(playlistTitle.trim().ifEmpty { "Playlist importada" }, finalTracks)
                        },
                        enabled = finalTracks.isNotEmpty()
                    ) {
                        Text("Guardar (${finalTracks.size})")
                    }
                }
            }
            Spacer(modifier = Modifier.height(18.dp))
        }
    }
}
