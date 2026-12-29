package com.osma.app.domain.model

import java.net.URI
import java.net.URLDecoder

enum class ExternalMusicPlatform {
    SPOTIFY_TRACK,
    SPOTIFY_PLAYLIST,
    APPLE_MUSIC,
    TIKTOK,
    SHAZAM
}

data class ParsedExternalLink(
    val platform: ExternalMusicPlatform,
    val url: String,
    val resourceId: String? = null,
    val queryHint: String? = null
)

sealed interface AppIncomingAction {
    data class PlayDeepLink(val link: SharedTrackLink) : AppIncomingAction
    data class ResolveExternalLink(val link: ParsedExternalLink) : AppIncomingAction
    data class OpenShortcut(val target: String) : AppIncomingAction
}

/**
 * Detecta enlaces externos de Spotify, Apple Music, TikTok y Shazam (incluso dentro de mensajes).
 * Usa `java.net.URI` para poder probarse en JVM unit tests sin Robolectric.
 */
object UniversalLinkParser {
    private val URL_REGEX = Regex("""https?://[^\s<>"']+""", RegexOption.IGNORE_CASE)
    private val SPOTIFY_TRACK_REGEX = Regex("""^/(?:intl-[a-z]{2}(?:-[a-z]{2})?/)?track/([A-Za-z0-9]+)""", RegexOption.IGNORE_CASE)
    private val SPOTIFY_PLAYLIST_REGEX = Regex("""^/(?:intl-[a-z]{2}(?:-[a-z]{2})?/)?playlist/([A-Za-z0-9]+)""", RegexOption.IGNORE_CASE)

    fun extractFirstUrl(rawText: String?): String? {
        if (rawText.isNullOrBlank()) return null
        return URL_REGEX.find(rawText)?.value?.trimEnd('.', ',', ';', ')', ']')
    }

    fun parseExternal(rawText: String?): ParsedExternalLink? {
        val urlString = extractFirstUrl(rawText) ?: return null
        val uri = runCatching { URI(urlString) }.getOrNull() ?: return null
        val host = uri.host?.lowercase()?.removePrefix("www.") ?: return null
        val path = uri.path.orEmpty()

        return when {
            host == "open.spotify.com" -> {
                SPOTIFY_TRACK_REGEX.find(path)?.let { match ->
                    return ParsedExternalLink(
                        platform = ExternalMusicPlatform.SPOTIFY_TRACK,
                        url = urlString,
                        resourceId = match.groupValues[1]
                    )
                }
                SPOTIFY_PLAYLIST_REGEX.find(path)?.let { match ->
                    return ParsedExternalLink(
                        platform = ExternalMusicPlatform.SPOTIFY_PLAYLIST,
                        url = urlString,
                        resourceId = match.groupValues[1]
                    )
                }
                null
            }
            host == "spotify.link" -> ParsedExternalLink(
                platform = ExternalMusicPlatform.SPOTIFY_TRACK,
                url = urlString
            )
            host == "music.apple.com" -> {
                val slug = path.split('/').filter { it.isNotBlank() && it != "album" && it != "song" && it != "playlist" }
                    .firstOrNull { !it.all(Char::isDigit) && it.length > 2 }
                    ?.replace('-', ' ')
                    ?.let { runCatching { URLDecoder.decode(it, Charsets.UTF_8.name()) }.getOrDefault(it) }
                ParsedExternalLink(
                    platform = ExternalMusicPlatform.APPLE_MUSIC,
                    url = urlString,
                    queryHint = slug
                )
            }
            host == "tiktok.com" || host == "vm.tiktok.com" || host == "vt.tiktok.com" || host == "m.tiktok.com" ->
                ParsedExternalLink(
                    platform = ExternalMusicPlatform.TIKTOK,
                    url = urlString
                )
            host == "shazam.com" -> {
                val hint = path.substringAfterLast('/').replace('-', ' ')
                    .takeIf { it.isNotBlank() && !it.all(Char::isDigit) }
                    ?.let { runCatching { URLDecoder.decode(it, Charsets.UTF_8.name()) }.getOrDefault(it) }
                ParsedExternalLink(
                    platform = ExternalMusicPlatform.SHAZAM,
                    url = urlString,
                    queryHint = hint
                )
            }
            else -> null
        }
    }
}
