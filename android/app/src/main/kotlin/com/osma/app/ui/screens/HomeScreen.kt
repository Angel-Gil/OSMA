package com.osma.app.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.osma.app.R
import com.osma.app.domain.model.ActiveDownloadProgress
import com.osma.app.domain.model.ArtworkCandidates
import com.osma.app.domain.model.CollectionSummary
import com.osma.app.domain.model.SpeedDialItem
import com.osma.app.domain.model.Track
import com.osma.app.ui.components.ArtworkImage
import com.osma.app.ui.components.CollectionCard
import com.osma.app.ui.components.EmptySection
import com.osma.app.ui.components.ErrorSection
import com.osma.app.ui.components.LoadingSection
import com.osma.app.ui.components.SpeedDialSection
import com.osma.app.ui.components.TrackRow
import com.osma.app.ui.components.OsmaCircleIconButton
import com.osma.app.ui.components.OsmaPillActionButton
import com.osma.app.ui.components.osmaGlassBorderColor
import com.osma.app.ui.components.osmaGlassContainerColor
import com.osma.app.ui.state.HomeUiState
import com.osma.app.ui.theme.rememberOsmaWindowMetrics

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(
    uiState: HomeUiState,
    activeTrackId: String?,
    accentColor: Color,
    downloadedTrackIds: Set<String>,
    preloadedTrackIds: Set<String>,
    activeDownloadProgress: ActiveDownloadProgress? = null,
    isSignedIn: Boolean = false,
    profileAvatarUrl: String? = null,
    onSelectChip: (String?) -> Unit,
    onRefresh: () -> Unit,
    onOpenCustomizeHome: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onSpeedDialClick: (SpeedDialItem) -> Unit = {},
    onUnpinSpeedDial: (String) -> Unit = {},
    onTogglePinTrack: (Track) -> Unit = {},
    onPlayTrack: (Track) -> Unit,
    onPlayNext: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    onDownloadTrack: (Track) -> Unit,
    onRemoveDownload: (String) -> Unit,
    onOpenCollection: (CollectionSummary) -> Unit,
    onOpenArtist: (String) -> Unit = {},
    onStartMoodRadio: (String, List<Track>) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    val metrics = rememberOsmaWindowMetrics()
    val horizontalPad = metrics.horizontalPadding
    val pinnedIds = uiState.speedDialItems.map { it.id }.toSet()
    val heroTracks = uiState.heroTracks.ifEmpty {
        uiState.shelves.firstOrNull { it.tracks.isNotEmpty() }?.tracks?.take(6).orEmpty()
    }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = horizontalPad, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(accentColor.copy(alpha = 0.24f))
                        .border(1.dp, accentColor.copy(alpha = 0.45f), RoundedCornerShape(11.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.GraphicEq,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OsmaCircleIconButton(
                    icon = Icons.Filled.Tune,
                    contentDescription = "Personalizar inicio",
                    onClick = onOpenCustomizeHome,
                    size = 38.dp,
                    iconSize = 19.dp
                )
                OsmaCircleIconButton(
                    icon = Icons.Filled.Refresh,
                    contentDescription = stringResource(R.string.retry),
                    onClick = onRefresh,
                    size = 38.dp,
                    iconSize = 19.dp
                )
                if (isSignedIn && !profileAvatarUrl.isNullOrBlank()) {
                    ArtworkImage(
                        candidates = ArtworkCandidates(profileAvatarUrl, null),
                        contentDescription = "Ajustes",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .border(1.dp, accentColor.copy(alpha = 0.6f), CircleShape)
                            .clickable(onClick = onOpenSettings)
                    )
                } else {
                    OsmaCircleIconButton(
                        icon = Icons.Filled.Person,
                        contentDescription = "Ajustes",
                        onClick = onOpenSettings,
                        size = 38.dp,
                        iconSize = 19.dp,
                        isHighlighted = true,
                        accentColor = accentColor
                    )
                }
            }
        }

        if (uiState.chips.isNotEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = horizontalPad),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(items = uiState.chips, key = { it.params }) { chip ->
                    val selected = uiState.selectedChipParams == chip.params
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectChip(chip.params) },
                        label = { Text(text = chip.title, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal) },
                        shape = RoundedCornerShape(20.dp),
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = osmaGlassContainerColor(),
                            selectedContainerColor = accentColor.copy(alpha = 0.28f),
                            labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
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

        val activeChipTitle = uiState.selectedChipParams?.let { params ->
            uiState.chips.firstOrNull { it.params == params }?.title
        }
        val moodTracks = (heroTracks + uiState.shelves.flatMap { it.tracks }).distinctBy { it.id }
        if (!activeChipTitle.isNullOrBlank() && moodTracks.isNotEmpty()) {
            Box(modifier = Modifier.padding(horizontal = horizontalPad, vertical = 2.dp)) {
                OsmaPillActionButton(
                    label = "Radio de $activeChipTitle",
                    icon = Icons.Filled.Radio,
                    onClick = { onStartMoodRadio(activeChipTitle, moodTracks) },
                    isHighlighted = true,
                    accentColor = accentColor
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
        }

        when {
            uiState.isLoading && uiState.shelves.isEmpty() -> LoadingSection(Modifier.weight(1f))
            uiState.errorMessage != null && uiState.shelves.isEmpty() -> ErrorSection(uiState.errorMessage, onRefresh, Modifier.weight(1f))
            uiState.shelves.isEmpty() && uiState.speedDialItems.isEmpty() -> EmptySection(stringResource(R.string.empty_home), Modifier.weight(1f))
            else -> LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 168.dp)) {
                if (heroTracks.isNotEmpty()) {
                    item(key = "hero_quick_pick") {
                        HomeHeroQuickPickCarousel(
                            tracks = heroTracks,
                            horizontalPad = horizontalPad,
                            accentColor = accentColor,
                            onPlayTrack = onPlayTrack
                        )
                    }
                }
                if (uiState.speedDialItems.isNotEmpty()) {
                    item(key = "speed_dial") {
                        SpeedDialSection(
                            items = uiState.speedDialItems,
                            columns = if (metrics.gridColumns >= 2) 4 else 3,
                            horizontalPadding = horizontalPad,
                            onItemClick = onSpeedDialClick,
                            onItemLongClick = { onUnpinSpeedDial(it.id) },
                            onCustomizeClick = onOpenCustomizeHome
                        )
                    }
                }
                items(items = uiState.shelves) { shelf ->
                    if (shelf.title.isNotBlank()) {
                        Text(
                            text = shelf.title,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier
                                .fillMaxWidth()
                                .combinedClickable(
                                    onClick = {},
                                    onLongClick = onOpenCustomizeHome
                                )
                                .padding(horizontal = horizontalPad, vertical = 12.dp)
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
                                    isPinnedToSpeedDial = "track_${track.id}" in pinnedIds,
                                    onTogglePinSpeedDial = { onTogglePinTrack(track) },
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

@Composable
private fun HomeHeroQuickPickCarousel(
    tracks: List<Track>,
    horizontalPad: Dp,
    accentColor: Color,
    onPlayTrack: (Track) -> Unit
) {
    val pagerState = rememberPagerState(pageCount = { tracks.size })
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "Selección rápida",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(horizontal = horizontalPad, vertical = 10.dp)
        )
        HorizontalPager(
            state = pagerState,
            key = { tracks[it].id },
            contentPadding = PaddingValues(horizontal = horizontalPad),
            pageSpacing = 12.dp,
            modifier = Modifier.fillMaxWidth()
        ) { page ->
            val track = tracks[page]
            val cardShape = RoundedCornerShape(24.dp)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(248.dp)
                    .clip(cardShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .clickable { onPlayTrack(track) }
            ) {
                ArtworkImage(
                    candidates = track.artworkFor(720),
                    contentDescription = track.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0f to Color.Transparent,
                                0.40f to Color(0x28000000),
                                1f to Color(0xDC08080C)
                            )
                        )
                )
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = "Selección rápida",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                            color = Color.White,
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0x66000000))
                                .border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(12.dp))
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = track.title,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = track.artistDisplay,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.85f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(Color(0x66000000))
                            .border(1.dp, Color(0x55FFFFFF), CircleShape)
                            .clickable { onPlayTrack(track) },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = "Reproducir",
                            tint = Color.White,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            repeat(tracks.size) { index ->
                val isCurrent = pagerState.currentPage == index
                val width by animateDpAsState(targetValue = if (isCurrent) 20.dp else 6.dp, label = "hero_dot_w")
                val color by animateColorAsState(
                    targetValue = if (isCurrent) accentColor else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
                    label = "hero_dot_c"
                )
                Box(
                    modifier = Modifier
                        .padding(horizontal = 3.dp)
                        .height(6.dp)
                        .width(width)
                        .clip(RoundedCornerShape(4.dp))
                        .background(color)
                )
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
    }
}
