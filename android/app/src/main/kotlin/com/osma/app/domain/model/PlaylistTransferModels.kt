package com.osma.app.domain.model

import kotlin.math.abs

data class ImportedTrackEntry(
    val title: String,
    val artist: String,
    val durationSeconds: Int? = null
)

data class PlaylistMatchItem(
    val source: ImportedTrackEntry,
    val candidates: List<Track>,
    val selectedCandidateIndex: Int?,
    val isDoubtful: Boolean
)

/**
 * Serializa y parsea playlists en formatos M3U, CSV y HTML embebido de playlists publicas de Spotify.
 */
object PlaylistTransferCodec {
    private val NEXT_DATA_REGEX = Regex(
        """<script[^>]*id=["']__NEXT_DATA__["'][^>]*>(.*?)</script>""",
        setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
    )
    private const val CONFIDENT_SCORE_THRESHOLD = 0.72f

    fun exportM3u(playlistTitle: String, tracks: List<Track>): String = buildString {
        appendLine("#EXTM3U")
        if (playlistTitle.isNotBlank()) {
            appendLine("#PLAYLIST:$playlistTitle")
        }
        tracks.forEach { track ->
            val duration = track.durationSeconds ?: -1
            appendLine("#EXTINF:$duration,${track.artistDisplay} - ${track.title}")
            appendLine(DeepLinkParser.buildYoutubeMusicUrl(track.id))
        }
    }

    fun exportCsv(tracks: List<Track>): String = buildString {
        appendLine("Title,Artist,Album,DurationSeconds,Url")
        tracks.forEach { track ->
            appendLine(
                listOf(
                    csvEscape(track.title),
                    csvEscape(track.artistDisplay),
                    csvEscape(track.album?.name.orEmpty()),
                    (track.durationSeconds ?: 0).toString(),
                    csvEscape(DeepLinkParser.buildYoutubeMusicUrl(track.id))
                ).joinToString(",")
            )
        }
    }

    fun parseM3u(raw: String): Pair<String?, List<ImportedTrackEntry>> {
        var playlistTitle: String? = null
        val entries = mutableListOf<ImportedTrackEntry>()
        var pendingExtInfo: ImportedTrackEntry? = null

        raw.lineSequence().forEach { line ->
            val trimmed = line.trim()
            when {
                trimmed.isEmpty() || trimmed.equals("#EXTM3U", ignoreCase = true) -> Unit
                trimmed.startsWith("#PLAYLIST:", ignoreCase = true) -> {
                    playlistTitle = trimmed.substringAfter(':').trim().takeIf { it.isNotEmpty() }
                }
                trimmed.startsWith("#EXTINF:", ignoreCase = true) -> {
                    val body = trimmed.substringAfter(':')
                    val durationPart = body.substringBefore(',').trim().toIntOrNull()?.takeIf { it > 0 }
                    val label = body.substringAfter(',', "").trim()
                    if (label.isNotEmpty()) {
                        val (artist, title) = splitArtistAndTitle(label)
                        pendingExtInfo = ImportedTrackEntry(title = title, artist = artist, durationSeconds = durationPart)
                        entries += pendingExtInfo!!
                    }
                }
                trimmed.startsWith("#") -> Unit
                pendingExtInfo != null -> {
                    pendingExtInfo = null
                }
                else -> {
                    val cleanName = trimmed.substringAfterLast('/').substringAfterLast('\\')
                        .substringBeforeLast('.')
                        .replace('_', ' ')
                        .trim()
                    if (cleanName.isNotEmpty()) {
                        val (artist, title) = splitArtistAndTitle(cleanName)
                        entries += ImportedTrackEntry(title = title, artist = artist)
                    }
                }
            }
        }
        return playlistTitle to entries
    }

