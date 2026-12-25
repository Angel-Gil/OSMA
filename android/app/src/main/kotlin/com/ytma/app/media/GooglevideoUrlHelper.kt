package com.ytma.app.media

import java.net.URI

/**
 * Funciones puras para detectar, segmentar y conmutar URLs de `googlevideo.com`.
 */
object GooglevideoUrlHelper {

    fun isProgressiveGooglevideoUrl(url: String): Boolean {
        val parsed = runCatching { URI(url) }.getOrNull() ?: return false
        val scheme = parsed.scheme?.lowercase() ?: return false
        if (scheme != "http" && scheme != "https") return false
        val host = parsed.host?.lowercase() ?: return false
        if (!host.endsWith(".googlevideo.com")) return false

        val path = parsed.rawPath.orEmpty()
        if (!path.contains("/videoplayback") || path.contains("/playlist/")) return false
        if (path.endsWith(".m3u8", ignoreCase = true) ||
            path.endsWith(".ts", ignoreCase = true) ||
            path.endsWith(".m4s", ignoreCase = true)
        ) {
            return false
        }
        if (path.contains("/range/")) return false

        val query = parsed.rawQuery.orEmpty()
        return query.split('&').none { it.startsWith("range=", ignoreCase = true) }
    }

    fun parseClen(url: String): Long? {
        val query = url.substringAfter('?', "")
        if (query.isEmpty()) return null
        val rawLength = query.split('&')
            .firstOrNull { it.startsWith("clen=", ignoreCase = true) }
            ?.substringAfter('=')
            ?.takeIf { it.isNotEmpty() }
            ?: return null
        return rawLength.toLongOrNull()?.takeIf { it > 0L }
    }

    fun appendRangeQuery(url: String, start: Long, endInclusive: Long): String {
        val hashIndex = url.indexOf('#')
        val base = if (hashIndex >= 0) url.substring(0, hashIndex) else url
        val fragment = if (hashIndex >= 0) url.substring(hashIndex) else ""
        val separator = when {
            !base.contains('?') -> "?"
            base.endsWith('?') || base.endsWith('&') -> ""
            else -> "&"
        }
        return "$base${separator}range=$start-$endInclusive$fragment"
    }

    /**
     * Reescribe el host al servidor secundario indicado por `mn` y `fvip` cuando hay stall.
     */
    fun buildSecondaryClusterUrl(url: String): String? {
        val schemeSeparator = url.indexOf("://")
        if (schemeSeparator < 0) return null
        val afterScheme = url.substring(schemeSeparator + 3)
        val hostEnd = afterScheme.indexOfAny(charArrayOf('/', ':', '?'))
            .let { if (it < 0) afterScheme.length else it }
        val host = afterScheme.substring(0, hostEnd)
        if (!host.endsWith(".googlevideo.com", ignoreCase = true)) return null

        val queryStart = url.indexOf('?')
        val path = if (queryStart >= 0) url.substring(0, queryStart) else url
        val query = if (queryStart >= 0) url.substring(queryStart + 1) else ""

        val clusterNodes = extractParam("mn", path, query)
            ?.replace("%2C", ",", ignoreCase = true)
            ?.split(',')
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            ?: return null
        if (clusterNodes.size < 2) return null

        val fallbackNode = clusterNodes[1]
        if (host.contains(fallbackNode)) return null
        val fvip = extractParam("fvip", path, query)
        val secondaryHost = if (!fvip.isNullOrEmpty()) {
            "rr${fvip}---$fallbackNode.googlevideo.com"
        } else {
            val prefix = host.substringBefore("---", missingDelimiterValue = "")
            if (prefix.isEmpty()) return null
            "$prefix---$fallbackNode.googlevideo.com"
        }

        val scheme = url.substring(0, schemeSeparator)
        return "$scheme://$secondaryHost${afterScheme.substring(hostEnd)}"
    }

    private fun extractParam(name: String, path: String, query: String): String? {
        query.split('&')
            .firstOrNull { it.startsWith("$name=") }
            ?.substringAfter('=')
            ?.takeIf { it.isNotEmpty() }
            ?.let { return it }

        val segments = path.split('/')
        val keyIndex = segments.indexOf(name)
        return if (keyIndex >= 0 && keyIndex + 1 < segments.size) {
            segments[keyIndex + 1].takeIf { it.isNotEmpty() }
        } else {
            null
        }
    }
}
