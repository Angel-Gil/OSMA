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
        maxCount: Int = 6
    ): List<Track> {
        if (maxCount <= 0) return emptyList()
        if (!preferTopic) {
            val fromSeeds = extraSeeds.distinctBy { it.id }.shuffled(random).take(3)
            val seedIds = fromSeeds.mapTo(mutableSetOf()) { it.id }
            val fromFeed = shelves
                .flatMap { it.tracks }
                .distinctBy { it.id }
                .filterNot { it.id in seedIds }
                .shuffled(random)
                .take((maxCount - fromSeeds.size).coerceAtLeast(0))
            return (fromSeeds + fromFeed).shuffled(random).take(maxCount)
        }

        val (topicSeedsRaw, normalSeedsRaw) = extraSeeds.distinctBy { it.id }.partition { it.isTopicAudio }
        val topicSeeds = topicSeedsRaw.shuffled(random)
        val normalSeeds = normalSeedsRaw.shuffled(random)
        val chosenSeedTopics = topicSeeds.take(3)
        val usedIds = chosenSeedTopics.mapTo(mutableSetOf()) { it.id }

        val (feedTopicRaw, feedNormalRaw) = shelves
            .flatMap { it.tracks }
            .distinctBy { it.id }
            .filterNot { it.id in usedIds }
            .partition { it.isTopicAudio }
        val feedTopics = feedTopicRaw.shuffled(random)
        val feedNormals = feedNormalRaw.shuffled(random)

        val selected = mutableListOf<Track>()
        selected.addAll(chosenSeedTopics)
        for (candidate in feedTopics) {
            if (selected.size >= maxCount) break
            if (usedIds.add(candidate.id)) selected.add(candidate)
        }
        // Si faltaron pistas Topic en el feed, aprovechar otros Topic de semillas.
        for (candidate in topicSeeds.drop(3)) {
            if (selected.size >= maxCount) break
            if (usedIds.add(candidate.id)) selected.add(candidate)
        }
        // Respaldo con versiones normales solo cuando no alcanzan las pistas Topic.
        for (candidate in normalSeeds + feedNormals) {
            if (selected.size >= maxCount) break
            if (usedIds.add(candidate.id)) selected.add(candidate)
        }
        return selected.shuffled(random)
    }
}
