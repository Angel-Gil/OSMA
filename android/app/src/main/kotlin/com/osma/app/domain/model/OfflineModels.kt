package com.osma.app.domain.model

import com.osma.app.constants.PlaybackConstants

enum class AudioQuality(val storageKey: String, val bitRateHint: String) {
    HIGH("HIGH", "~160 kbps"),
    NORMAL("NORMAL", "~128 kbps"),
    LOW("LOW", "~64 kbps");

    companion object {
        fun fromStorageKey(raw: String?): AudioQuality =
            entries.firstOrNull { it.storageKey.equals(raw, ignoreCase = true) } ?: HIGH
    }
}

enum class DownloadFormat(val storageKey: String, val extension: String, val mimeType: String) {
    MP3("MP3", "mp3", "audio/mpeg"),
    M4A("M4A", "m4a", "audio/mp4");

    companion object {
        fun fromStorageKey(raw: String?): DownloadFormat =
            entries.firstOrNull { it.storageKey.equals(raw, ignoreCase = true) } ?: MP3
    }
}

data class LocalPlaylist(
    val id: String,
    val title: String,
    val tracks: List<Track>,
    val createdAtSecs: Long
) {
    fun toCollectionSummary(): CollectionSummary {
        val cover = tracks.firstOrNull { it.thumbnails.isNotEmpty() }?.thumbnails.orEmpty()
        val countLabel = if (tracks.size == 1) "1 canción" else "${tracks.size} canciones"
        return CollectionSummary(
            browseId = "${PlaybackConstants.LOCAL_PLAYLIST_PREFIX}$id",
            playlistId = null,
            title = title,
            subtitle = "Lista local · $countLabel",
            type = CollectionType.PLAYLIST,
            thumbnails = cover
        )
    }
}

data class DownloadedTrack(
    val track: Track,
    val quality: AudioQuality,
    val localUri: String,
    val isHls: Boolean,
    val sizeBytes: Long,
    val downloadedAtMs: Long,
    val fileName: String = "",
    val displayFolder: String = "Música/OSMA"
)

data class TaggedDownloadMetadata(
    val fileStem: String,
    val title: String,
    val artistsDisplay: String,
    val album: String?,
    val releaseYear: Int?,
    val genre: String?
)

data class ActiveDownloadProgress(
    val currentTitle: String,
    val completedCount: Int,
    val totalCount: Int,
    val currentTrackFraction: Float,
    val stageLabel: String = "Descargando",
    val currentTrackId: String = ""
) {
    val percent: Int
        get() = (currentTrackFraction.coerceIn(0f, 1f) * 100f).toInt()
}

data class ConnectivityBannerState(
    val isOnline: Boolean = true,
    val justRecovered: Boolean = false,
    val currentTrackGuaranteed: Boolean = false,
    val guaranteedUpcomingTitles: List<String> = emptyList()
)
