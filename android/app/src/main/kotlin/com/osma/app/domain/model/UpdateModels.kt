package com.osma.app.domain.model

data class AppUpdateInfo(
    val latestTag: String,
    val currentVersion: String,
    val releaseTitle: String,
    val releaseNotes: String,
    val releasePageUrl: String,
    val apkDownloadUrl: String?,
    val expectedSha256: String? = null,
    val sha256AssetUrl: String? = null
) {
    val targetOpenUrl: String
        get() = apkDownloadUrl ?: releasePageUrl
}

sealed interface UpdateDownloadState {
    data object Idle : UpdateDownloadState
    data class Downloading(val progressPercent: Int) : UpdateDownloadState
    data object Verifying : UpdateDownloadState
    data class WaitingInstallPermission(val apkFilePath: String, val verifiedSha256: Boolean) : UpdateDownloadState
    data object Installing : UpdateDownloadState
    data class ReadyToInstall(val apkFilePath: String, val verifiedSha256: Boolean) : UpdateDownloadState
    data class Error(val message: String) : UpdateDownloadState
}

/**
 * Valida URLs de descarga de GitHub y hashes SHA-256 antes de abrir el instalador de Android.
 */
object ApkIntegrityVerifier {
    private val HEX_64_REGEX = Regex("^[0-9a-fA-F]{64}$")
    private val ALLOWED_HOSTS = setOf(
        "github.com",
        "objects.githubusercontent.com",
        "release-assets.githubusercontent.com"
    )

    fun extractSha256Hex(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val trimmed = raw.trim()
        val candidate = when {
            trimmed.startsWith("sha256:", ignoreCase = true) -> trimmed.substringAfter(':')
            else -> trimmed.split(Regex("\\s+")).firstOrNull().orEmpty()
        }.trim()
        return candidate.lowercase().takeIf { HEX_64_REGEX.matches(it) }
    }

    fun matchesSha256(actualHex: String, expectedHex: String?): Boolean {
        val normalizedExpected = extractSha256Hex(expectedHex) ?: return false
        val normalizedActual = extractSha256Hex(actualHex) ?: return false
        return normalizedActual == normalizedExpected
    }

    fun isAllowedDownloadUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val lower = url.trim().lowercase()
        if (!lower.startsWith("https://")) return false
        val host = lower.removePrefix("https://").substringBefore('/').substringBefore('?').substringBefore(':')
        return host in ALLOWED_HOSTS
    }
}

/**
 * Compara tags semanticos tipo `v0.1.0` y `v0.1.1` para detectar actualizaciones nuevas.
 */
object AppVersionComparator {

    fun parseSemVer(raw: String): List<Int> {
        val cleaned = raw.trim()
            .removePrefix("v")
            .removePrefix("V")
            .substringBefore('-')
            .substringBefore('+')
        if (cleaned.isEmpty()) return emptyList()
        return cleaned.split('.').mapNotNull { segment -> segment.trim().toIntOrNull() }
    }

    fun isNewerVersion(remoteTag: String, currentVersion: String): Boolean {
        val remoteParts = parseSemVer(remoteTag)
        val localParts = parseSemVer(currentVersion)
        if (remoteParts.isEmpty() || localParts.isEmpty()) return false

        val maxLength = maxOf(remoteParts.size, localParts.size)
        for (index in 0 until maxLength) {
            val remoteNum = remoteParts.getOrElse(index) { 0 }
            val localNum = localParts.getOrElse(index) { 0 }
            if (remoteNum != localNum) return remoteNum > localNum
        }
        return false
    }
}
