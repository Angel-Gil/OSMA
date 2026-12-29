package com.osma.app

import com.osma.app.domain.model.CollectionSummary
import com.osma.app.domain.model.CollectionType
import com.osma.app.domain.model.EntityReference
import com.osma.app.domain.model.HomeShelf
import com.osma.app.domain.model.TopicTrackHelper
import com.osma.app.domain.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class TopicTrackHelperTest {

    private fun track(id: String, isTopic: Boolean): Track = Track(
        id = id,
        title = "Song $id",
        artists = listOf(EntityReference("Artist", null)),
        album = null,
        durationSeconds = 200,
        thumbnails = emptyList(),
        isExplicit = false,
        isTopicAudio = isTopic
    )

    @Test
    fun prioritizeTopicTracks_putsTopicFirstAndFallsBackToNormal() {
        val input = listOf(
            track("n1", false),
            track("t1", true),
            track("n2", false),
            track("t2", true),
            track("t1", true)
        )
        val result = TopicTrackHelper.prioritizeTopicTracks(input, random = null, preferTopic = true)
        assertEquals(listOf("t1", "t2", "n1", "n2"), result.map { it.id })

        val normalOnly = TopicTrackHelper.prioritizeTopicTracks(
            listOf(track("n1", false), track("n2", false)),
            random = null,
            preferTopic = true
        )
        assertEquals(listOf("n1", "n2"), normalOnly.map { it.id })
    }

    @Test
    fun buildQuickPicksHero_fillsWithTopicFirstWhenAvailable() {
        val shelves = listOf(
            HomeShelf(
                title = "Selección rápida",
                tracks = (1..4).map { track("ft$it", true) } + (1..4).map { track("fn$it", false) },
                collections = emptyList()
            )
        )
        val seeds = (1..3).map { track("st$it", true) } + listOf(track("sn1", false))
        val hero = TopicTrackHelper.buildQuickPicksHero(shelves, seeds, Random(42), preferTopic = true, maxCount = 6)

        assertEquals(6, hero.size)
        assertTrue(hero.all { it.isTopicAudio })
    }

    @Test
    fun buildQuickPicksHero_fallsBackToNormalWhenNotEnoughTopicTracks() {
        val shelves = listOf(
            HomeShelf(
                title = "Selección rápida",
                tracks = listOf(track("ft1", true)) + (1..5).map { track("fn$it", false) },
                collections = emptyList()
            )
        )
        val hero = TopicTrackHelper.buildQuickPicksHero(shelves, emptyList(), Random(7), preferTopic = true, maxCount = 6)
        assertEquals(6, hero.size)
        assertEquals(1, hero.count { it.isTopicAudio })
        assertEquals(5, hero.count { !it.isTopicAudio })

        val noTopicShelves = listOf(
            HomeShelf(
                title = "Solo videos",
                tracks = (1..4).map { track("vn$it", false) },
                collections = emptyList()
            )
        )
        val fallbackHero = TopicTrackHelper.buildQuickPicksHero(noTopicShelves, emptyList(), Random(7), preferTopic = true, maxCount = 6)
        assertEquals(4, fallbackHero.size)
        assertTrue(fallbackHero.none { it.isTopicAudio })
    }

    @Test
    fun prioritizeTopicTracks_respectsDisabledFlag() {
        val input = listOf(track("n1", false), track("t1", true), track("n2", false))
        val result = TopicTrackHelper.prioritizeTopicTracks(input, random = null, preferTopic = false)
        assertEquals(listOf("n1", "t1", "n2"), result.map { it.id })
    }

    @Test
    fun buildQuickPicksHero_excludesPreviouslyShownTracksWhenFreshExist() {
        val oldIds = setOf("old1", "old2", "old3", "old4", "old5", "old6")
        val shelves = listOf(
            HomeShelf(
                title = "Base",
                tracks = oldIds.map { track(it, true) } + (1..6).map { track("new$it", true) },
                collections = emptyList()
            )
        )
        val hero = TopicTrackHelper.buildQuickPicksHero(
            shelves = shelves,
            extraSeeds = emptyList(),
            random = Random(99),
            preferTopic = true,
            maxCount = 6,
            excludeIds = oldIds
        )
        assertEquals(6, hero.size)
        assertTrue(hero.none { it.id in oldIds })
    }

    @Test
    fun mergeDiverseShelves_replacesSeenTracksAndCollectionsWithoutDuplicates() {
        fun col(id: String) = CollectionSummary(id, null, "Mix $id", "", CollectionType.MIX, emptyList())
        val base = listOf(
            HomeShelf(
                title = "Selección rápida",
                tracks = listOf(track("old1", true), track("old2", true)),
                collections = emptyList()
            ),
            HomeShelf(
                title = "Mixes",
                tracks = emptyList(),
                collections = listOf(col("mold1"), col("mold2"))
            )
        )
        val discovery = listOf(
            HomeShelf(
                title = "Energía",
                tracks = listOf(track("fresh1", true), track("fresh2", true), track("fresh3", true)),
                collections = listOf(col("mfresh1"), col("mfresh2"))
            )
        )
        val merged = TopicTrackHelper.mergeDiverseShelves(
            baseShelves = base,
            discoveryShelves = discovery,
            radioTracks = listOf(track("radio1", true)),
            excludeTrackIds = setOf("old1", "old2"),
            excludeCollectionIds = setOf("mold1", "mold2"),
            random = Random(12),
            preferTopic = true
        )
        val quickShelf = merged.first { it.title == "Selección rápida" }
        assertEquals(2, quickShelf.tracks.size)
        assertTrue(quickShelf.tracks.none { it.id in setOf("old1", "old2") })
        val mixesShelf = merged.first { it.title == "Mixes" }
        assertEquals(setOf("mfresh1", "mfresh2"), mixesShelf.collections.map { it.browseId }.toSet())
        val allTrackIds = merged.flatMap { it.tracks }.map { it.id }
        assertEquals(allTrackIds.size, allTrackIds.toSet().size)
    }
}