    fun parseCsv(raw: String): List<ImportedTrackEntry> {
        val lines = raw.lineSequence().map { it.trimEnd('\r') }.filter { it.isNotBlank() }.toList()
        if (lines.isEmpty()) return emptyList()

        val headerFields = parseCsvLine(lines.first()).map { it.trim().lowercase() }
        val hasHeader = headerFields.any { it.contains("title") || it.contains("track name") || it.contains("artist") || it.contains("canción") }
        val titleIdx = headerFields.indexOfFirst { it == "title" || it == "track name" || it == "song" || it == "canción" || it == "nombre" }
            .takeIf { it >= 0 } ?: 0
        val artistIdx = headerFields.indexOfFirst { it.contains("artist") || it.contains("artista") }
            .takeIf { it >= 0 } ?: 1
        val durIdx = headerFields.indexOfFirst { it.contains("duration") || it.contains("duración") }
        val durIsMs = durIdx >= 0 && headerFields[durIdx].contains("ms")

        val dataLines = if (hasHeader) lines.drop(1) else lines
        return dataLines.mapNotNull { line ->
            val cols = parseCsvLine(line)
            val title = cols.getOrNull(titleIdx)?.trim().orEmpty()
            if (title.isEmpty()) return@mapNotNull null
            val artist = cols.getOrNull(artistIdx)?.trim().orEmpty()
            val rawDur = if (durIdx >= 0) cols.getOrNull(durIdx)?.trim()?.toIntOrNull() else null
            val durationSec = when {
                rawDur == null || rawDur <= 0 -> null
                durIsMs -> (rawDur / 1000).takeIf { it > 0 }
                else -> rawDur
            }
            ImportedTrackEntry(title = title, artist = artist, durationSeconds = durationSec)
        }
    }

