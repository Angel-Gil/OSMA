package com.osma.app.domain.model

import androidx.compose.runtime.Immutable

enum class RepeatModeState {
    OFF,
    ALL,
    ONE
}

@Immutable
data class PlaybackState(
    val queue: List<Track> = emptyList(),
    val currentIndex: Int = -1,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val isResolving: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val smartShuffleEnabled: Boolean = false,
    val repeatMode: RepeatModeState = RepeatModeState.OFF,
    val autoplayEnabled: Boolean = true,
    val activeStream: StreamInfo? = null,
    val errorMessage: String? = null,
    val preloadedTrackIds: Set<String> = emptySet(),
    val downloadedTrackIds: Set<String> = emptySet(),
    val connectivityBanner: ConnectivityBannerState = ConnectivityBannerState(),
    val playbackSpeed: Float = 1f,
    val playbackPitch: Float = 1f,
    val skipSilenceEnabled: Boolean = false,
    val crossfadeSeconds: Int = 0,
    val volumeNormalizationEnabled: Boolean = true,
    val abLoopStartMs: Long? = null,
    val abLoopEndMs: Long? = null,
    val hasTrackAudioMemory: Boolean = false,
    val isVideoPlayback: Boolean = false,
    val videoAspectRatio: Float = 16f / 9f,
    val activeVideoCodec: String = "",
    val activeVideoHeight: Int = 0,
    val availableVideoCodecs: List<String> = emptyList(),
    val videoCodecPreference: VideoCodecPreference = VideoCodecPreference.AUTO,
    val videoAudioTracks: List<VideoAudioTrackOption> = emptyList(),
    val selectedVideoAudioTrackId: String? = null,
    val videoCaptionTracks: List<VideoCaptionTrack> = emptyList(),
    val selectedCaptionLanguage: String? = null,
    val activeSubtitles: List<VideoSubtitleCue> = emptyList(),
    val videoLoopEnabled: Boolean = false
) {
    val currentTrack: Track?
        get() = queue.getOrNull(currentIndex)

    val progressFraction: Float
        get() = if (durationMs > 0L) {
            (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
}

/**
 * Funciones puras para mantener el orden de la cola consistente al avanzar y retroceder en modo aleatorio.
 */
object QueueOrderHelper {

    fun shuffleUpcoming(queue: List<Track>, currentIndex: Int): List<Track> {
        if (queue.size <= 1) return queue
        if (currentIndex !in queue.indices) return queue.shuffled()
        val keptPrefix = queue.take(currentIndex + 1)
        val shuffledTail = queue.drop(currentIndex + 1).shuffled()
        return keptPrefix + shuffledTail
    }

    fun restoreOriginalOrder(originalQueue: List<Track>, currentTrackId: String?): Pair<List<Track>, Int> {
        if (originalQueue.isEmpty()) return emptyList<Track>() to -1
        val restoredIndex = if (currentTrackId != null) {
            originalQueue.indexOfFirst { it.id == currentTrackId }.takeIf { it >= 0 } ?: 0
        } else {
            0
        }
        return originalQueue to restoredIndex
    }

    /**
     * Restaura el orden original conservando siempre la pista actual aunque haya sido insertada
     * por Smart Shuffle o sustituida por su versión Topic.
     */
    fun restoreOriginalOrderForTrack(originalQueue: List<Track>, currentTrack: Track?): Pair<List<Track>, Int> {
        if (originalQueue.isEmpty()) return emptyList<Track>() to -1
        if (currentTrack == null) return originalQueue to 0
        val byId = originalQueue.indexOfFirst { it.id == currentTrack.id }
        if (byId >= 0) return originalQueue to byId
        val targetSig = normalizedTrackSignature(currentTrack)
        if (targetSig.isNotEmpty()) {
            val bySig = originalQueue.indexOfFirst { normalizedTrackSignature(it) == targetSig }
            if (bySig >= 0) return originalQueue to bySig
        }
        return (listOf(currentTrack) + originalQueue) to 0
    }

    fun normalizedTrackSignature(track: Track): String {
        val cleanTitle = cleanTitleSuffixes(track.title)
        val normTitle = normalizeKey(cleanTitle)
        if (normTitle.isEmpty()) return ""
        val rawArtist = track.artists.firstOrNull()?.name.orEmpty().trim()
        val cleanArtist = stripArtistSuffixes(rawArtist)
        val normArtist = normalizeKey(cleanArtist)
        return if (normArtist.isEmpty() || normArtist in PLACEHOLDER_ARTISTS) {
            "$normTitle|"
        } else {
            "$normTitle|$normArtist"
        }
    }

    fun filterNewUniqueTracks(existingQueue: List<Track>, candidates: List<Track>): List<Track> {
        val seenIds = existingQueue.mapTo(mutableSetOf()) { it.id }
        val seenSigs = existingQueue.map { normalizedTrackSignature(it) }
            .filterTo(mutableSetOf()) { it.isNotEmpty() }
        val unique = mutableListOf<Track>()
        for (candidate in candidates) {
            if (!seenIds.add(candidate.id)) continue
            val sig = normalizedTrackSignature(candidate)
            if (sig.isNotEmpty() && !seenSigs.add(sig)) continue
            unique.add(candidate)
        }
        return unique
    }

    private fun cleanTitleSuffixes(raw: String): String =
        TITLE_NOISE_REGEX.replace(raw, " ").trim()

    private fun stripArtistSuffixes(raw: String): String {
        var cleaned = raw.trim()
        for (suffix in listOf(" - topic", " vevo", "vevo", " official")) {
            if (cleaned.length > suffix.length && cleaned.endsWith(suffix, ignoreCase = true)) {
                cleaned = cleaned.dropLast(suffix.length).trim()
            }
        }
        return cleaned
    }

    private fun normalizeKey(raw: String): String = buildString {
        var lastSpace = true
        for (ch in raw) {
            val folded = when (ch.lowercaseChar()) {
                'á', 'à', 'ä', 'â', 'ã' -> 'a'
                'é', 'è', 'ë', 'ê' -> 'e'
                'í', 'ì', 'ï', 'î' -> 'i'
                'ó', 'ò', 'ö', 'ô', 'õ' -> 'o'
                'ú', 'ù', 'ü', 'û' -> 'u'
                'ñ' -> 'n'
                'ç' -> 'c'
                else -> ch.lowercaseChar()
            }
            if (folded.isLetterOrDigit()) {
                append(folded)
                lastSpace = false
            } else if (!lastSpace) {
                append(' ')
                lastSpace = true
            }
        }
    }.trim()

    private val TITLE_NOISE_REGEX = Regex(
        """[\(\[][^\)\]]*(?:official|video|audio|lyrics?|visualizer|letra|oficial|hd|4k)[^\)\]]*[\)\]]""",
        RegexOption.IGNORE_CASE
    )
    private val PLACEHOLDER_ARTISTS = setOf("youtube music", "artista desconocido", "unknown artist")

    fun computeSequentialNextIndex(
        queueSize: Int,
        currentIndex: Int,
        repeatMode: RepeatModeState
    ): Int? {
        if (queueSize <= 0) return null
        val next = currentIndex + 1
        return when {
            next in 0 until queueSize -> next
            repeatMode == RepeatModeState.ALL -> 0
            else -> null
        }
    }
}
