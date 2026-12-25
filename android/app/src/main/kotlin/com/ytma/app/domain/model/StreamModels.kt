package com.ytma.app.domain.model

import com.ytma.app.constants.PlaybackConstants

enum class StreamSourceType {
    VISION_OS_PROGRESSIVE,
    VISION_OS_HLS,
    IOS_APP_PROGRESSIVE,
    IOS_APP_HLS,
    ANDROID_APP_PROGRESSIVE,
    IOS_PRODUCER_PROGRESSIVE,
    IOS_PRODUCER_HLS,
    OFFLINE_DOWNLOAD,
    TEMP_PRELOADED
}

data class StreamInfo(
    val videoId: String,
    val url: String,
    val userAgent: String,
    val isHls: Boolean,
    val sourceType: StreamSourceType,
    val mimeType: String,
    val itag: Int,
    val bitrateBps: Long?,
    val contentLength: Long?,
    val durationMs: Long,
    val loudnessDb: Float?
) {
    val shortBadge: String
        get() = when {
            sourceType == StreamSourceType.OFFLINE_DOWNLOAD -> "LOCAL"
            sourceType == StreamSourceType.TEMP_PRELOADED -> "CACHE"
            isHls -> "HLS"
            mimeType.contains("opus", ignoreCase = true) || itag == 251 -> "OPUS"
            else -> "AAC"
        }

    val detailedSourceLabel: String
        get() {
            val codec = if (itag == 251) "Opus" else "AAC"
            return when (sourceType) {
                StreamSourceType.VISION_OS_HLS -> PlaybackConstants.STREAM_SOURCE_HLS_LABEL
                StreamSourceType.VISION_OS_PROGRESSIVE -> "${PlaybackConstants.STREAM_SOURCE_VISIONOS_LABEL} · $codec"
                StreamSourceType.IOS_APP_PROGRESSIVE -> "${PlaybackConstants.STREAM_SOURCE_IOS_APP_LABEL} · $codec"
                StreamSourceType.IOS_APP_HLS -> PlaybackConstants.STREAM_SOURCE_IOS_HLS_LABEL
                StreamSourceType.ANDROID_APP_PROGRESSIVE -> "${PlaybackConstants.STREAM_SOURCE_ANDROID_LABEL} · $codec"
                StreamSourceType.IOS_PRODUCER_PROGRESSIVE -> PlaybackConstants.STREAM_SOURCE_IOS_LABEL
                StreamSourceType.IOS_PRODUCER_HLS -> PlaybackConstants.STREAM_SOURCE_IOS_PRODUCER_HLS_LABEL
                StreamSourceType.OFFLINE_DOWNLOAD -> PlaybackConstants.STREAM_SOURCE_OFFLINE_LABEL
                StreamSourceType.TEMP_PRELOADED -> PlaybackConstants.STREAM_SOURCE_PRELOADED_LABEL
            }
        }
}

sealed class AppException(message: String, cause: Throwable? = null) : Exception(message, cause) {
    class Network(message: String, cause: Throwable? = null) : AppException(message, cause)
    class StreamUnavailable(message: String, cause: Throwable? = null) : AppException(message, cause)
    class Unexpected(message: String, cause: Throwable? = null) : AppException(message, cause)
}
