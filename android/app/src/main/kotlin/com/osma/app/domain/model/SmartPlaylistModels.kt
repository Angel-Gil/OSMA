package com.osma.app.domain.model

import com.osma.app.constants.PlaybackConstants

enum class SmartPlaylistKind(val id: String, val titleEs: String, val subtitleEs: String) {
    MOST_PLAYED("most_played", "Más escuchadas", "Tus canciones más repetidas"),
    RECENT_DOWNLOADS("recent_downloads", "Descargas recientes", "Guardadas offline recientemente"),
    NOT_PLAYED_30_DAYS("not_played_30d", "Sin escuchar hace 30 días", "Redescubre tu biblioteca");

    val browseId: String
        get() = "${PlaybackConstants.SMART_PLAYLIST_PREFIX}$id"

    companion object {
        fun fromBrowseId(browseId: String): SmartPlaylistKind? {
            if (!browseId.startsWith(PlaybackConstants.SMART_PLAYLIST_PREFIX)) return null
            val rawId = browseId.removePrefix(PlaybackConstants.SMART_PLAYLIST_PREFIX)
            return entries.firstOrNull { it.id == rawId }
        }
    }
}

/**
 * Construye listas inteligentes locales en memoria a partir del historial, recap, descargas y favoritos.
 */
object SmartPlaylistBuilder {

    const val DEFAULT_LIMIT = 30

    fun buildMostPlayed(
        recap: RecapSummary,
        historyTracks: List<Track>,
        limit: Int = DEFAULT_LIMIT
    ): List<Track> {
        val safeLimit = limit.coerceAtLeast(1)
        if (recap.topTracks.isNotEmpty()) {
            return recap.topTracks
                .sortedByDescending { it.playCount }
                .map { it.track }
                .distinctBy { it.id }
                .take(safeLimit)
        }
        if (historyTracks.isEmpty()) return emptyList()
        val counts = LinkedHashMap<String, Pair<Track, Int>>()
        historyTracks.forEach { track ->
            val current = counts[track.id]
            if (current == null) {
                counts[track.id] = track to 1
            } else {
                counts[track.id] = current.first to (current.second + 1)
            }
        }
        return counts.values
            .sortedByDescending { it.second }
            .map { it.first }
            .take(safeLimit)
    }

    fun buildRecentDownloads(
        downloadedTracks: List<DownloadedTrack>,
        limit: Int = DEFAULT_LIMIT
    ): List<Track> {
        val safeLimit = limit.coerceAtLeast(1)
        return downloadedTracks
            .sortedByDescending { it.downloadedAtMs }
            .map { it.track }
            .distinctBy { it.id }
            .take(safeLimit)
    }

    fun buildForgotten30Days(
        likedTracks: List<Track>,
        localPlaylists: List<LocalPlaylist>,
        downloadedTracks: List<DownloadedTrack>,
        recent30DayRecap: RecapSummary,
        limit: Int = DEFAULT_LIMIT
    ): List<Track> {
        val safeLimit = limit.coerceAtLeast(1)
        val recentlyPlayedIds = recent30DayRecap.topTracks.map { it.track.id }.toSet()
        val libraryPool = (likedTracks + localPlaylists.flatMap { it.tracks } + downloadedTracks.map { it.track })
            .distinctBy { it.id }
        return libraryPool
            .filterNot { it.id in recentlyPlayedIds }
            .take(safeLimit)
    }

    fun toCollectionSummary(kind: SmartPlaylistKind, tracks: List<Track>): CollectionSummary {
        val cover = tracks.firstOrNull { it.thumbnails.isNotEmpty() }?.thumbnails.orEmpty()
        val countLabel = when (tracks.size) {
            0 -> "Lista inteligente"
            1 -> "Lista inteligente · 1 canción"
            else -> "Lista inteligente · ${tracks.size} canciones"
        }
        return CollectionSummary(
            browseId = kind.browseId,
            playlistId = null,
            title = kind.titleEs,
            subtitle = countLabel,
            type = CollectionType.PLAYLIST,
            thumbnails = cover
        )
    }
}
