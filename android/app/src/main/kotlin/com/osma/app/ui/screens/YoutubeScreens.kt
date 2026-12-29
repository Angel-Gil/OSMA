package com.osma.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.osma.app.domain.model.ArtworkCandidates
import com.osma.app.domain.model.VideoQuality
import com.osma.app.domain.model.YoutubeVideo
import com.osma.app.domain.model.YoutubeWatchRecord
import com.osma.app.domain.model.formatMillis
import com.osma.app.ui.components.ArtworkImage
import com.osma.app.ui.components.EmptySection
import com.osma.app.ui.components.ErrorSection
import com.osma.app.ui.components.LoadingSection
import com.osma.app.ui.components.OsmaCircleIconButton
import com.osma.app.ui.components.osmaGlassBorderColor
import com.osma.app.ui.components.osmaGlassContainerColor
import com.osma.app.ui.state.YoutubeHomeUiState
import com.osma.app.ui.state.YoutubeSearchUiState
import com.osma.app.ui.theme.rememberOsmaWindowMetrics

@Composable
fun YoutubeHomeScreen(
    uiState: YoutubeHomeUiState,
    accentColor: Color,
    isSignedIn: Boolean = false,
    profileAvatarUrl: String? = null,
    onSignInClick: () -> Unit = {},
    onEnsureLoaded: () -> Unit,
    onSelectChip: (String?) -> Unit,
    onToggleFollowingOnly: () -> Unit = {},
    onRefresh: () -> Unit,
    onExitYoutubeMode: () -> Unit,
    onOpenSettings: () -> Unit,
    onPlayVideo: (YoutubeVideo, List<YoutubeVideo>, Long) -> Unit,
    onDownloadVideo: (YoutubeVideo) -> Unit,
    modifier: Modifier = Modifier
) {
    val metrics = rememberOsmaWindowMetrics()
    val horizontalPad = metrics.horizontalPadding

    LaunchedEffect(Unit) { onEnsureLoaded() }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = horizontalPad, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(accentColor.copy(alpha = 0.24f))
                        .border(1.dp, accentColor.copy(alpha = 0.45f), RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = accentColor, modifier = Modifier.size(20.dp))
                }
                Text(
                    text = "OSMA Video",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OsmaCircleIconButton(Icons.Filled.MusicNote, "Volver a Música", onExitYoutubeMode, size = 38.dp, iconSize = 19.dp)
                OsmaCircleIconButton(Icons.Filled.Refresh, "Recargar", onRefresh, size = 38.dp, iconSize = 19.dp)
                if (isSignedIn && !profileAvatarUrl.isNullOrBlank()) {
                    ArtworkImage(
                        candidates = ArtworkCandidates(primaryUrl = profileAvatarUrl, fallbackUrl = null),
                        contentDescription = "Cuenta",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .border(1.dp, accentColor.copy(alpha = 0.65f), CircleShape)
                            .clickable(onClick = onOpenSettings)
                    )
                } else {
                    OsmaCircleIconButton(
                        icon = Icons.Filled.AccountCircle,
                        contentDescription = if (isSignedIn) "Cuenta" else "Iniciar sesión",
                        onClick = if (isSignedIn) onOpenSettings else onSignInClick,
                        size = 38.dp,
                        iconSize = 20.dp
                    )
                }
                OsmaCircleIconButton(Icons.Filled.Settings, "Ajustes", onOpenSettings, size = 38.dp, iconSize = 19.dp)
            }
        }

        if (uiState.chips.isNotEmpty() || uiState.followedChannels.isNotEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = horizontalPad),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (uiState.followedChannels.isNotEmpty()) {
                    item(key = "chip_following") {
                        FilterChip(
                            selected = uiState.showFollowingOnly,
                            onClick = onToggleFollowingOnly,
                            label = { Text("Siguiendo", maxLines = 1) },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = osmaGlassContainerColor(),
                                selectedContainerColor = accentColor.copy(alpha = 0.28f),
                                selectedLabelColor = MaterialTheme.colorScheme.onBackground
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = uiState.showFollowingOnly,
                                borderColor = osmaGlassBorderColor(),
                                selectedBorderColor = accentColor.copy(alpha = 0.55f)
                            )
                        )
                    }
                }
                items(uiState.chips, key = { it.params }) { chip ->
                    val selected = !uiState.showFollowingOnly && uiState.selectedChipParams == chip.params
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectChip(chip.params) },
                        label = { Text(chip.title, maxLines = 1) },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = osmaGlassContainerColor(),
                            selectedContainerColor = accentColor.copy(alpha = 0.28f),
                            selectedLabelColor = MaterialTheme.colorScheme.onBackground
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            borderColor = osmaGlassBorderColor(),
                            selectedBorderColor = accentColor.copy(alpha = 0.55f)
                        )
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
        }

        when {
            uiState.isLoading && uiState.videos.isEmpty() -> LoadingSection(Modifier.weight(1f))
            uiState.errorMessage != null && uiState.videos.isEmpty() -> ErrorSection(uiState.errorMessage, onRefresh, Modifier.weight(1f))
            uiState.videos.isEmpty() && uiState.continueWatching.isEmpty() -> EmptySection("No se encontraron videos.", Modifier.weight(1f))
            else -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = horizontalPad, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                if (uiState.continueWatching.isNotEmpty() && !uiState.showFollowingOnly && uiState.selectedChipParams == null) {
                    item(key = "continue_watching") {
                        ContinueWatchingShelf(
                            records = uiState.continueWatching,
                            accentColor = accentColor,
                            onResume = { record -> onPlayVideo(record.video, uiState.videos, record.positionMs) }
                        )
                    }
                }
                items(uiState.videos, key = { it.id }) { video ->
                    YoutubeVideoCard(
                        video = video,
                        onClick = { onPlayVideo(video, uiState.videos, 0L) },
                        onDownloadClick = { onDownloadVideo(video) }
                    )
                }
                item { Spacer(modifier = Modifier.height(160.dp)) }
            }
        }
    }
}

