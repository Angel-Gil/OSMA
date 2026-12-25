package com.ytma.app.domain.model

data class ArtworkCandidates(
    val primaryUrl: String?,
    val fallbackUrl: String?
)

/**
 * Reescribe miniaturas de Google CDN y YouTube (`ytimg.com`) al tamano solicitado
 * eliminando parametros `?sqp=` que producen portadas pixeladas.
 */
object ArtworkUrlHelper {
    private const val MAXRES_THRESHOLD_PX = 600
    private val YTIMG_ID_REGEX = Regex("""ytimg\.com/vi(?:_webp)?/([^/?#]+)/""")

    fun resolveArtwork(
        thumbnails: List<ThumbnailImage>,
        targetPx: Int,
        videoIdHint: String? = null
    ): ArtworkCandidates {
        val bestRaw = thumbnails
            .filter { it.url.isNotBlank() }
            .maxByOrNull { it.width * it.height }
            ?.url

        if (bestRaw == null) {
            return if (!videoIdHint.isNullOrBlank()) {
                ArtworkCandidates(
                    primaryUrl = "https://i.ytimg.com/vi/$videoIdHint/hq720.jpg",
                    fallbackUrl = "https://i.ytimg.com/vi/$videoIdHint/hqdefault.jpg"
                )
            } else {
                ArtworkCandidates(null, null)
            }
        }

        if (bestRaw.contains("googleusercontent.com") || bestRaw.contains("ggpht.com")) {
            val eqIndex = bestRaw.lastIndexOf('=')
            if (eqIndex > 0) {
                val base = bestRaw.substring(0, eqIndex)
                val opts = bestRaw.substring(eqIndex + 1)
                val cropFlag = if (shouldKeepSquareCrop(opts)) "-p" else ""
                val upgraded = "$base=w$targetPx-h$targetPx$cropFlag-l90-rj"
                return ArtworkCandidates(primaryUrl = upgraded, fallbackUrl = bestRaw)
            }
        }

        val ytId = YTIMG_ID_REGEX.find(bestRaw)?.groupValues?.getOrNull(1)
        if (!ytId.isNullOrBlank()) {
            val primaryQuality = if (targetPx >= MAXRES_THRESHOLD_PX) "maxresdefault" else "hq720"
            return ArtworkCandidates(
                primaryUrl = "https://i.ytimg.com/vi/$ytId/$primaryQuality.jpg",
                fallbackUrl = "https://i.ytimg.com/vi/$ytId/hqdefault.jpg"
            )
        }

        return ArtworkCandidates(primaryUrl = bestRaw, fallbackUrl = null)
    }

    private fun shouldKeepSquareCrop(options: String): Boolean {
        val tokens = options.split('-')
        if (tokens.none { it == "p" || it == "c" }) return false
        val hasSize = tokens.any { it.startsWith("s") && it.drop(1).toIntOrNull() != null }
        val width = tokens.firstOrNull { it.startsWith("w") }?.drop(1)?.toIntOrNull()
        val height = tokens.firstOrNull { it.startsWith("h") }?.drop(1)?.toIntOrNull()
        return hasSize || (width != null && width == height)
    }
}
