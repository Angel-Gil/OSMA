package com.osma.app

import com.osma.app.domain.model.EntityReference
import com.osma.app.domain.model.QueueOrderHelper
import com.osma.app.domain.model.Track
import org.junit.Assert.assertEquals
import org.junit.Test

class QueueOrderHelperTest {

    private fun track(id: String, title: String, artist: String = "Artist"): Track = Track(
        id = id,
        title = title,
        artists = listOf(EntityReference(artist, null)),
        album = null,
        durationSeconds = 180,
        thumbnails = emptyList(),
        isExplicit = false
    )

    @Test
    fun filterNewUniqueTracks_blocksDuplicateIdsAndTopicVideoEquivalents() {
        val existing = listOf(
            track("id_1", "Space Cadet", "Metro Boomin"),
            track("id_2", "FEEL ME?? (Official Video)", "Trueno")
        )
        val candidates = listOf(
            track("id_1", "Space Cadet", "Metro Boomin"),
            track("id_2_topic", "FEEL ME??", "Trueno - Topic"),
            track("id_3", "HUMBLE.", "Kendrick Lamar"),
            track("id_3_dup", "HUMBLE. [Lyrics]", "Kendrick Lamar")
        )
        val filtered = QueueOrderHelper.filterNewUniqueTracks(existing, candidates)
        assertEquals(listOf("id_3"), filtered.map { it.id })
    }

    @Test
    fun restoreOriginalOrderForTrack_keepsInsertedOrUpgradedTrackActive() {
        val original = listOf(
            track("a", "Canción A", "Artista 1"),
            track("b", "Canción B (Official Video)", "Artista 2"),
            track("c", "Canción C", "Artista 3")
        )
        val upgradedB = track("b_topic", "Canción B", "Artista 2 - Topic")
        val (restoredUpgraded, idxUpgraded) = QueueOrderHelper.restoreOriginalOrderForTrack(original, upgradedB)
        assertEquals(1, idxUpgraded)
        assertEquals("b", restoredUpgraded[idxUpgraded].id)

        val smartShuffleExtra = track("extra_1", "Extra", "Otro")
        val (restoredExtra, idxExtra) = QueueOrderHelper.restoreOriginalOrderForTrack(original, smartShuffleExtra)
        assertEquals(0, idxExtra)
        assertEquals("extra_1", restoredExtra[0].id)
        assertEquals(4, restoredExtra.size)
    }
}
