package com.osma.app.ui.theme

import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

enum class WindowWidthClass {
    COMPACT,
    MEDIUM,
    EXPANDED
}

@Immutable
data class OsmaWindowMetrics(
    val widthDp: Int,
    val heightDp: Int,
    val widthClass: WindowWidthClass,
    val isLandscape: Boolean,
    val isCompactHeight: Boolean,
    val fontScale: Float
) {
    val useNavigationRail: Boolean
        get() = isLandscape || widthClass != WindowWidthClass.COMPACT

    val useTwoPanePlayer: Boolean
        get() = isLandscape || widthClass == WindowWidthClass.EXPANDED

    val horizontalPadding: Dp
        get() = when (widthClass) {
            WindowWidthClass.COMPACT -> 16.dp
            WindowWidthClass.MEDIUM -> 22.dp
            WindowWidthClass.EXPANDED -> 28.dp
        }

    val gridColumns: Int
        get() = when {
            widthDp >= 900 -> 3
            isLandscape || widthClass != WindowWidthClass.COMPACT -> 2
            else -> 1
        }
}

@Composable
fun rememberOsmaWindowMetrics(): OsmaWindowMetrics {
    val config = LocalConfiguration.current
    val density = LocalDensity.current
    val widthDp = config.screenWidthDp
    val heightDp = config.screenHeightDp
    val widthClass = when {
        widthDp >= 840 -> WindowWidthClass.EXPANDED
        widthDp >= 600 -> WindowWidthClass.MEDIUM
        else -> WindowWidthClass.COMPACT
    }
    return OsmaWindowMetrics(
        widthDp = widthDp,
        heightDp = heightDp,
        widthClass = widthClass,
        isLandscape = config.orientation == Configuration.ORIENTATION_LANDSCAPE || widthDp > heightDp + 80,
        isCompactHeight = heightDp < 600 || density.fontScale >= 1.25f,
        fontScale = density.fontScale
    )
}
