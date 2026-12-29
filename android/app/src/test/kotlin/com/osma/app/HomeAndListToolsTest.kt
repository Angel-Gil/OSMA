package com.osma.app

import com.osma.app.domain.model.AudioOutputProfile
import com.osma.app.domain.model.EntityReference
import com.osma.app.domain.model.HomeAndListHelper
import com.osma.app.domain.model.HomeLayoutPreferences
import com.osma.app.domain.model.HomeShelf
import com.osma.app.domain.model.Track
import com.osma.app.domain.model.TrackSortOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeAndListToolsTest {

    @Test
    fun bluetoothProfileSanitizesDeviceName() {
        val profile = AudioOutputProfile.bluetooth("Galaxy Buds2 Pro!!")
        assertEquals("bt_galaxy_buds2_pro", profile.key)
        assertTrue(profile.isHeadphones)
        assertEquals("bt_generic", AudioOutputProfile.bluetooth("   ").key)
    }

    @Test
    fun appliesHomeLayoutHidingAndReorderingPreservingNewShelves() {
        val shelves = listOf(
            HomeShelf("Rapidas", emptyList(), emptyList()),
            HomeShelf("Mixes", emptyList(), emptyList()),
            HomeShelf("Oculta", emptyList(), emptyList()),
            HomeShelf("Nueva", emptyList(), emptyList())
        )
        val prefs = HomeLayoutPreferences(
            hiddenShelfTitles = setOf("Oculta"),
            shelfOrder = listOf("Mixes", "Rapidas")
        )
        val result = HomeAndListHelper.applyHomeLayout(shelves, prefs).map { it.title }
        assertEquals(listOf("Mixes", "Rapidas", "Nueva"), result)
    }

    @Test
    fun filtersAndSortsTracksCorrectly() {
        val tracks = listOf(
            sampleTrack("1", "Zebra", "Carlos", 220),
            sampleTrack("2", "Aurora", "Ana", 180),
            sampleTrack("3", "Marea Alta", "Beto", 150)
        )
        assertEquals(
            listOf("2", "3", "1"),
            HomeAndListHelper.filterAndSortTracks(tracks, "", TrackSortOrder.TITLE_ASC).map { it.id }
        )
        assertEquals(
            listOf("2", "3", "1"),
            HomeAndListHelper.filterAndSortTracks(tracks, "", TrackSortOrder.ARTIST_ASC).map { it.id }
        )
        assertEquals(
            listOf("1", "3", "2"),
            HomeAndListHelper.filterAndSortTracks(tracks, "", TrackSortOrder.TITLE_DESC).map { it.id }
        )
        assertEquals(
            listOf("3", "2", "1"),
            HomeAndListHelper.filterAndSortTracks(tracks, "", TrackSortOrder.DURATION_ASC).map { it.id }
        )
        assertEquals(
            listOf("1", "2", "3"),
            HomeAndListHelper.filterAndSortTracks(tracks, "", TrackSortOrder.DURATION_DESC).map { it.id }
        )
        assertEquals(
            listOf("3"),
            HomeAndListHelper.filterAndSortTracks(tracks, "beto", TrackSortOrder.ORIGINAL).map { it.id }
        )
    }

    private fun sampleTrack(id: String, title: String, artist: String, durationSec: Int): Track = Track(
        id = id,
        title = title,
        artists = listOf(EntityReference(artist, null)),
        album = null,
        durationSeconds = durationSec,
        thumbnails = emptyList(),
        isExplicit = false
    )
}
