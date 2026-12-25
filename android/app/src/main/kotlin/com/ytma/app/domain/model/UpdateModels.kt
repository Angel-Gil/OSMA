package com.ytma.app.domain.model

data class AppUpdateInfo(
    val latestTag: String,
    val currentVersion: String,
    val releaseTitle: String,
    val releaseNotes: String,
    val releasePageUrl: String,
    val apkDownloadUrl: String?
) {
    val targetOpenUrl: String
        get() = apkDownloadUrl ?: releasePageUrl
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
