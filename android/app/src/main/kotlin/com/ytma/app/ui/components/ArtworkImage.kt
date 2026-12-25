package com.ytma.app.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.ytma.app.domain.model.ArtworkCandidates

/**
 * Carga la portada en maxima resolucion y conmuta automaticamente a `fallbackUrl`
 * si `maxresdefault.jpg` o `hq720.jpg` devuelven 404 en videos antiguos.
 */
@Composable
fun ArtworkImage(
    candidates: ArtworkCandidates,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop
) {
    val context = LocalContext.current
    var activeUrl by remember(candidates.primaryUrl, candidates.fallbackUrl) {
        mutableStateOf(candidates.primaryUrl ?: candidates.fallbackUrl)
    }
    var usedFallback by remember(candidates.primaryUrl, candidates.fallbackUrl) {
        mutableStateOf(candidates.primaryUrl == null)
    }

    val request = remember(context, activeUrl) {
        ImageRequest.Builder(context)
            .data(activeUrl)
            .crossfade(true)
            .build()
    }

    AsyncImage(
        model = request,
        contentDescription = contentDescription,
        contentScale = contentScale,
        onError = {
            if (!usedFallback && !candidates.fallbackUrl.isNullOrBlank() && candidates.fallbackUrl != activeUrl) {
                usedFallback = true
                activeUrl = candidates.fallbackUrl
            }
        },
        modifier = modifier
    )
}
