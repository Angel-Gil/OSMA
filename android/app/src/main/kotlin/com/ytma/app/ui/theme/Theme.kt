package com.ytma.app.ui.theme

import android.os.Build
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Surface
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import com.ytma.app.domain.model.AccentColorPreset
import com.ytma.app.domain.model.AppVisualStyle
import com.ytma.app.domain.model.CornerStyle
import com.ytma.app.domain.model.TextScalePreference
import com.ytma.app.domain.model.ThemeSurfaceMode

val LocalLiquidGlassEnabled = staticCompositionLocalOf { false }
val LocalLiquidGlassBackdrop = staticCompositionLocalOf<com.kyant.backdrop.Backdrop?> { null }
val LocalAppVisualStyle = staticCompositionLocalOf { AppVisualStyle.YTMA_AMOLED }
val LocalThemeSurfaceMode = staticCompositionLocalOf { ThemeSurfaceMode.DARK }

private val YtmaDarkScheme = darkColorScheme(
    primary = YtmaPrimary,
    onPrimary = YtmaOnPrimary,
    primaryContainer = YtmaPrimaryContainer,
    onPrimaryContainer = Color.White,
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
    primaryContainer = Color(0xFF281213),
    onPrimaryContainer = Color.White,
    background = Color.Black,
    onBackground = Color(0xFFF6F7FA),
    surface = Color(0xFF070709),
    onSurface = Color(0xFFF6F7FA),
    surfaceVariant = Color(0xFF111116),
    onSurfaceVariant = Color(0xFFBFC4D4),
    outline = Color(0xFF23232C)
)

private val YtmaLightScheme = lightColorScheme(
    primary = Color(0xFFC9322C),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFDAD6),
    onPrimaryContainer = Color(0xFF3E0806),
    background = Color(0xFFF6F7FB),
    onBackground = Color(0xFF12141C),
    surface = Color.White,
    onSurface = Color(0xFF12141C),
    surfaceVariant = Color(0xFFE8ECF4),
    onSurfaceVariant = Color(0xFF4F5568),
    outline = Color(0xFFD0D6E4)
)

@Composable
fun YtmaTheme(
    visualStyle: AppVisualStyle = AppVisualStyle.YTMA_AMOLED,
    surfaceMode: ThemeSurfaceMode = ThemeSurfaceMode.DARK,
    accentPreset: AccentColorPreset = AccentColorPreset.RED,
    cornerStyle: CornerStyle = CornerStyle.NORMAL,
    textScale: TextScalePreference = TextScalePreference.NORMAL,
    amoledBlack: Boolean = false,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val resolvedSurfaceMode = if (amoledBlack) ThemeSurfaceMode.AMOLED else surfaceMode
    val isLight = resolvedSurfaceMode == ThemeSurfaceMode.LIGHT
    val isMaterialYou = visualStyle == AppVisualStyle.MATERIAL_YOU && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    val baseScheme: ColorScheme = when {
        isMaterialYou -> {
            val dynamic = if (isLight) dynamicLightColorScheme(context) else dynamicDarkColorScheme(context)
            if (resolvedSurfaceMode == ThemeSurfaceMode.AMOLED) {
                dynamic.copy(
                    background = Color.Black,
                    surface = Color(0xFF070709),
                    surfaceVariant = Color(0xFF121318),
                    outline = Color(0xFF252630)
                )
            } else {
                dynamic
            }
        }
        isLight -> YtmaLightScheme
        resolvedSurfaceMode == ThemeSurfaceMode.AMOLED -> YtmaAmoledScheme
        else -> YtmaDarkScheme
    }

    // Material You conserva los colores reales del fondo de pantalla del sistema sin sobrescribirlos.
    val scheme = if (isMaterialYou) {
        baseScheme
    } else {
        val rawPrimary = Color(accentPreset.primaryArgb)
        val rawSecondary = Color(accentPreset.secondaryArgb)
        val safePrimary = rawPrimary.ensureContrastFor(isLight)
        val safeSecondary = rawSecondary.ensureContrastFor(isLight)
        val container = if (isLight) {
            safePrimary.copy(alpha = 0.16f)
        } else {
            Color(accentPreset.surfaceTintArgb)
        }
        baseScheme.copy(
            primary = safePrimary,
            onPrimary = contrastOnColor(safePrimary),
            primaryContainer = container,
            onPrimaryContainer = if (isLight) safePrimary else Color.White,
            secondary = safeSecondary,
            onSecondary = contrastOnColor(safeSecondary),
            secondaryContainer = safePrimary.copy(alpha = if (isLight) 0.16f else 0.22f),
            onSecondaryContainer = if (isLight) baseScheme.onBackground else safePrimary
        )
    }

    val shapes = Shapes(
        small = RoundedCornerShape(cornerStyle.smallDp.dp),
        medium = RoundedCornerShape(cornerStyle.mediumDp.dp),
        large = RoundedCornerShape(cornerStyle.largeDp.dp)
    )
    val scaledTypography = scaleTypography(YtmaTypography, textScale.scale)

    CompositionLocalProvider(
        LocalLiquidGlassEnabled provides (visualStyle == AppVisualStyle.LIQUID_GLASS),
        LocalAppVisualStyle provides visualStyle,
        LocalThemeSurfaceMode provides resolvedSurfaceMode
    ) {
        MaterialTheme(
            colorScheme = scheme,
            typography = scaledTypography,
            shapes = shapes
        ) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = scheme.background,
                contentColor = scheme.onBackground,
                content = content
            )
        }
    }
}

private fun scaleTypography(base: Typography, factor: Float): Typography {
    if (factor == 1f) return base
    fun TextStyle.scaled(): TextStyle = copy(
        fontSize = fontSize * factor,
        lineHeight = lineHeight * factor
    )
    return base.copy(
        headlineSmall = base.headlineSmall.scaled(),
        titleLarge = base.titleLarge.scaled(),
        titleMedium = base.titleMedium.scaled(),
        titleSmall = base.titleSmall.scaled(),
        bodyLarge = base.bodyLarge.scaled(),
        bodyMedium = base.bodyMedium.scaled(),
        bodySmall = base.bodySmall.scaled(),
        labelLarge = base.labelLarge.scaled(),
        labelMedium = base.labelMedium.scaled(),
        labelSmall = base.labelSmall.scaled()
    )
}
