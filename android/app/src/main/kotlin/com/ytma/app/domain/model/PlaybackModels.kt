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
    val volumeNormalizationEnabled: Boolean = true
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
