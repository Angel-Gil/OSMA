package com.osma.app.data.lyrics

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.LinkedHashMap

/**
 * Traduce letras bajo demanda usando el endpoint publico de Google Translate (gtx)
 * con cache LRU en memoria para evitar peticiones repetidas.
 */
object LyricsTranslator {

    private const val MAX_CACHE_ENTRIES = 30
    private const val MAX_BATCH_LINES = 20
    private const val MAX_BATCH_CHARS = 2400
    private const val TIMEOUT_MS = 10_000

    private val cache = object : LinkedHashMap<String, List<String>>(MAX_CACHE_ENTRIES, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<String>>?): Boolean =
            size > MAX_CACHE_ENTRIES
    }

    suspend fun translateLines(
        cacheId: String,
        lines: List<String>,
        targetLang: String
    ): List<String> = withContext(Dispatchers.IO) {
        if (lines.isEmpty()) return@withContext emptyList()
        val key = "$cacheId|$targetLang"
        synchronized(cache) {
            cache[key]?.takeIf { it.size == lines.size }?.let { return@withContext it }
        }

        val translated = mutableListOf<String>()
        var cursor = 0
        while (cursor < lines.size) {
            var end = cursor
            var chars = 0
            while (end < lines.size && (end - cursor) < MAX_BATCH_LINES) {
                val nextLen = lines[end].length + 1
                if (end > cursor && chars + nextLen > MAX_BATCH_CHARS) break
                chars += nextLen
                end += 1
            }
            val batch = lines.subList(cursor, end)
            val batchResult = translateBatch(batch, targetLang)
            translated.addAll(batchResult)
            cursor = end
        }

        synchronized(cache) {
            cache[key] = translated
        }
        translated
    }

    private fun translateBatch(batch: List<String>, targetLang: String): List<String> {
        val joined = batch.joinToString("\n")
        val encoded = URLEncoder.encode(joined, Charsets.UTF_8.name())
        val langEncoded = URLEncoder.encode(targetLang, Charsets.UTF_8.name())
        val urlString =
            "https://translate.googleapis.com/translate_a/single?client=gtx&sl=auto&tl=$langEncoded&dt=t&q=$encoded"
        var connection: HttpURLConnection? = null
        return runCatching {
            connection = (URL(urlString).openConnection() as HttpURLConnection).apply {
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                setRequestProperty("User-Agent", "OSMA-Android")
            }
            val code = connection?.responseCode ?: return@runCatching batch
            if (code !in 200..299) return@runCatching batch
            val body = connection?.inputStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                ?: return@runCatching batch
            val root = JSONArray(body)
            val segments = root.optJSONArray(0) ?: return@runCatching batch
            val fullText = buildString {
                for (i in 0 until segments.length()) {
                    val piece = segments.optJSONArray(i)?.optString(0).orEmpty()
                    append(piece)
                }
            }
            val splitLines = fullText.split('\n')
            if (splitLines.size == batch.size) splitLines.map { it.trim() } else batch
        }.getOrDefault(batch).also {
            connection?.disconnect()
        }
    }
}
