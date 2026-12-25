package com.ytma.app.domain.model

import java.net.URI
import java.net.URLDecoder

data class SharedTrackLink(
    val videoId: String,
    val titleHint: String? = null,
    val artistHint: String? = null
)

/**
 * Parsea enlaces compartidos de YTMA (`ytma://track/...`) y YouTube / YouTube Music.
 * Usa `java.net.URI` para poder probarse en JVM unit tests sin Robolectric.
 */
object DeepLinkParser {
    private val VIDEO_ID_REGEX = Regex("^[A-Za-z0-9_-]{6,20}$")

    fun parse(rawUri: String?): SharedTrackLink? {
        if (rawUri.isNullOrBlank()) return null
        val uri = runCatching { URI(rawUri.trim()) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase().orEmpty()
        val host = uri.host?.lowercase().orEmpty()
        val path = uri.path.orEmpty()
        val params = parseQueryParams(uri.rawQuery)

        return when {
            scheme == "ytma" && host == "track" -> {
                val id = path.trim('/').substringBefore('/')
                if (VIDEO_ID_REGEX.matches(id)) {
                    SharedTrackLink(
                        videoId = id,
                        titleHint = params["t"]?.takeIf { it.isNotBlank() },
                        artistHint = params["a"]?.takeIf { it.isNotBlank() }
                    )
                } else {
                    null
                }
            }
            (scheme == "https" || scheme == "http") &&
                host == "angel-gil.github.io" &&
                (path.lowercase() == "/ytma" || path.lowercase().startsWith("/ytma/")) -> {
                val id = params["v"] ?: return null
                if (VIDEO_ID_REGEX.matches(id)) SharedTrackLink(videoId = id) else null
            }
            (scheme == "https" || scheme == "http") && (host == "youtu.be" || host == "www.youtu.be") -> {
                val id = path.trim('/').substringBefore('/')
                if (VIDEO_ID_REGEX.matches(id)) SharedTrackLink(videoId = id) else null
            }
            (scheme == "https" || scheme == "http") &&
                (host == "music.youtube.com" || host == "www.youtube.com" || host == "youtube.com" || host == "m.youtube.com") -> {
                val id = params["v"] ?: return null
                if (VIDEO_ID_REGEX.matches(id)) SharedTrackLink(videoId = id) else null
            }
            else -> null
        }
    }

    fun buildYoutubeMusicUrl(trackId: String): String =
        "https://music.youtube.com/watch?v=$trackId"

    fun buildYtmaDeepLink(track: Track): String =
        "https://angel-gil.github.io/YTMA/?v=${track.id}"

    private fun parseQueryParams(rawQuery: String?): Map<String, String> {
        if (rawQuery.isNullOrBlank()) return emptyMap()
        val result = LinkedHashMap<String, String>()
        for (pair in rawQuery.split('&')) {
            val idx = pair.indexOf('=')
            if (idx <= 0) continue
            val key = decode(pair.substring(0, idx))
            val value = decode(pair.substring(idx + 1))
            if (key.isNotEmpty()) result[key] = value
        }
        return result
    }

    private fun decode(raw: String): String =
        runCatching { URLDecoder.decode(raw, Charsets.UTF_8.name()) }.getOrDefault(raw)
}
