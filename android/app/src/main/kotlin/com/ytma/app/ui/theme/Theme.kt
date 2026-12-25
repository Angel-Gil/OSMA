package com.ytma.app.ui.theme

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color

private val YtmaDarkScheme = darkColorScheme(
    primary = YtmaPrimary,
    onPrimary = YtmaOnPrimary,
    primaryContainer = YtmaPrimaryContainer,
    background = YtmaBackground,
    onBackground = YtmaOnBackground,
    surface = YtmaSurface,
    onSurface = YtmaOnBackground,
    surfaceVariant = YtmaSurfaceVariant,
    onSurfaceVariant = YtmaOnSurfaceVariant,
    outline = YtmaOutline
)

private val YtmaAmoledScheme = darkColorScheme(
    primary = YtmaPrimary,
    onPrimary = YtmaOnPrimary,
    primaryContainer = YtmaPrimaryContainer,
    background = Color.Black,
    onBackground = YtmaOnBackground,
    surface = Color(0xFF0A0A0E),
    onSurface = YtmaOnBackground,
    surfaceVariant = Color(0xFF14141B),
    onSurfaceVariant = YtmaOnSurfaceVariant,
    outline = YtmaOutline
)

@Composable
fun YtmaTheme(
    amoledBlack: Boolean = false,
    content: @Composable () -> Unit
) {
    val scheme = if (amoledBlack) YtmaAmoledScheme else YtmaDarkScheme
    MaterialTheme(
        colorScheme = scheme,
        typography = YtmaTypography
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = scheme.background,
            contentColor = scheme.onBackground,
            content = content
        )
    }
}
