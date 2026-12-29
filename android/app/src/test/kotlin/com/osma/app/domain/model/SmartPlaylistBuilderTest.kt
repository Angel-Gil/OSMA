package com.osma.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SmartPlaylistBuilderTest {

    @Test
    fun resolvesSmartPlaylistKindFromBrowseId() {
        assertEquals(SmartPlaylistKind.MOST_PLAYED, SmartPlaylistKind.fromBrowseId("smart:most_played"))
        assertEquals(SmartPlaylistKind.RECENT_DOWNLOADS, SmartPlaylistKind.fromBrowseId("smart:recent_downloads"))
        assertEquals(SmartPlaylistKind.NOT_PLAYED_30_DAYS, SmartPlaylistKind.fromBrowseId("smart:not_played_30d"))
        assertNull(SmartPlaylistKind.fromBrowseId("local:abc"))
        assertNull(SmartPlaylistKind.fromBrowseId("smart:unknown"))
    }

    @Test
    fun buildsMostPlayedFromRecapOrFallsBackToHistoryFrequency() {
        val t1 = sampleTrack("1", "Uno")
        val t2 = sampleTrack("2", "Dos")
        val t3 = sampleTrack("3", "Tres")

        val recap = RecapSummary(
            totalPlays = 9,
            totalMinutes = 25,
            topTracks = listOf(
                RecapTrackStat(t1, playCount = 2, totalSeconds = 300),
                RecapTrackStat(t3, playCount = 6, totalSeconds = 900),
                RecapTrackStat(t2, playCount = 1, totalSeconds = 180)
            )
        )
        assertEquals(listOf("3", "1", "2"), SmartPlaylistBuilder.buildMostPlayed(recap, emptyList()).map { it.id })

        val historyFallback = listOf(t1, t2, t2, t3, t2, t1)
        assertEquals(
            listOf("2", "1", "3"),
            SmartPlaylistBuilder.buildMostPlayed(RecapSummary(), historyFallback).map { it.id }
        )
    }

    @Test
    fun buildsRecentDownloadsSortedDescAndDeduplicated() {
        val t1 = sampleTrack("1", "Vieja")
        val t2 = sampleTrack("2", "Nueva")
        val t3 = sampleTrack("3", "Media")
        val downloads = listOf(
            DownloadedTrack(t1, AudioQuality.HIGH, "u1", false, 100L, downloadedAtMs = 1_000L),
            DownloadedTrack(t2, AudioQuality.HIGH, "u2", false, 100L, downloadedAtMs = 3_000L),
            DownloadedTrack(t3, AudioQuality.HIGH, "u3", false, 100L, downloadedAtMs = 2_000L),
            DownloadedTrack(t2, AudioQuality.HIGH, "u4", false, 100L, downloadedAtMs = 2_500L)
        )
        assertEquals(listOf("2", "3", "1"), SmartPlaylistBuilder.buildRecentDownloads(downloads).map { it.id })
    }

    @Test
    fun buildsForgotten30DaysExcludingRecentPlays() {
        val t1 = sampleTrack("1", "Reciente")
        val t2 = sampleTrack("2", "Favorita olvidada")
        val t3 = sampleTrack("3", "En playlist olvidada")
        val t4 = sampleTrack("4", "Descarga olvidada")
        val recentRecap = RecapSummary(topTracks = listOf(RecapTrackStat(t1, playCount = 3, totalSeconds = 400)))
        val playlists = listOf(LocalPlaylist("pl1", "Mix", listOf(t1, t3, t2), 0L))
        val downloads = listOf(DownloadedTrack(t4, AudioQuality.HIGH, "u4", false, 100L, downloadedAtMs = 1_000L))

        val forgotten = SmartPlaylistBuilder.buildForgotten30Days(
            likedTracks = listOf(t1, t2),
            localPlaylists = playlists,
            downloadedTracks = downloads,
            recent30DayRecap = recentRecap
        )
        assertEquals(listOf("2", "3", "4"), forgotten.map { it.id })
    }

    private fun sampleTrack(id: String, title: String): Track = Track(
        id = id,
        title = title,
        artists = listOf(EntityReference("Artista", null)),
        album = null,
        durationSeconds = 180,
        thumbnails = emptyList(),
        isExplicit = false
    )
}
