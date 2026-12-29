package com.osma.app.domain.model

enum class FolderFilterMode(val key: String, val labelEs: String) {
    BLACKLIST("blacklist", "Lista negra (excluir)"),
    WHITELIST("whitelist", "Lista blanca (solo elegidas)");

    companion object {
        fun fromKey(raw: String?): FolderFilterMode =
            entries.firstOrNull { it.key.equals(raw, ignoreCase = true) } ?: BLACKLIST
    }
}

enum class LocalGroupMode(val key: String, val labelEs: String) {
    SONGS("songs", "Canciones"),
    LOSSLESS("lossless", "FLAC / Sin pérdida"),
    FOLDERS("folders", "Carpetas"),
    ALBUMS("albums", "Álbumes"),
    ARTISTS("artists", "Artistas")
}

data class LocalAudioItem(
    val track: Track,
    val contentUri: String,
    val folderPath: String,
    val folderName: String,
    val mimeType: String,
    val formatBadge: String,
    val isLossless: Boolean,
    val fileSizeBytes: Long,
    val durationMs: Long,
    val displayName: String = ""
)

data class LocalTrackTechnicalInfo(
    val codecLabel: String? = null,
    val sampleRateHz: Int? = null,
    val channelCount: Int? = null,
    val bitrateKbps: Int? = null,
    val albumArtist: String? = null,
    val year: String? = null,
    val genre: String? = null,
    val composer: String? = null,
    val trackNumber: String? = null
)

data class LocalFolderSummary(
    val folderPath: String,
    val displayName: String,
    val trackCount: Int,
    val losslessCount: Int
)

data class LocalFolderFilterConfig(
    val mode: FolderFilterMode = FolderFilterMode.BLACKLIST,
    val whitelistFolders: Set<String> = emptySet(),
    val blacklistFolders: Set<String> = DEFAULT_BLACKLIST_FOLDERS,
    val hideShortClips: Boolean = true,
    val minDurationSeconds: Int = 15
) {
    companion object {
        val DEFAULT_BLACKLIST_FOLDERS: Set<String> = setOf(
            "Alarms",
            "Notifications",
            "Ringtones",
            "Recordings",
            "WhatsApp/Media/WhatsApp Voice Notes",
            "Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Voice Notes"
        )
    }
}

object LocalLibraryFilter {

    private val LOSSLESS_BADGES = setOf("FLAC", "WAV", "ALAC")
    private val KNOWN_AUDIO_EXTENSIONS = mapOf(
        "flac" to ("FLAC" to "audio/flac"),
        "wav" to ("WAV" to "audio/wav"),
        "alac" to ("ALAC" to "audio/alac"),
        "opus" to ("OPUS" to "audio/ogg"),
        "ogg" to ("OGG" to "audio/ogg"),
        "m4a" to ("M4A" to "audio/mp4"),
        "mp4" to ("M4A" to "audio/mp4"),
        "aac" to ("AAC" to "audio/aac"),
        "wma" to ("WMA" to "audio/x-ms-wma"),
        "mp3" to ("MP3" to "audio/mpeg")
    )

    fun normalizeFolderPath(raw: String?): String {
        if (raw.isNullOrBlank()) return "Raíz"
        var clean = raw.trim().replace('\\', '/')
        val emulatedPrefix = Regex("^/storage/emulated/\\d+/")
        clean = clean.replace(emulatedPrefix, "")
        if (clean.startsWith("/sdcard/", ignoreCase = true)) {
            clean = clean.substring("/sdcard/".length)
        }
        clean = clean.trim('/')
        return clean.ifEmpty { "Raíz" }
    }

    fun folderDisplayName(normalizedPath: String): String =
        normalizedPath.substringAfterLast('/').ifBlank { "Raíz" }

    fun detectAudioFormat(mimeType: String?, fileName: String?): Pair<String, String> {
        val ext = fileName?.substringAfterLast('.', "")?.lowercase().orEmpty()
        KNOWN_AUDIO_EXTENSIONS[ext]?.let { return it }

        val cleanMime = mimeType?.trim()?.lowercase().orEmpty()
        return when {
            cleanMime.contains("flac") -> "FLAC" to "audio/flac"
            cleanMime.contains("wav") -> "WAV" to "audio/wav"
            cleanMime.contains("alac") -> "ALAC" to "audio/alac"
            cleanMime.contains("opus") -> "OPUS" to "audio/ogg"
            cleanMime.contains("ogg") -> "OGG" to "audio/ogg"
            cleanMime.contains("mp4") || cleanMime.contains("m4a") -> "M4A" to "audio/mp4"
            cleanMime.contains("aac") -> "AAC" to "audio/aac"
            cleanMime.contains("wma") -> "WMA" to "audio/x-ms-wma"
            else -> "MP3" to "audio/mpeg"
        }
    }

