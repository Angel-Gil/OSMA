package com.osma.app.media

import com.osma.app.constants.PlaybackConstants
import com.osma.app.domain.model.StreamInfo
import java.util.concurrent.ConcurrentHashMap

/**
 * Mantiene el User-Agent exacto resuelto por `ytm-core` para cada URL de stream.
 */
class StreamHeaderRegistry {
    private val userAgentsByUrl = ConcurrentHashMap<String, String>()

    @Volatile
    private var lastGoogleVideoUserAgent: String? = null

    fun register(streamInfo: StreamInfo) {
        if (userAgentsByUrl.size >= PlaybackConstants.STREAM_REGISTRY_MAX_ENTRIES) {
            userAgentsByUrl.clear()
        }
        userAgentsByUrl[streamInfo.url] = streamInfo.userAgent
        if (streamInfo.url.contains("googlevideo.com", ignoreCase = true)) {
            lastGoogleVideoUserAgent = streamInfo.userAgent
        }
    }

    fun userAgentFor(url: String): String? {
        userAgentsByUrl[url]?.let { return it }
        return if (url.contains("googlevideo.com", ignoreCase = true)) {
            lastGoogleVideoUserAgent
        } else {
            null
        }
    }

    fun clear() {
        userAgentsByUrl.clear()
        lastGoogleVideoUserAgent = null
    }
}
