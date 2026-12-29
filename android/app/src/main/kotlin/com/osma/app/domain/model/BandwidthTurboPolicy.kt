package com.osma.app.domain.model

/**
 * Instantánea de conectividad, ahorro de energía y estado térmico para regular concurrencia.
 */
data class NetworkSpeedSnapshot(
    val isOnline: Boolean,
    val isWifiOrEthernet: Boolean,
    val isUnmetered: Boolean,
    val downstreamKbps: Int,
    val isPowerSaveMode: Boolean,
    val isThermallyThrottled: Boolean
)

/**
 * Parámetros adaptativos de I/O de red. El procesado intensivo de CPU permanece serializado.
 */
data class BandwidthProfile(
    val isHighBandwidthMode: Boolean,
    val downloadTrackWorkers: Int,
    val progressiveChunkConcurrency: Int,
    val hlsSegmentConcurrency: Int,
    val preloadLookaheadCount: Int,
    val preloadTrackConcurrency: Int,
    val preloadDebounceMs: Long,
    val streamingNextChunkBytes: Long,
    val enableStreamingReadAhead: Boolean,
    val prewarmArtworkAndLyricsCount: Int
)

object BandwidthTurboPolicy {
    const val MIN_HIGH_SPEED_WIFI_KBPS = 50_000

    val NORMAL = BandwidthProfile(
        isHighBandwidthMode = false,
        downloadTrackWorkers = 1,
        progressiveChunkConcurrency = 4,
        hlsSegmentConcurrency = 5,
        preloadLookaheadCount = 4,
        preloadTrackConcurrency = 1,
        preloadDebounceMs = 1_200L,
        streamingNextChunkBytes = 512L * 1024L,
        enableStreamingReadAhead = false,
        prewarmArtworkAndLyricsCount = 0
    )

    val TURBO_WIFI = BandwidthProfile(
        isHighBandwidthMode = true,
        downloadTrackWorkers = 3,
        progressiveChunkConcurrency = 6,
        hlsSegmentConcurrency = 8,
        preloadLookaheadCount = 8,
        preloadTrackConcurrency = 2,
        preloadDebounceMs = 350L,
        streamingNextChunkBytes = 900L * 1024L,
        enableStreamingReadAhead = true,
        prewarmArtworkAndLyricsCount = 2
    )

    fun evaluate(snapshot: NetworkSpeedSnapshot): BandwidthProfile =
        if (snapshot.isOnline &&
            snapshot.isWifiOrEthernet &&
            snapshot.isUnmetered &&
            snapshot.downstreamKbps >= MIN_HIGH_SPEED_WIFI_KBPS &&
            !snapshot.isPowerSaveMode &&
            !snapshot.isThermallyThrottled
        ) {
            TURBO_WIFI
        } else {
            NORMAL
        }
}