    fun isLosslessFormat(formatBadge: String): Boolean = formatBadge.uppercase() in LOSSLESS_BADGES

    fun isSupportedAudioFile(mimeType: String?, fileName: String?): Boolean {
        val ext = fileName?.substringAfterLast('.', "")?.lowercase().orEmpty()
        if (ext in KNOWN_AUDIO_EXTENSIONS.keys) return true
        return mimeType?.trim()?.lowercase()?.startsWith("audio/") == true
    }

    fun matchesFolderRule(folderPath: String, rulePath: String): Boolean {
        val normalizedFolder = normalizeFolderPath(folderPath)
        val normalizedRule = normalizeFolderPath(rulePath)
        if (normalizedFolder.equals(normalizedRule, ignoreCase = true)) return true
        return normalizedFolder.startsWith("$normalizedRule/", ignoreCase = true)
    }

    fun applyFolderFilter(
        items: List<LocalAudioItem>,
        config: LocalFolderFilterConfig
    ): List<LocalAudioItem> {
        val minDurationMs = if (config.hideShortClips) config.minDurationSeconds * 1000L else 0L
        return items.filter { item ->
            if (item.durationMs < minDurationMs) return@filter false
            when (config.mode) {
                FolderFilterMode.BLACKLIST ->
                    config.blacklistFolders.none { rule -> matchesFolderRule(item.folderPath, rule) }
                FolderFilterMode.WHITELIST ->
                    config.whitelistFolders.isNotEmpty() &&
                        config.whitelistFolders.any { rule -> matchesFolderRule(item.folderPath, rule) }
            }
        }
    }

    fun extractFolders(items: List<LocalAudioItem>): List<LocalFolderSummary> =
        items.groupBy { it.folderPath }
            .map { (path, groupItems) ->
                LocalFolderSummary(
                    folderPath = path,
                    displayName = folderDisplayName(path),
                    trackCount = groupItems.size,
                    losslessCount = groupItems.count { it.isLossless }
                )
            }
            .sortedWith(compareByDescending<LocalFolderSummary> { it.losslessCount }.thenBy { it.displayName.lowercase() })

    fun filterAndSort(
        items: List<LocalAudioItem>,
        query: String,
        groupMode: LocalGroupMode,
        selectedSubgroup: String?,
        sortOrder: TrackSortOrder
    ): List<LocalAudioItem> {
        val base = when {
            groupMode == LocalGroupMode.LOSSLESS -> items.filter { it.isLossless }
            groupMode == LocalGroupMode.FOLDERS && !selectedSubgroup.isNullOrBlank() ->
                items.filter { it.folderPath == selectedSubgroup }
            groupMode == LocalGroupMode.ALBUMS && !selectedSubgroup.isNullOrBlank() ->
                items.filter { (it.track.album?.name ?: "Sin álbum") == selectedSubgroup }
            groupMode == LocalGroupMode.ARTISTS && !selectedSubgroup.isNullOrBlank() ->
                items.filter { it.track.artistDisplay == selectedSubgroup }
            else -> items
        }

        val cleanQuery = query.trim().lowercase()
        val searched = if (cleanQuery.isEmpty()) {
            base
        } else {
            base.filter { item ->
                item.track.title.lowercase().contains(cleanQuery) ||
                    item.track.artistDisplay.lowercase().contains(cleanQuery) ||
                    (item.track.album?.name?.lowercase()?.contains(cleanQuery) == true) ||
                    item.folderPath.lowercase().contains(cleanQuery) ||
                    item.formatBadge.lowercase().contains(cleanQuery)
            }
        }

        return when (sortOrder) {
            TrackSortOrder.ORIGINAL -> searched
            TrackSortOrder.TITLE_ASC -> searched.sortedBy { it.track.title.lowercase() }
            TrackSortOrder.TITLE_DESC -> searched.sortedByDescending { it.track.title.lowercase() }
            TrackSortOrder.ARTIST_ASC -> searched.sortedBy { it.track.artistDisplay.lowercase() }
            TrackSortOrder.DURATION_ASC -> searched.sortedBy { it.durationMs }
            TrackSortOrder.DURATION_DESC -> searched.sortedByDescending { it.durationMs }
        }
    }
}
