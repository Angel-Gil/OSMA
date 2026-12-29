package com.osma.app

import com.osma.app.data.playback.WeeklyBackupManager
import com.osma.app.domain.model.EntityReference
import com.osma.app.domain.model.ExternalMusicPlatform
import com.osma.app.domain.model.ImportedTrackEntry
import com.osma.app.domain.model.PlaylistTransferCodec
import com.osma.app.domain.model.Track
import com.osma.app.domain.model.UniversalLinkParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Fase4TransferAndLinksTest {

    @Test
    fun parsesExternalMusicLinksFromUrlsAndShareMessages() {
        val spTrack = UniversalLinkParser.parseExternal("Mira esto https://open.spotify.com/intl-es/track/4uLU6hMCjMI75M1A2tKUQC?si=123")
        assertNotNull(spTrack)
        assertEquals(ExternalMusicPlatform.SPOTIFY_TRACK, spTrack?.platform)
        assertEquals("4uLU6hMCjMI75M1A2tKUQC", spTrack?.resourceId)

        val spPlaylist = UniversalLinkParser.parseExternal("https://open.spotify.com/playlist/37i9dQZF1DXcBWIGoYBM5M")
        assertEquals(ExternalMusicPlatform.SPOTIFY_PLAYLIST, spPlaylist?.platform)
        assertEquals("37i9dQZF1DXcBWIGoYBM5M", spPlaylist?.resourceId)

        val apple = UniversalLinkParser.parseExternal("https://music.apple.com/us/album/nights-like-this/123456")
        assertEquals(ExternalMusicPlatform.APPLE_MUSIC, apple?.platform)

        val tiktok = UniversalLinkParser.parseExternal("https://vm.tiktok.com/ZM1234567/")
        assertEquals(ExternalMusicPlatform.TIKTOK, tiktok?.platform)

        val shazam = UniversalLinkParser.parseExternal("https://www.shazam.com/track/999/blinding-lights")
        assertEquals(ExternalMusicPlatform.SHAZAM, shazam?.platform)
    }

    @Test
    fun roundTripsM3uAndCsvPlaylistsWithQuotes() {
        val tracks = listOf(
            Track(
                id = "abc1234567",
                title = "Hello, \"World\"",
                artists = listOf(EntityReference("Artist, One", null)),
                album = EntityReference("Album One", null),
                durationSeconds = 200,
                thumbnails = emptyList(),
                isExplicit = false
            )
        )
        val m3u = PlaylistTransferCodec.exportM3u("Mi Lista", tracks)
        val (title, m3uEntries) = PlaylistTransferCodec.parseM3u(m3u)
        assertEquals("Mi Lista", title)
        assertEquals(1, m3uEntries.size)
        assertEquals("Hello, \"World\"", m3uEntries[0].title)
        assertEquals(200, m3uEntries[0].durationSeconds)

        val csv = PlaylistTransferCodec.exportCsv(tracks)
        val csvEntries = PlaylistTransferCodec.parseCsv(csv)
        assertEquals(1, csvEntries.size)
        assertEquals("Hello, \"World\"", csvEntries[0].title)
        assertEquals("Artist, One", csvEntries[0].artist)
        assertEquals(200, csvEntries[0].durationSeconds)
    }

    @Test
    fun parsesSpotifyEmbedHtmlAndScoresMatches() {
        val html = """
            <html><head><script id="__NEXT_DATA__" type="application/json">
            {"props":{"pageProps":{"state":{"data":{"entity":{"name":"Favoritas","trackList":[
              {"title":"Midnight City","subtitle":"M83","duration":243000}
            ]}}}}}}</script></head></html>
        """.trimIndent()
        val (name, entries) = PlaylistTransferCodec.parseSpotifyEmbedHtml(html)
        assertEquals("Favoritas", name)
        assertEquals(1, entries.size)
        assertEquals(243, entries[0].durationSeconds)

        val exact = Track("id1", "Midnight City", listOf(EntityReference("M83", null)), null, 244, emptyList(), false)
        val wrong = Track("id2", "Completely Different", listOf(EntityReference("Other", null)), null, 120, emptyList(), false)
        assertFalse(PlaylistTransferCodec.isDoubtfulScore(PlaylistTransferCodec.scoreTrackMatch(entries[0], exact)))
        assertTrue(PlaylistTransferCodec.isDoubtfulScore(PlaylistTransferCodec.scoreTrackMatch(entries[0], wrong)))
    }

    @Test
    fun detectsWeeklyBackupDue() {
        assertTrue(WeeklyBackupManager.isBackupDue(0L, 100_000L))
        val now = 10L * WeeklyBackupManager.WEEK_INTERVAL_MS
        assertFalse(WeeklyBackupManager.isBackupDue(now - 1000L, now))
        assertTrue(WeeklyBackupManager.isBackupDue(now - WeeklyBackupManager.WEEK_INTERVAL_MS, now))
    }
}
