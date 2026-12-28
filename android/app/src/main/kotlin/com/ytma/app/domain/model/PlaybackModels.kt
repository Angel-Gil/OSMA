package com.ytma.app.domain.model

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
    val hasTrackAudioMemory: Boolean = false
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
