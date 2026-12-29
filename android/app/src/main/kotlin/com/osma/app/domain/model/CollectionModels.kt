package com.osma.app.domain.model

enum class CollectionType {
    ALBUM,
    PLAYLIST,
    ARTIST,
    MIX
}

data class CollectionSummary(
    val browseId: String,
    val playlistId: String?,
    val title: String,
    val subtitle: String,
    val type: CollectionType,
    val thumbnails: List<ThumbnailImage>
) {
    val bestThumbnailUrl: String?
        get() = thumbnails.maxByOrNull { it.width * it.height }?.url
            ?: thumbnails.lastOrNull()?.url

    fun artworkFor(targetPx: Int): ArtworkCandidates =
        ArtworkUrlHelper.resolveArtwork(thumbnails, targetPx)
}

data class HomeChip(
    val title: String,
    val params: String
)

data class HomeShelf(
    val title: String,
    val tracks: List<Track>,
    val collections: List<CollectionSummary>
)

data class HomeFeed(
    val chips: List<HomeChip>,
    val shelves: List<HomeShelf>,
    val continuation: String?
)

data class SearchResults(
    val tracks: List<Track>,
    val collections: List<CollectionSummary>
)

data class CollectionDetail(
    val summary: CollectionSummary,
    val description: String?,
    val tracks: List<Track>
)
