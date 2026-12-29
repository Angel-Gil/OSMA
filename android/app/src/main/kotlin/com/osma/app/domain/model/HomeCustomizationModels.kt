package com.osma.app.domain.model

enum class SpeedDialItemType {
    TRACK,
    COLLECTION,
    ARTIST
}

data class SpeedDialItem(
    val id: String,
    val type: SpeedDialItemType,
    val title: String,
    val subtitle: String,
    val artworkUrl: String?,
    val track: Track? = null,
    val collection: CollectionSummary? = null,
    val artistBrowseId: String? = null
)

data class HomeLayoutPreferences(
    val hiddenShelfTitles: Set<String> = emptySet(),
    val shelfOrder: List<String> = emptyList()
)

enum class TrackSortOrder(val labelEs: String) {
    ORIGINAL("Original"),
    TITLE_ASC("Título A-Z"),
    TITLE_DESC("Título Z-A"),
    ARTIST_ASC("Artista A-Z"),
    DURATION_ASC("Duración (más cortas)"),
    DURATION_DESC("Duración (más largas)")
}

object HomeAndListHelper {

    fun applyHomeLayout(
        shelves: List<HomeShelf>,
        prefs: HomeLayoutPreferences
    ): List<HomeShelf> {
        val visible = shelves.filter { shelf ->
            shelf.title.isBlank() || shelf.title !in prefs.hiddenShelfTitles
        }
        if (prefs.shelfOrder.isEmpty()) return visible

        val rankMap = prefs.shelfOrder.withIndex().associate { (index, title) -> title to index }
        return visible.withIndex()
            .sortedWith(
                compareBy(
                    { indexed -> rankMap[indexed.value.title] ?: (prefs.shelfOrder.size + indexed.index) },
                    { indexed -> indexed.index }
                )
            )
            .map { it.value }
    }

    fun filterAndSortTracks(
        tracks: List<Track>,
        query: String,
        sortOrder: TrackSortOrder
    ): List<Track> {
        val trimmed = query.trim().lowercase()
        val filtered = if (trimmed.isEmpty()) {
            tracks
        } else {
            tracks.filter { track ->
                track.title.lowercase().contains(trimmed) ||
                    track.artistDisplay.lowercase().contains(trimmed) ||
                    (track.album?.name?.lowercase()?.contains(trimmed) == true)
            }
        }
        return when (sortOrder) {
            TrackSortOrder.ORIGINAL -> filtered
            TrackSortOrder.TITLE_ASC -> filtered.sortedBy { it.title.lowercase() }
            TrackSortOrder.TITLE_DESC -> filtered.sortedByDescending { it.title.lowercase() }
            TrackSortOrder.ARTIST_ASC -> filtered.sortedBy { it.artistDisplay.lowercase() }
            TrackSortOrder.DURATION_ASC -> filtered.sortedBy { it.durationSeconds ?: Int.MAX_VALUE }
            TrackSortOrder.DURATION_DESC -> filtered.sortedByDescending { it.durationSeconds ?: -1 }
        }
    }
}
