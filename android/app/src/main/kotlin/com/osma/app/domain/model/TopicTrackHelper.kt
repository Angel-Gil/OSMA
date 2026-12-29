package com.osma.app.domain.model

import kotlin.random.Random

/**
 * Prioriza pistas oficiales Topic (`ATV`) manteniendo versiones normales como respaldo.
 */
object TopicTrackHelper {

    fun prioritizeTopicTracks(
        tracks: List<Track>,
        random: Random? = null,
        preferTopic: Boolean = true
    ): List<Track> {
        val unique = tracks.distinctBy { it.id }
        if (!preferTopic) {
            return if (random != null) unique.shuffled(random) else unique
        }
        val (topic, normal) = unique.partition { it.isTopicAudio }
        val orderedTopic = if (random != null) topic.shuffled(random) else topic
        val orderedNormal = if (random != null) normal.shuffled(random) else normal
        return orderedTopic + orderedNormal
    }

    fun buildQuickPicksHero(
        shelves: List<HomeShelf>,
        extraSeeds: List<Track>,
        random: Random,
        preferTopic: Boolean = true,
        maxCount: Int = 6,
        excludeIds: Set<String> = emptySet()
    ): List<Track> {
        if (maxCount <= 0) return emptyList()
        if (!preferTopic) {
            val allSeeds = extraSeeds.distinctBy { it.id }
            val freshSeeds = allSeeds.filterNot { it.id in excludeIds }.shuffled(random)
            val staleSeeds = allSeeds.filter { it.id in excludeIds }.shuffled(random)
            val fromSeeds = (freshSeeds + staleSeeds).take(3)
            val seedIds = fromSeeds.mapTo(mutableSetOf()) { it.id }
            val allFeed = shelves.flatMap { it.tracks }.distinctBy { it.id }.filterNot { it.id in seedIds }
            val freshFeed = allFeed.filterNot { it.id in excludeIds }.shuffled(random)
            val staleFeed = allFeed.filter { it.id in excludeIds }.shuffled(random)
            val fromFeed = (freshFeed + staleFeed).take((maxCount - fromSeeds.size).coerceAtLeast(0))
            return (fromSeeds + fromFeed).shuffled(random).take(maxCount)
        }

        val allUnique = (extraSeeds + shelves.flatMap { it.tracks }).distinctBy { it.id }
        val freshPool = allUnique.filterNot { it.id in excludeIds }
        val stalePool = allUnique.filter { it.id in excludeIds }
        val (freshTopic, freshNormal) = freshPool.partition { it.isTopicAudio }
        val (staleTopic, staleNormal) = stalePool.partition { it.isTopicAudio }

        val seedIdSet = extraSeeds.mapTo(mutableSetOf()) { it.id }
        val (freshSeedTopics, freshFeedTopics) = freshTopic.partition { it.id in seedIdSet }

        val selected = mutableListOf<Track>()
        val usedIds = mutableSetOf<String>()

        // Primero pistas frescas Topic (priorizando hasta 3 de semillas locales/radio), luego frescas normales, y al final vistas antes.
        val orderedBuckets = listOf(
            freshSeedTopics.shuffled(random).take(3),
            freshFeedTopics.shuffled(random),
            freshSeedTopics.shuffled(random),
            freshNormal.shuffled(random),
            staleTopic.shuffled(random),
            staleNormal.shuffled(random)
        )
        for (bucket in orderedBuckets) {
            for (candidate in bucket) {
                if (selected.size >= maxCount) break
                if (usedIds.add(candidate.id)) selected.add(candidate)
            }
            if (selected.size >= maxCount) break
        }
        return selected.shuffled(random)
    }

