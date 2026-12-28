package com.ytma.app.domain.model

data class AccountProfile(
    val name: String,
    val handle: String,
    val avatarUrl: String?
)

enum class LyricsSyncType {
    SYLLABLE,
    WORD,
    LINE,
    PLAIN,
    UNAVAILABLE
}

enum class SearchFilter {
    ALL,
    SONGS,
    ALBUMS,
    PLAYLISTS,
    ARTISTS
}

data class ArtistDetail(
    val browseId: String,
    val name: String,
    val subtitle: String,
    val description: String?,
    val thumbnails: List<ThumbnailImage>,
    val radioPlaylistId: String?,
    val topSongs: List<Track>,
    val albums: List<CollectionSummary>,
    val singles: List<CollectionSummary>
) {
    val highResArtworkUrl: String?
        get() = ArtworkUrlHelper.resolveArtwork(thumbnails, 720).primaryUrl
}

data class RecapTrackStat(
    val track: Track,
    val playCount: Int,
    val totalSeconds: Long
)

data class RecapArtistStat(
    val name: String,
    val browseId: String?,
    val thumbnailUrl: String?,
    val playCount: Int,
    val totalSeconds: Long
)

data class RecapSummary(
    val totalPlays: Int = 0,
    val totalMinutes: Long = 0L,
    val topTracks: List<RecapTrackStat> = emptyList(),
    val topArtists: List<RecapArtistStat> = emptyList()
)

data class BackupImportSummary(
    val likesAdded: Int,
    val playlistsAdded: Int,
    val historyAdded: Int
)

data class LyricWord(
    val startMs: Long,
    val endMs: Long,
    val text: String
)

data class LyricLine(
    val startMs: Long,
    val endMs: Long,
    val text: String,
    val words: List<LyricWord>,
    val isInstrumental: Boolean
)

data class LyricsData(
    val provider: String = "",
    val syncType: LyricsSyncType = LyricsSyncType.UNAVAILABLE,
    val lines: List<LyricLine> = emptyList()
)

data class SkipSegment(
    val startMs: Long,
    val endMs: Long,
    val category: String
)

enum class LibraryTab {
    LIKED,
    PLAYLISTS,
    DOWNLOADS,
    DEVICE,
    HISTORY,
    ALBUMS
}

data class PlaybackExtrasState(
    val lyrics: LyricsData = LyricsData(),
    val isLoadingLyrics: Boolean = false,
    val lyricsOffsetMs: Long = 0L,
    val isPerTrackLyricsOffset: Boolean = false,
    val lyricsAppearance: LyricsAppearanceConfig = LyricsAppearanceConfig(),
    val translatedLines: List<String> = emptyList(),
    val isTranslatingLyrics: Boolean = false,
    val skipSegments: List<SkipSegment> = emptyList(),
    val sponsorBlockEnabled: Boolean = true,
    val skipNotice: String? = null,
    val likedTrackIds: Set<String> = emptySet(),
    val isSignedIn: Boolean = false
)
