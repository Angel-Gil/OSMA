package com.osma.app.domain.model

import androidx.compose.runtime.Immutable

@Immutable
data class ThumbnailImage(
    val url: String,
    val width: Int,
    val height: Int
)

@Immutable
data class EntityReference(
    val name: String,
    val browseId: String?
)

@Immutable
data class Track(
    val id: String,
    val title: String,
    val artists: List<EntityReference>,
    val album: EntityReference?,
    val durationSeconds: Int?,
    val thumbnails: List<ThumbnailImage>,
    val isExplicit: Boolean,
    val isTopicAudio: Boolean = false
) {
    val artistDisplay: String
        get() = artists.joinToString(", ") { it.name }.ifBlank { "Artista desconocido" }

    val bestThumbnailUrl: String?
        get() = thumbnails.maxByOrNull { it.width * it.height }?.url
            ?: thumbnails.lastOrNull()?.url

    val highResArtworkUrl: String?
        get() = artworkFor(720).let { it.primaryUrl ?: it.fallbackUrl }

    fun artworkFor(targetPx: Int): ArtworkCandidates =
        ArtworkUrlHelper.resolveArtwork(thumbnails, targetPx, videoIdHint = id)

    val formattedDuration: String?
        get() = durationSeconds?.let(::formatSeconds)
}

fun formatSeconds(totalSeconds: Int): String {
    val safeSeconds = totalSeconds.coerceAtLeast(0)
    val hours = safeSeconds / 3600
    val minutes = (safeSeconds % 3600) / 60
    val seconds = safeSeconds % 60
    return if (hours > 0) {
        String.format("%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format("%d:%02d", minutes, seconds)
    }
}

fun formatMillis(positionMs: Long): String = formatSeconds((positionMs / 1000L).toInt())
