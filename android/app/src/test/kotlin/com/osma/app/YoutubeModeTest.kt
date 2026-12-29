package com.osma.app

import com.osma.app.domain.model.SecretYoutubeGate
import com.osma.app.domain.model.VideoCodecPreference
import com.osma.app.domain.model.VideoQuality
import com.osma.app.domain.model.VideoSubtitleCue
import com.osma.app.domain.model.YoutubeLocalTasteEngine
import com.osma.app.domain.model.YoutubeVideo
import com.osma.app.domain.model.YoutubeWatchRecord
import com.osma.app.domain.model.findActiveSubtitleText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class YoutubeModeTest {

    @Test
    fun secretYoutubeGateRequiresExactCode2024() {
        assertEquals(7, SecretYoutubeGate.REQUIRED_TAPS)
        assertTrue(SecretYoutubeGate.isValidCode("2024"))
        assertTrue(SecretYoutubeGate.isValidCode(" 2024 "))
        assertFalse(SecretYoutubeGate.isValidCode("2023"))
        assertFalse(SecretYoutubeGate.isValidCode(""))
    }

    @Test
    fun videoQualityParsingAndDefaults() {
        assertEquals(VideoQuality.P720, VideoQuality.fromKey(null))
        assertEquals(VideoQuality.P1080, VideoQuality.fromKey("1080p"))
        assertEquals(VideoQuality.AUTO, VideoQuality.fromKey("auto"))
        assertEquals(0, VideoQuality.AUTO.maxHeight)
        assertEquals(360, VideoQuality.P360.maxHeight)
    }

    @Test
    fun youtubeVideoConvertsToTrackPreservingMetadataAndFallbackThumb() {
        val video = sampleVideo("dQw4w9WgXcQ", "Video Demo", "Canal Test")
        val track = video.toTrack()
        assertEquals("dQw4w9WgXcQ", track.id)
        assertEquals("Video Demo", track.title)
        assertEquals("Canal Test", track.artistDisplay)
        assertEquals(212, track.durationSeconds)
        assertTrue(track.thumbnails.isNotEmpty())
        assertTrue(video.metaLine.contains("Canal Test"))
    }

    @Test
    fun watchRecordResumeAndCompletionBoundaries() {
        val video = sampleVideo("vid_1", "Demo", "Channel")
        val tooEarly = YoutubeWatchRecord(video, positionMs = 5_000L, durationMs = 100_000L, watchedAtMs = 1L)
        assertFalse(tooEarly.canResume)
        assertFalse(tooEarly.isCompleted)

        val midway = YoutubeWatchRecord(video, positionMs = 45_000L, durationMs = 100_000L, watchedAtMs = 2L)
        assertTrue(midway.canResume)
        assertFalse(midway.isCompleted)

        val completed = YoutubeWatchRecord(video, positionMs = 93_000L, durationMs = 100_000L, watchedAtMs = 3L)
        assertTrue(completed.isCompleted)
        assertFalse(completed.canResume)
    }

    @Test
    fun localTasteEngineFiltersCompletedCapsChannelAndBoostsFollowed() {
        val done = sampleVideo("done_1", "Visto", "Spammer")
        val feed = listOf(
            done,
            sampleVideo("f1", "Spam 1", "Spammer"),
            sampleVideo("f2", "Spam 2", "Spammer"),
            sampleVideo("f3", "Spam 3", "Spammer"),
            sampleVideo("f4", "Fav", "Followed"),
            sampleVideo("f5", "Fresh", "Other")
        )
        val related = listOf(
            sampleVideo("r1", "Rel 1", "Followed"),
            sampleVideo("r2", "Rel 2", "Another")
        )
        val ranked = YoutubeLocalTasteEngine.diversifyAndRank(
            primaryFeed = feed,
            relatedFromHistory = related,
            searchCandidates = emptyList(),
            watchedHistory = listOf(YoutubeWatchRecord(done, 95_000L, 100_000L, 10L)),
            followedChannelNames = setOf("Followed"),
            maxPerChannel = 2
        )

        assertFalse(ranked.any { it.id == "done_1" })
        assertTrue(ranked.count { it.channelName == "Spammer" } <= 2)
        assertEquals("r1", ranked.first().id)
        assertTrue(ranked.any { it.id == "f4" })
        assertTrue(ranked.any { it.id == "f5" })
    }

    @Test
    fun videoCodecAndSubtitleCueLookupWork() {
        assertEquals(VideoCodecPreference.AUTO, VideoCodecPreference.fromKey(null))
        assertEquals(VideoCodecPreference.AV1, VideoCodecPreference.fromKey("av1"))
        assertEquals(VideoCodecPreference.VP9, VideoCodecPreference.fromKey("vp9"))
        assertEquals(VideoCodecPreference.AVC, VideoCodecPreference.fromKey("avc"))

        val cues = listOf(
            VideoSubtitleCue(1_000L, 3_000L, "Primera"),
            VideoSubtitleCue(4_000L, 6_500L, "Segunda"),
            VideoSubtitleCue(8_000L, 10_000L, "Tercera")
        )
        assertNull(findActiveSubtitleText(cues, 500L))
        assertEquals("Primera", findActiveSubtitleText(cues, 2_000L))
        assertNull(findActiveSubtitleText(cues, 3_500L))
        assertEquals("Segunda", findActiveSubtitleText(cues, 6_500L))
        assertEquals("Tercera", findActiveSubtitleText(cues, 8_100L))
    }

    private fun sampleVideo(id: String, title: String, channel: String): YoutubeVideo = YoutubeVideo(
        id = id,
        title = title,
        channelName = channel,
        channelId = "UC123",
        viewsText = "1 M",
        publishedText = "hace 1 día",
        durationSeconds = 212,
        durationText = "3:32",
        thumbnails = emptyList()
    )
}
