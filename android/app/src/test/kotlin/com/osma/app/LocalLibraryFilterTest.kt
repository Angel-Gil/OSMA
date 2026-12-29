package com.osma.app

import com.osma.app.domain.model.EntityReference
import com.osma.app.domain.model.FolderFilterMode
import com.osma.app.domain.model.LocalAudioItem
import com.osma.app.domain.model.LocalFolderFilterConfig
import com.osma.app.domain.model.LocalGroupMode
import com.osma.app.domain.model.LocalLibraryFilter
import com.osma.app.domain.model.Track
import com.osma.app.domain.model.TrackSortOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalLibraryFilterTest {

    @Test
    fun detectsLosslessAndStandardAudioFormats() {
        val (flacBadge, flacMime) = LocalLibraryFilter.detectAudioFormat(null, "album_01.FLAC")
        assertEquals("FLAC", flacBadge)
        assertEquals("audio/flac", flacMime)
        assertTrue(LocalLibraryFilter.isLosslessFormat(flacBadge))

        val (wavBadge, wavMime) = LocalLibraryFilter.detectAudioFormat("audio/x-wav", "master.wav")
        assertEquals("WAV", wavBadge)
        assertEquals("audio/wav", wavMime)
        assertTrue(LocalLibraryFilter.isLosslessFormat(wavBadge))

        val (opusBadge, opusMime) = LocalLibraryFilter.detectAudioFormat(null, "track.opus")
        assertEquals("OPUS", opusBadge)
        assertEquals("audio/ogg", opusMime)
        assertFalse(LocalLibraryFilter.isLosslessFormat(opusBadge))
    }

    @Test
    fun normalizesFolderPathsFromApi26AndApi29() {
        assertEquals("Music/FLAC", LocalLibraryFilter.normalizeFolderPath("Music/FLAC/"))
        assertEquals("Music/Rock", LocalLibraryFilter.normalizeFolderPath("/storage/emulated/0/Music/Rock"))
        assertEquals("Raíz", LocalLibraryFilter.normalizeFolderPath(""))
    }

    @Test
    fun blacklistAndWhitelistFilterSubfoldersProperly() {
        val items = listOf(
            sampleItem("1", "Music/FLAC", "FLAC", 210_000L),
            sampleItem("2", "Music/FLAC/Live", "FLAC", 180_000L),
            sampleItem("3", "Ringtones", "MP3", 25_000L),
            sampleItem("4", "Music/Pop", "MP3", 8_000L)
        )

        val blacklist = LocalFolderFilterConfig(
            mode = FolderFilterMode.BLACKLIST,
            blacklistFolders = setOf("Ringtones"),
            hideShortClips = true
        )
        assertEquals(
            listOf("device_1", "device_2"),
            LocalLibraryFilter.applyFolderFilter(items, blacklist).map { it.track.id }
        )

        val whitelist = LocalFolderFilterConfig(
            mode = FolderFilterMode.WHITELIST,
            whitelistFolders = setOf("Music/FLAC"),
            hideShortClips = true
        )
        assertEquals(
            listOf("device_1", "device_2"),
            LocalLibraryFilter.applyFolderFilter(items, whitelist).map { it.track.id }
        )

        val emptyWhitelist = whitelist.copy(whitelistFolders = emptySet())
        assertTrue(LocalLibraryFilter.applyFolderFilter(items, emptyWhitelist).isEmpty())
    }

    @Test
    fun groupsLosslessAndCountsFolders() {
        val items = listOf(
            sampleItem("1", "Music/FLAC", "FLAC", 200_000L),
            sampleItem("2", "Music/Pop", "MP3", 190_000L)
        )
        assertEquals(
            listOf("device_1"),
            LocalLibraryFilter.filterAndSort(items, "", LocalGroupMode.LOSSLESS, null, TrackSortOrder.ORIGINAL)
                .map { it.track.id }
        )
        val folders = LocalLibraryFilter.extractFolders(items)
        assertEquals("Music/FLAC", folders.first().folderPath)
        assertEquals(1, folders.first().losslessCount)
    }

    private fun sampleItem(id: String, folder: String, badge: String, durationMs: Long): LocalAudioItem =
        LocalAudioItem(
            track = Track(
                id = "device_$id",
                title = "Track $id",
                artists = listOf(EntityReference("Artist $id", null)),
                album = EntityReference("Album $id", null),
                durationSeconds = (durationMs / 1000L).toInt(),
                thumbnails = emptyList(),
                isExplicit = false
            ),
            contentUri = "content://media/external/audio/media/$id",
            folderPath = folder,
            folderName = LocalLibraryFilter.folderDisplayName(folder),
            mimeType = "audio/flac",
            formatBadge = badge,
            isLossless = LocalLibraryFilter.isLosslessFormat(badge),
            fileSizeBytes = 10_000_000L,
            durationMs = durationMs
        )
}
