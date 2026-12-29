package com.osma.app.constants

object PlaybackConstants {
    const val FIRST_CHUNK_BYTES = 256L * 1024L
    const val NEXT_CHUNK_BYTES = 512L * 1024L
    const val MAX_STREAM_FAILOVERS = 3
    const val STREAM_CACHE_TTL_MS = 18L * 60L * 1000L
    const val STREAM_REGISTRY_MAX_ENTRIES = 128
    const val PREFETCH_THRESHOLD_RATIO = 0.80f
    const val PRELOAD_LOOKAHEAD_COUNT = 4
    const val MAX_TEMP_PRELOAD_TRACKS = 12
    const val POSITION_POLL_INTERVAL_MS = 500L
    const val LOCAL_PLAYLIST_PREFIX = "local:"
    const val SMART_PLAYLIST_PREFIX = "smart:"
    const val RECOVERY_BANNER_DURATION_MS = 4_000L
    const val OLED_SHIFT_INTERVAL_MS = 12_000L
    val OLED_TIMEOUT_OPTIONS_SECONDS = listOf(15, 30, 60, 120)

    const val GITHUB_REPO_URL = "https://github.com/Angel-Gil/OSMA"
    const val SUPPORT_BUYMEACOFFEE_URL = "https://buymeacoffee.com/angelgil05"
    const val GITHUB_LATEST_RELEASE_URL = "https://api.github.com/repos/Angel-Gil/OSMA/releases/latest"
    const val GITHUB_RELEASES_LIST_URL = "https://api.github.com/repos/Angel-Gil/OSMA/releases?per_page=5"
    const val UPDATE_NOTIFICATION_CHANNEL_ID = "osma_updates"
    const val UPDATE_NOTIFICATION_ID = 4201
    const val HTTP_CONNECT_TIMEOUT_MS = 8_000
    const val HTTP_READ_TIMEOUT_MS = 12_000

    const val WAKE_LOCK_TAG = "osma:playback_wakelock"
    const val WIFI_LOCK_TAG = "osma:playback_wifilock"
    const val LOG_TAG = "OSMA"
    const val CACHE_DIR_NAME = "ytm_cache"

    const val STREAM_SOURCE_HLS_LABEL = "VisionOS HLS"
    const val STREAM_SOURCE_VISIONOS_LABEL = "VisionOS"
    const val STREAM_SOURCE_IOS_APP_LABEL = "iOS"
    const val STREAM_SOURCE_IOS_HLS_LABEL = "iOS HLS"
    const val STREAM_SOURCE_ANDROID_LABEL = "Android"
    const val STREAM_SOURCE_IOS_LABEL = "iOS Producer"
    const val STREAM_SOURCE_IOS_PRODUCER_HLS_LABEL = "iOS Producer HLS"
    const val STREAM_SOURCE_OFFLINE_LABEL = "Guardado · Sin conexión"
    const val STREAM_SOURCE_PRELOADED_LABEL = "Pre-descargado"

    const val HTTP_UNAUTHORIZED = 401
    const val HTTP_FORBIDDEN = 403
    const val HTTP_GONE = 410
    const val HTTP_RANGE_NOT_SATISFIABLE = 416

    const val PREVIOUS_RESTART_THRESHOLD_MS = 3_000L
}
