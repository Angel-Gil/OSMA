package com.osma.app

import com.osma.app.media.GooglevideoUrlHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GooglevideoUrlHelperTest {

    @Test
    fun detectsOnlyProgressiveGooglevideoUrls() {
        assertTrue(
            GooglevideoUrlHelper.isProgressiveGooglevideoUrl(
                "https://rr1---sn-abc.googlevideo.com/videoplayback?itag=251&clen=4000000"
            )
        )
        assertFalse(
            GooglevideoUrlHelper.isProgressiveGooglevideoUrl(
                "https://manifest.googlevideo.com/api/manifest/hls_playlist/itag/234/file/index.m3u8"
            )
        )
        assertFalse(
            GooglevideoUrlHelper.isProgressiveGooglevideoUrl(
                "https://rr1---sn-abc.googlevideo.com/videoplayback?itag=251&range=0-100"
            )
        )
        assertFalse(
            GooglevideoUrlHelper.isProgressiveGooglevideoUrl(
                "https://example.com/audio.mp3"
            )
        )
    }

    @Test
    fun appendsRangeQueryProperly() {
        assertEquals(
            "https://rr1.googlevideo.com/videoplayback?range=0-262143",
            GooglevideoUrlHelper.appendRangeQuery("https://rr1.googlevideo.com/videoplayback", 0, 262143)
        )
        assertEquals(
            "https://rr1.googlevideo.com/videoplayback?itag=140&range=262144-786431#part",
            GooglevideoUrlHelper.appendRangeQuery(
                "https://rr1.googlevideo.com/videoplayback?itag=140#part",
                262144,
                786431
            )
        )
    }

    @Test
    fun parsesContentLengthAndRewritesSecondaryClusterHost() {
        val url = "https://rr1---sn-node1.googlevideo.com/videoplayback?clen=5242880&mn=sn-node1,sn-node2&fvip=3"
        assertEquals(5242880L, GooglevideoUrlHelper.parseClen(url))
        assertEquals(
            "https://rr3---sn-node2.googlevideo.com/videoplayback?clen=5242880&mn=sn-node1,sn-node2&fvip=3",
            GooglevideoUrlHelper.buildSecondaryClusterUrl(url)
        )
        assertNull(
            GooglevideoUrlHelper.buildSecondaryClusterUrl(
                "https://rr3---sn-node2.googlevideo.com/videoplayback?mn=sn-node1,sn-node2"
            )
        )
    }
}