@Composable
private fun ContinueWatchingShelf(
    records: List<YoutubeWatchRecord>,
    accentColor: Color,
    onResume: (YoutubeWatchRecord) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "Continuar viendo",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(records, key = { it.video.id }) { record ->
                Column(
                    modifier = Modifier
                        .width(190.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onResume(record) }
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        ArtworkImage(
                            candidates = ArtworkCandidates(record.video.bestThumbnailUrl, null),
                            contentDescription = record.video.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        val remainingMs = (record.durationMs - record.positionMs).coerceAtLeast(0L)
                        if (remainingMs > 0L) {
                            Text(
                                text = "Falta ${formatMillis(remainingMs)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(start = 6.dp, end = 6.dp, bottom = 8.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color.Black.copy(alpha = 0.78f))
                                    .padding(horizontal = 5.dp, vertical = 2.dp)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .fillMaxWidth()
                                .height(3.dp)
                                .background(Color.White.copy(alpha = 0.25f))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(record.progressFraction)
                                    .height(3.dp)
                                    .background(accentColor)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(5.dp))
                    Text(
                        text = record.video.title,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = record.video.channelName,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun YoutubeSearchScreen(
    uiState: YoutubeSearchUiState,
    accentColor: Color,
    onQueryChange: (String) -> Unit,
    onSubmitSearch: () -> Unit,
    onSearchRecent: (String) -> Unit = {},
    onClearQuery: () -> Unit,
    onPlayVideo: (YoutubeVideo, List<YoutubeVideo>) -> Unit,
    onDownloadVideo: (YoutubeVideo) -> Unit,
    modifier: Modifier = Modifier
) {
    val metrics = rememberOsmaWindowMetrics()
    val horizontalPad = metrics.horizontalPadding

    Column(modifier = modifier.fillMaxSize()) {
        Text(
            text = "Buscar en YouTube",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(horizontal = horizontalPad, vertical = 12.dp)
        )
        OutlinedTextField(
            value = uiState.query,
            onValueChange = onQueryChange,
            placeholder = { Text("Videos, canales, tutoriales…") },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            trailingIcon = {
                if (uiState.query.isNotEmpty()) {
                    IconButton(onClick = onClearQuery) {
                        Icon(Icons.Filled.Close, contentDescription = "Limpiar")
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(28.dp),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onSubmitSearch() }),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = osmaGlassContainerColor(),
                unfocusedContainerColor = osmaGlassContainerColor(),
                focusedBorderColor = accentColor.copy(alpha = 0.65f),
                unfocusedBorderColor = osmaGlassBorderColor()
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = horizontalPad)
        )
        Spacer(modifier = Modifier.height(10.dp))
        when {
            uiState.isLoading -> LoadingSection(Modifier.weight(1f))
            uiState.errorMessage != null -> ErrorSection(uiState.errorMessage, onSubmitSearch, Modifier.weight(1f))
            uiState.hasSearched && uiState.videos.isEmpty() -> EmptySection("Sin resultados para \"${uiState.query}\".", Modifier.weight(1f))
            !uiState.hasSearched -> if (uiState.recentSearches.isNotEmpty()) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = horizontalPad, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Búsquedas recientes",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        uiState.recentSearches.forEach { recent ->
                            FilterChip(
                                selected = false,
                                onClick = { onSearchRecent(recent) },
                                label = { Text(recent, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                            )
                        }
                    }
                }
            } else {
                EmptySection("Escribe algo para buscar videos en YouTube.", Modifier.weight(1f))
            }
            else -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = horizontalPad, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                items(uiState.videos, key = { it.id }) { video ->
                    YoutubeVideoCard(
                        video = video,
                        onClick = { onPlayVideo(video, uiState.videos) },
                        onDownloadClick = { onDownloadVideo(video) }
                    )
                }
                item { Spacer(modifier = Modifier.height(160.dp)) }
            }
        }
    }
}

@Composable
fun YoutubeVideoCard(
    video: YoutubeVideo,
    onClick: () -> Unit,
    onDownloadClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
        ) {
            ArtworkImage(
                candidates = ArtworkCandidates(video.bestThumbnailUrl, null),
                contentDescription = video.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            if (video.durationText.isNotBlank()) {
                Text(
                    text = video.durationText,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color.Black.copy(alpha = 0.78f))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
            verticalAlignment = Alignment.Top
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 6.dp)) {
                Text(
                    text = video.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (video.metaLine.isNotBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = video.metaLine,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            IconButton(onClick = onDownloadClick, modifier = Modifier.size(36.dp)) {
                Icon(
                    imageVector = Icons.Filled.Download,
                    contentDescription = "Descargar",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun YoutubeDownloadDialog(
    video: YoutubeVideo,
    initialQuality: VideoQuality,
    onDownloadMp4: (VideoQuality) -> Unit,
    onDownloadMp3: () -> Unit,
    onDismiss: () -> Unit
) {
    var selectedQuality by remember {
        mutableStateOf(if (initialQuality == VideoQuality.AUTO) VideoQuality.P720 else initialQuality)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Descargar de YouTube") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = video.title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Resolución MP4:",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    VideoQuality.entries.filter { it != VideoQuality.AUTO }.forEach { q ->
                        FilterChip(
                            selected = selectedQuality == q,
                            onClick = { selectedQuality = q },
                            label = { Text(q.labelEs) }
                        )
                    }
                }
                Button(onClick = { onDownloadMp4(selectedQuality) }, modifier = Modifier.fillMaxWidth()) {
                    Text("Descargar video MP4 (${selectedQuality.labelEs})")
                }
                OutlinedButton(onClick = onDownloadMp3, modifier = Modifier.fillMaxWidth()) {
                    Text("Descargar solo audio MP3")
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}
