package com.ytma.app

import com.ytma.app.data.cast.DlnaProtocolParser
import com.ytma.app.data.scrobble.ListenBrainzProtocol
import com.ytma.app.domain.model.AudioQualityFormatter
import com.ytma.app.domain.model.EntityReference
import com.ytma.app.domain.model.LocalAudioItem
import com.ytma.app.domain.model.QueueOrderHelper
import com.ytma.app.domain.model.RepeatModeState
import com.ytma.app.domain.model.StreamInfo
import com.ytma.app.domain.model.StreamSourceType
import com.ytma.app.domain.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Fase5CastScrobbleAndQualityTest {

    private fun sampleStream(
        mimeType: String = "audio/webm; codecs=opus",
        itag: Int = 251,
        bitrateBps: Long? = null,
        isHls: Boolean = false,
        contentLength: Long? = null,
        durationMs: Long = 180_000L,
        sourceType: StreamSourceType = StreamSourceType.VISION_OS_PROGRESSIVE
    ) = StreamInfo(
        videoId = "abc123",
        url = "https://example.com/audio",
        userAgent = "YTMA",
        isHls = isHls,
        sourceType = sourceType,
        mimeType = mimeType,
        itag = itag,
        bitrateBps = bitrateBps,
        contentLength = contentLength,
        durationMs = durationMs,
        loudnessDb = null
    )

    @Test
    fun `AudioQualityFormatter formats opus aac hls and flac badges`() {
        val opusDirect = sampleStream(bitrateBps = 134_200L)
        assertEquals("Opus · 134 kbps", AudioQualityFormatter.formatCompactBadge(opusDirect))

        val opusFallback = sampleStream(itag = 251, bitrateBps = null)
        assertEquals("Opus · 130 kbps", AudioQualityFormatter.formatCompactBadge(opusFallback))

        val aacHls = sampleStream(mimeType = "application/x-mpegURL", itag = 234, isHls = true, bitrateBps = null)
        assertEquals("AAC HLS · 130 kbps", AudioQualityFormatter.formatCompactBadge(aacHls))

        val aacHigh = sampleStream(mimeType = "audio/mp4; codecs=mp4a.40.2", itag = 141, bitrateBps = null)
        assertEquals("AAC · 256 kbps", AudioQualityFormatter.formatCompactBadge(aacHigh))

        val derivedMp3 = sampleStream(
            mimeType = "audio/mpeg",
            itag = 0,
            bitrateBps = null,
            contentLength = 4_000_000L,
            durationMs = 100_000L
        )
        assertEquals("MP3 · 320 kbps", AudioQualityFormatter.formatCompactBadge(derivedMp3))

        val flacTrack = Track(
            id = "device_9",
            title = "Lossless Song",
            artists = listOf(EntityReference("Artist", null)),
            album = null,
            durationSeconds = 200,
            thumbnails = emptyList(),
            isExplicit = false
        )
        val localFlac = LocalAudioItem(
            track = flacTrack,
            contentUri = "content://media/external/audio/media/9",
            folderPath = "Music/FLAC",
            folderName = "FLAC",
            mimeType = "audio/flac",
            formatBadge = "FLAC",
            isLossless = true,
            fileSizeBytes = 25_000_000L,
            durationMs = 200_000L,
            displayName = "lossless.flac"
        )
        assertEquals("FLAC · Sin pérdida", AudioQualityFormatter.formatCompactBadge(null, localFlac))
    }

    @Test
    fun `DlnaProtocolParser validates private RFC1918 hosts only`() {
        assertTrue(DlnaProtocolParser.isPrivateLanHost("192.168.1.50"))
        assertTrue(DlnaProtocolParser.isPrivateLanHost("10.0.0.8"))
        assertTrue(DlnaProtocolParser.isPrivateLanHost("172.16.4.2"))
        assertTrue(DlnaProtocolParser.isPrivateLanHost("172.31.255.254"))

        assertFalse(DlnaProtocolParser.isPrivateLanHost("8.8.8.8"))
        assertFalse(DlnaProtocolParser.isPrivateLanHost("127.0.0.1"))
        assertFalse(DlnaProtocolParser.isPrivateLanHost("172.32.0.1"))
        assertFalse(DlnaProtocolParser.isPrivateLanHost("172.15.0.1"))
        assertFalse(DlnaProtocolParser.isPrivateLanHost(""))
    }

    @Test
    fun `DlnaProtocolParser parses SSDP location XML description and escapes SOAP`() {
        val packet = "HTTP/1.1 200 OK\r\nST: urn:schemas-upnp-org:device:MediaRenderer:1\r\nLocation: http://192.168.1.22:49152/rootDesc.xml\r\n\r\n"
        val location = DlnaProtocolParser.extractSsdpLocation(packet)
        assertEquals("http://192.168.1.22:49152/rootDesc.xml", location)

        val xml = """
            <root><device>
              <friendlyName>Sala TV</friendlyName>
              <serviceList>
                <service>
                  <serviceType>urn:schemas-upnp-org:service:AVTransport:1</serviceType>
                  <controlURL>upnp/control/AVTransport1</controlURL>
                </service>
              </serviceList>
            </device></root>
        """.trimIndent()
        val device = DlnaProtocolParser.parseDeviceDescription(location!!, xml)
        assertNotNull(device)
        assertEquals("Sala TV", device!!.friendlyName)
        assertEquals("192.168.1.22", device.host)
        assertEquals(49152, device.port)
        assertEquals("/upnp/control/AVTransport1", device.controlPath)

        val soap = DlnaProtocolParser.buildSetAvTransportSoap(
            mediaUrl = "https://example.com/a?x=1&y=2",
            title = "Rock & <Roll>",
            artist = "AC/DC"
        )
        assertTrue(soap.contains("x=1&amp;y=2"))
        assertFalse(soap.contains("<Roll>"))
    }

    @Test
    fun `ListenBrainzProtocol enforces scrobble thresholds and builds JSON`() {
        assertFalse(ListenBrainzProtocol.shouldScrobble(playedMs = 20_000L, durationMs = 25_000L))
        assertFalse(ListenBrainzProtocol.shouldScrobble(playedMs = 89_000L, durationMs = 180_000L))
        assertTrue(ListenBrainzProtocol.shouldScrobble(playedMs = 90_000L, durationMs = 180_000L))
        assertFalse(ListenBrainzProtocol.shouldScrobble(playedMs = 239_000L, durationMs = 600_000L))
        assertTrue(ListenBrainzProtocol.shouldScrobble(playedMs = 240_000L, durationMs = 600_000L))

        val payload = ListenBrainzProtocol.buildPayloadJson(
            listenType = "single",
            artist = "A \"B\"",
            title = "Track\n1",
            album = "Album",
            listenedAtEpochSec = 1_700_000_000L
        )
        assertTrue(payload.contains("\"listen_type\":\"single\""))
        assertTrue(payload.contains("\"listened_at\":1700000000"))
        assertTrue(payload.contains("\"artist_name\":\"A \\\"B\\\"\""))
        assertTrue(payload.contains("\"track_name\":\"Track\\n1\""))
        assertTrue(payload.contains("\"release_name\":\"Album\""))

        assertEquals(
            "angel_gil",
            ListenBrainzProtocol.parseValidateTokenUsername("""{"valid": true, "user_name": "angel_gil"}""")
        )
        assertNull(ListenBrainzProtocol.parseValidateTokenUsername("""{"valid": false}"""))
    }

    @Test
    fun `QueueOrderHelper preserves history prefix restores order and steps sequentially`() {
        val tracks = (1..8).map { idx ->
            Track(
                id = "t$idx",
                title = "Song $idx",
                artists = listOf(EntityReference("Artist", null)),
                album = null,
                durationSeconds = 180,
                thumbnails = emptyList(),
                isExplicit = false
            )
        }
        val shuffled = QueueOrderHelper.shuffleUpcoming(tracks, currentIndex = 2)
        assertEquals(tracks.take(3).map { it.id }, shuffled.take(3).map { it.id })
        assertEquals(tracks.map { it.id }.toSet(), shuffled.map { it.id }.toSet())

        val (restored, restoredIndex) = QueueOrderHelper.restoreOriginalOrder(tracks, currentTrackId = "t5")
        assertEquals(tracks.map { it.id }, restored.map { it.id })
        assertEquals(4, restoredIndex)

        assertEquals(3, QueueOrderHelper.computeSequentialNextIndex(8, 2, RepeatModeState.OFF))
        assertNull(QueueOrderHelper.computeSequentialNextIndex(8, 7, RepeatModeState.OFF))
        assertEquals(0, QueueOrderHelper.computeSequentialNextIndex(8, 7, RepeatModeState.ALL))
    }
}
