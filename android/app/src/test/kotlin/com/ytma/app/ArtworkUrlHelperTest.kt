package com.ytma.app

import com.ytma.app.domain.model.ArtworkUrlHelper
import com.ytma.app.domain.model.ThumbnailImage
import org.junit.Assert.assertEquals
import org.junit.Test

class ArtworkUrlHelperTest {

    @Test
    fun upscalesGoogleUserContentSquareThumbnails() {
        val raw = "https://lh3.googleusercontent.com/cover=w60-h60-p-l90-rj"
        val result = ArtworkUrlHelper.resolveArtwork(
            thumbnails = listOf(ThumbnailImage(raw, 60, 60)),
            targetPx = 1080
        )
        assertEquals("https://lh3.googleusercontent.com/cover=w1080-h1080-p-l90-rj", result.primaryUrl)
        assertEquals(raw, result.fallbackUrl)
    }

    @Test
    fun stripsQueryParamsAndUpgradesYtimgToMaxresOrHq720() {
        val raw = "https://i.ytimg.com/vi/5NV6Rdv1a3I/hqdefault.jpg?sqp=-oaymwEK&rs=ABC"
        val large = ArtworkUrlHelper.resolveArtwork(
            thumbnails = listOf(ThumbnailImage(raw, 480, 360)),
            targetPx = 1080
        )
        assertEquals("https://i.ytimg.com/vi/5NV6Rdv1a3I/maxresdefault.jpg", large.primaryUrl)
        assertEquals("https://i.ytimg.com/vi/5NV6Rdv1a3I/hqdefault.jpg", large.fallbackUrl)

        val small = ArtworkUrlHelper.resolveArtwork(
            thumbnails = listOf(ThumbnailImage(raw, 480, 360)),
            targetPx = 240
        )
        assertEquals("https://i.ytimg.com/vi/5NV6Rdv1a3I/hq720.jpg", small.primaryUrl)
        assertEquals("https://i.ytimg.com/vi/5NV6Rdv1a3I/hqdefault.jpg", small.fallbackUrl)
    }

    @Test
    fun fallsBackToVideoIdHintWhenThumbnailsEmpty() {
        val result = ArtworkUrlHelper.resolveArtwork(
            thumbnails = emptyList(),
            targetPx = 240,
            videoIdHint = "abc123XYZ"
        )
        assertEquals("https://i.ytimg.com/vi/abc123XYZ/hq720.jpg", result.primaryUrl)
        assertEquals("https://i.ytimg.com/vi/abc123XYZ/hqdefault.jpg", result.fallbackUrl)
    }
}
