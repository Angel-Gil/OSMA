package com.ytma.app.domain.model

import com.ytma.app.constants.PlaybackConstants
import java.util.Locale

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

/**
 * Formatea insignias compactas de calidad de audio (streaming y archivos locales) en Kotlin puro.
 */
object AudioQualityFormatter {

    private val LOSSLESS_CODECS = setOf("FLAC", "WAV", "ALAC")
    private val ITAG_FALLBACK_KBPS = mapOf(
        251 to 130,
        250 to 70,
        249 to 50,
        141 to 256,
        140 to 128,
        234 to 130,
        233 to 48,
        139 to 48
    )

    fun inferCodecLabel(streamInfo: StreamInfo): String {
        val mime = streamInfo.mimeType.lowercase(Locale.US)
        val baseCodec = when {
            mime.contains("flac") -> "FLAC"
            mime.contains("wav") -> "WAV"
            mime.contains("alac") -> "ALAC"
            mime.contains("opus") || streamInfo.itag in setOf(249, 250, 251) -> "Opus"
            mime.contains("ogg") -> "OGG"
            mime.contains("mpegurl") || mime.contains("m3u8") -> "AAC"
            mime.contains("mpeg") || mime.contains("mp3") -> "MP3"
            mime.contains("aac") || mime.contains("mp4") || mime.contains("m4a") ||
                streamInfo.itag in setOf(139, 140, 141, 233, 234) -> "AAC"
            streamInfo.isHls -> "AAC"
            else -> "AAC"
        }
        return if (streamInfo.isHls && baseCodec == "AAC") "AAC HLS" else baseCodec
    }

    fun resolveBitrateKbps(streamInfo: StreamInfo): Int? {
        val directBps = streamInfo.bitrateBps
        if (directBps != null && directBps > 0L) {
            return (directBps / 1000L).toInt().coerceAtLeast(1)
        }
        val length = streamInfo.contentLength
        if (length != null && length > 0L && streamInfo.durationMs > 1_000L) {
            val derived = ((length * 8L) / streamInfo.durationMs).toInt()
            if (derived in 24..4000) return derived
        }
        return ITAG_FALLBACK_KBPS[streamInfo.itag]
    }

    fun formatCompactBadge(
        streamInfo: StreamInfo?,
        localItem: LocalAudioItem? = null
    ): String? {
        if (localItem != null) {
            if (localItem.isLossless) return "${localItem.formatBadge} · Sin pérdida"
            val kbps = streamInfo?.let(::resolveBitrateKbps)
            return if (kbps != null) "${localItem.formatBadge} · $kbps kbps" else localItem.formatBadge
        }
        if (streamInfo == null) return null
        val codec = inferCodecLabel(streamInfo)
        val kbps = resolveBitrateKbps(streamInfo)
        return when {
            codec in LOSSLESS_CODECS -> if (kbps != null) "$codec · $kbps kbps" else "$codec · Sin pérdida"
            kbps != null -> "$codec · $kbps kbps"
            else -> codec
        }
    }

    fun formatFileSize(bytes: Long): String = when {
        bytes <= 0L -> "—"
        bytes < 1024L -> "$bytes B"
        bytes < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
        else -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
    }
}