    fun parseSpotifyEmbedHtml(html: String): Pair<String?, List<ImportedTrackEntry>> {
        val jsonRaw = NEXT_DATA_REGEX.find(html)?.groupValues?.getOrNull(1) ?: return null to emptyList()
        val entityStart = jsonRaw.indexOf("\"entity\"")
        if (entityStart < 0) return null to emptyList()
        val entitySlice = jsonRaw.substring(entityStart)

        val trackListStart = entitySlice.indexOf("\"trackList\"")
        val headerSlice = if (trackListStart >= 0) entitySlice.substring(0, trackListStart) else entitySlice
        val nameRegex = Regex(""""(?:name|title)"\s*:\s*"((?:\\.|[^"\\])*)"""")
        val title = nameRegex.find(headerSlice)?.groupValues?.getOrNull(1)?.let(::unescapeJson)?.takeIf { it.isNotBlank() }

        if (trackListStart < 0) return title to emptyList()
        val arrayStart = entitySlice.indexOf('[', trackListStart)
        if (arrayStart < 0) return title to emptyList()

        val tracks = mutableListOf<ImportedTrackEntry>()
        val titleFieldRegex = Regex(""""title"\s*:\s*"((?:\\.|[^"\\])*)"""")
        val subtitleFieldRegex = Regex(""""subtitle"\s*:\s*"((?:\\.|[^"\\])*)"""")
        val durationFieldRegex = Regex(""""duration"\s*:\s*(\d+)""")

        var depth = 0
        var objStart = -1
        var inString = false
        var escaped = false
        for (i in arrayStart until entitySlice.length) {
            val ch = entitySlice[i]
            if (inString) {
                if (escaped) {
                    escaped = false
                } else if (ch == '\\') {
                    escaped = true
                } else if (ch == '"') {
                    inString = false
                }
                continue
            }
            when (ch) {
                '"' -> inString = true
                '[' -> if (depth == 0) depth = 1
                ']' -> if (depth == 1) break
                '{' -> {
                    if (depth == 1) objStart = i
                    depth += 1
                }
                '}' -> {
                    depth -= 1
                    if (depth == 1 && objStart >= 0) {
                        val objText = entitySlice.substring(objStart, i + 1)
                        val trackTitle = titleFieldRegex.find(objText)?.groupValues?.getOrNull(1)?.let(::unescapeJson)?.trim().orEmpty()
                        if (trackTitle.isNotEmpty()) {
                            val artist = subtitleFieldRegex.find(objText)?.groupValues?.getOrNull(1)
                                ?.let(::unescapeJson)
                                ?.replace('\u00A0', ' ')
                                ?.trim()
                                .orEmpty()
                            val durMs = durationFieldRegex.find(objText)?.groupValues?.getOrNull(1)?.toLongOrNull() ?: 0L
                            tracks += ImportedTrackEntry(
                                title = trackTitle,
                                artist = artist,
                                durationSeconds = (durMs / 1000L).toInt().takeIf { it > 0 }
                            )
                        }
                        objStart = -1
                    }
                }
            }
        }
        return title to tracks
    }

    private fun unescapeJson(raw: String): String = buildString(raw.length) {
        var i = 0
        while (i < raw.length) {
            val ch = raw[i]
            if (ch == '\\' && i + 1 < raw.length) {
                val next = raw[i + 1]
                when (next) {
                    '"', '\\', '/' -> append(next)
                    'n' -> append('\n')
                    'r' -> append('\r')
                    't' -> append('\t')
                    'u' -> if (i + 5 < raw.length) {
                        val code = raw.substring(i + 2, i + 6).toIntOrNull(16)
                        if (code != null) {
                            append(code.toChar())
                            i += 4
                        }
                    }
                    else -> append(next)
                }
                i += 2
            } else {
                append(ch)
                i += 1
            }
        }
    }

    fun scoreTrackMatch(entry: ImportedTrackEntry, candidate: Track): Float {
        val targetTitle = normalize(entry.title)
        val candTitle = normalize(candidate.title)
        val titleScore = when {
            targetTitle.isEmpty() || candTitle.isEmpty() -> 0f
            targetTitle == candTitle -> 1f
            candTitle.contains(targetTitle) || targetTitle.contains(candTitle) -> 0.85f
            else -> tokenOverlap(targetTitle, candTitle)
        }

        val targetArtist = normalize(entry.artist)
        val candArtist = normalize(candidate.artistDisplay)
        val artistScore = when {
            targetArtist.isEmpty() -> 0.7f
            candArtist.isEmpty() -> 0f
            targetArtist == candArtist -> 1f
            candArtist.contains(targetArtist) || targetArtist.contains(candArtist) -> 0.9f
            else -> tokenOverlap(targetArtist, candArtist)
        }

        val durationBonus = if (entry.durationSeconds != null && candidate.durationSeconds != null) {
            val diff = abs(entry.durationSeconds - candidate.durationSeconds)
            when {
                diff <= 3 -> 0.1f
                diff <= 10 -> 0.04f
                diff > 30 -> -0.15f
                else -> 0f
            }
        } else {
            0f
        }

        return (titleScore * 0.62f + artistScore * 0.38f + durationBonus).coerceIn(0f, 1f)
    }

    fun isDoubtfulScore(score: Float): Boolean = score < CONFIDENT_SCORE_THRESHOLD

    private fun splitArtistAndTitle(label: String): Pair<String, String> {
        val parts = label.split(" - ", limit = 2)
        return if (parts.size == 2) {
            parts[0].trim() to parts[1].trim()
        } else {
            "" to label.trim()
        }
    }

    private fun normalize(text: String): String = text.lowercase()
        .replace(Regex("""\([^)]*\)|\[[^\]]*]"""), " ")
        .replace(Regex("""[^a-z0-9áéíóúñü\s]"""), " ")
        .replace(Regex("""\s+"""), " ")
        .trim()

    private fun tokenOverlap(a: String, b: String): Float {
        val tokensA = a.split(' ').filter { it.length >= 2 }.toSet()
        val tokensB = b.split(' ').filter { it.length >= 2 }.toSet()
        if (tokensA.isEmpty() || tokensB.isEmpty()) return 0f
        val intersection = tokensA.intersect(tokensB).size.toFloat()
        return intersection / maxOf(tokensA.size, tokensB.size).toFloat()
    }

    private fun csvEscape(value: String): String =
        if (value.contains(',') || value.contains('"') || value.contains('\n')) {
            "\"${value.replace("\"", "\"\"")}\""
        } else {
            value
        }

    private fun parseCsvLine(line: String): List<String> {
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            when {
                ch == '"' && inQuotes && i + 1 < line.length && line[i + 1] == '"' -> {
                    current.append('"')
                    i += 1
                }
                ch == '"' -> inQuotes = !inQuotes
                ch == ',' && !inQuotes -> {
                    result += current.toString()
                    current.setLength(0)
                }
                else -> current.append(ch)
            }
            i += 1
        }
        result += current.toString()
        return result
    }
}
