package com.osma.app.data.links

import com.osma.app.domain.model.ExternalMusicPlatform
import com.osma.app.domain.model.ImportedTrackEntry
import com.osma.app.domain.model.ParsedExternalLink
import com.osma.app.domain.model.PlaylistTransferCodec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Resuelve metadatos basicos de enlaces externos (Spotify, Apple Music, TikTok, Shazam)
 * sin API keys privadas ni scraping invasivo.
 */
object UniversalLinkResolver {

    private const val TIMEOUT_MS = 8_000
    private val OG_TITLE_REGEX = Regex(
        """<meta[^>]*property=["']og:title["'][^>]*content=["']([^"']+)["']""",
        RegexOption.IGNORE_CASE
    )
    private val HTML_TITLE_REGEX = Regex("""<title[^>]*>([^<]+)</title>""", RegexOption.IGNORE_CASE)

    suspend fun resolveTrackQuery(link: ParsedExternalLink): String? = withContext(Dispatchers.IO) {
        if (!link.url.startsWith("https://", ignoreCase = true)) return@withContext link.queryHint
        val encoded = URLEncoder.encode(link.url, Charsets.UTF_8.name())
        val resolved = when (link.platform) {
            ExternalMusicPlatform.SPOTIFY_TRACK -> {
                fetchText("https://open.spotify.com/oembed?url=$encoded")?.let(::parseOembedQuery)
            }
            ExternalMusicPlatform.TIKTOK -> {
                fetchText("https://www.tiktok.com/oembed?url=$encoded")?.let(::parseOembedQuery)
            }
            ExternalMusicPlatform.APPLE_MUSIC,
            ExternalMusicPlatform.SHAZAM -> {
                fetchText(link.url)?.let(::parseHtmlTitleQuery)
            }
            ExternalMusicPlatform.SPOTIFY_PLAYLIST -> null
        }
        resolved?.takeIf { it.isNotBlank() } ?: link.queryHint
    }

    suspend fun fetchPublicSpotifyPlaylist(playlistUrl: String): Pair<String?, List<ImportedTrackEntry>> =
        withContext(Dispatchers.IO) {
            val match = Regex("""playlist/([A-Za-z0-9]+)""", RegexOption.IGNORE_CASE).find(playlistUrl)
                ?: return@withContext null to emptyList()
            val playlistId = match.groupValues[1]
            val html = fetchText("https://open.spotify.com/embed/playlist/$playlistId")
                ?: return@withContext null to emptyList()
            PlaylistTransferCodec.parseSpotifyEmbedHtml(html)
        }

    private fun parseOembedQuery(rawJson: String): String? = runCatching {
        val obj = JSONObject(rawJson)
        val title = obj.optString("title").trim()
        val author = obj.optString("author_name").trim()
        listOf(title, author).filter { it.isNotBlank() }.joinToString(" ").takeIf { it.isNotBlank() }
    }.getOrNull()

    private fun parseHtmlTitleQuery(html: String): String? {
        val raw = OG_TITLE_REGEX.find(html)?.groupValues?.getOrNull(1)
            ?: HTML_TITLE_REGEX.find(html)?.groupValues?.getOrNull(1)
            ?: return null
        return raw
            .replace("&#39;", "'")
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace(Regex("""\s*[-|–]\s*(Apple Music|Shazam|Spotify).*$""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s+on Apple Music$""", RegexOption.IGNORE_CASE), "")
            .trim()
            .takeIf { it.isNotBlank() }
    }

    private fun fetchText(urlString: String): String? {
        var connection: HttpURLConnection? = null
        return runCatching {
            connection = (URL(urlString).openConnection() as HttpURLConnection).apply {
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "Mozilla/5.0 OSMA-Android")
            }
            val code = connection?.responseCode ?: return@runCatching null
            if (code !in 200..299) return@runCatching null
            connection?.inputStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
        }.getOrNull().also {
            connection?.disconnect()
        }
    }
}
