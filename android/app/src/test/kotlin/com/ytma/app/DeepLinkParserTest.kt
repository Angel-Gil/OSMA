package com.ytma.app

import com.ytma.app.domain.model.DeepLinkParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DeepLinkParserTest {

    @Test
    fun parsesYtmaDeepLinkWithHints() {
        val parsed = DeepLinkParser.parse("ytma://track/abc123XYZ_9?t=Mi%20Canci%C3%B3n&a=Artista%20Demo")
        assertEquals("abc123XYZ_9", parsed?.videoId)
        assertEquals("Mi Canción", parsed?.titleHint)
        assertEquals("Artista Demo", parsed?.artistHint)
    }

    @Test
    fun parsesYoutubeMusicAndShortUrls() {
        assertEquals("dQw4w9WgXcQ", DeepLinkParser.parse("https://angel-gil.github.io/YTMA/?v=dQw4w9WgXcQ")?.videoId)
        assertEquals("dQw4w9WgXcQ", DeepLinkParser.parse("https://angel-gil.github.io/YTMA/open?v=dQw4w9WgXcQ")?.videoId)
        assertEquals("dQw4w9WgXcQ", DeepLinkParser.parse("https://music.youtube.com/watch?v=dQw4w9WgXcQ&list=RD")?.videoId)
        assertEquals("dQw4w9WgXcQ", DeepLinkParser.parse("https://www.youtube.com/watch?v=dQw4w9WgXcQ")?.videoId)
        assertEquals("dQw4w9WgXcQ", DeepLinkParser.parse("https://youtu.be/dQw4w9WgXcQ?si=123")?.videoId)
    }

    @Test
    fun rejectsInvalidUrls() {
        assertNull(DeepLinkParser.parse(null))
        assertNull(DeepLinkParser.parse("https://example.com/watch?v=dQw4w9WgXcQ"))
        assertNull(DeepLinkParser.parse("ytma://track/x"))
    }
}