    /**
     * Combina estantes base, estantes de descubrimiento (chips) y pistas de radio local
     * priorizando canciones y mixes no mostrados en la recarga anterior, sin duplicar pistas.
     */
    fun mergeDiverseShelves(
        baseShelves: List<HomeShelf>,
        discoveryShelves: List<HomeShelf>,
        radioTracks: List<Track>,
        excludeTrackIds: Set<String>,
        excludeCollectionIds: Set<String>,
        random: Random,
        preferTopic: Boolean = true
    ): List<HomeShelf> {
        val rawTracks = (discoveryShelves.flatMap { it.tracks } + radioTracks + baseShelves.flatMap { it.tracks })
            .distinctBy { it.id }
        val freshTracks = prioritizeTopicTracks(
            rawTracks.filterNot { it.id in excludeTrackIds },
            random,
            preferTopic
        )
        val staleTracks = prioritizeTopicTracks(
            rawTracks.filter { it.id in excludeTrackIds },
            random,
            preferTopic
        )
        val trackPool = freshTracks + staleTracks

        val rawCollections = (discoveryShelves.flatMap { it.collections } + baseShelves.flatMap { it.collections })
            .distinctBy { it.browseId }
        val freshCollections = rawCollections.filterNot { it.browseId in excludeCollectionIds }.shuffled(random)
        val staleCollections = rawCollections.filter { it.browseId in excludeCollectionIds }.shuffled(random)
        val collectionPool = freshCollections + staleCollections

        var trackCursor = 0
        val usedTrackIds = mutableSetOf<String>()
        var collectionCursor = 0
        val usedCollectionIds = mutableSetOf<String>()

        fun takeTracks(targetCount: Int): List<Track> {
            if (targetCount <= 0) return emptyList()
            val picked = mutableListOf<Track>()
            while (trackCursor < trackPool.size && picked.size < targetCount) {
                val candidate = trackPool[trackCursor++]
                if (usedTrackIds.add(candidate.id)) picked.add(candidate)
            }
            return picked
        }

        fun takeCollections(targetCount: Int): List<CollectionSummary> {
            if (targetCount <= 0) return emptyList()
            val picked = mutableListOf<CollectionSummary>()
            while (collectionCursor < collectionPool.size && picked.size < targetCount) {
                val candidate = collectionPool[collectionCursor++]
                if (usedCollectionIds.add(candidate.browseId)) picked.add(candidate)
            }
            return picked
        }

        val merged = mutableListOf<HomeShelf>()
        val usedTitles = mutableSetOf<String>()

        for (shelf in baseShelves) {
            if (shelf.title.isNotBlank()) usedTitles.add(shelf.title.lowercase())
            val nextTracks = takeTracks(shelf.tracks.size)
            val nextCollections = takeCollections(shelf.collections.size)
            if (nextTracks.isNotEmpty() || nextCollections.isNotEmpty()) {
                merged.add(shelf.copy(tracks = nextTracks, collections = nextCollections))
            }
        }

        var extraShelvesAdded = 0
        for (extra in discoveryShelves) {
            if (extraShelvesAdded >= 2) break
            val normalizedTitle = extra.title.trim().lowercase()
            if (normalizedTitle.isEmpty() || normalizedTitle in usedTitles) continue
            val remainingFreshTracks = extra.tracks.filter { it.id !in usedTrackIds && it.id !in excludeTrackIds }
            val remainingFreshCollections = extra.collections.filter { it.browseId !in usedCollectionIds && it.browseId !in excludeCollectionIds }
            val pickedTracks = prioritizeTopicTracks(remainingFreshTracks, random, preferTopic)
                .take(extra.tracks.size.coerceAtMost(8))
            val pickedCollections = remainingFreshCollections
                .shuffled(random)
                .take(extra.collections.size.coerceAtMost(8))
            if (pickedTracks.isEmpty() && pickedCollections.isEmpty()) continue
            pickedTracks.forEach { usedTrackIds.add(it.id) }
            pickedCollections.forEach { usedCollectionIds.add(it.browseId) }
            usedTitles.add(normalizedTitle)
            merged.add(extra.copy(tracks = pickedTracks, collections = pickedCollections))
            extraShelvesAdded += 1
        }

        return merged
    }
}
