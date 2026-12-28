package com.ytma.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ytma.app.R
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.ytma.app.domain.model.AppVisualStyle
import com.ytma.app.ui.theme.LocalAppVisualStyle
import com.ytma.app.ui.theme.LocalLiquidGlassBackdrop
import com.ytma.app.ui.theme.LocalLiquidGlassEnabled
import com.ytma.app.ui.theme.ensureContrastFor

@Composable
fun isYtmaLightSurface(): Boolean = MaterialTheme.colorScheme.background.luminance() > 0.5f

@Composable
fun ytmaGlassContainerColor(
    accentTint: Color? = null,
    alphaOverride: Float? = null
): Color {
    val isLight = isYtmaLightSurface()
    val isLiquidGlass = LocalLiquidGlassEnabled.current
    if (accentTint != null) {
        return accentTint.copy(alpha = alphaOverride ?: if (isLight) 0.20f else 0.26f)
    }
    val defaultAlpha = when {
        isLiquidGlass && isLight -> 0.70f
        isLiquidGlass -> 0.56f
        isLight -> 0.84f
        else -> 0.68f
    }
    return if (isLight) {
        Color.White.copy(alpha = alphaOverride ?: defaultAlpha)
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = alphaOverride ?: defaultAlpha)
    }
}

@Composable
fun ytmaGlassBorderColor(): Color {
    val isLight = isYtmaLightSurface()
    return if (isLight) {
        Color.Black.copy(alpha = 0.10f)
    } else {
        Color.White.copy(alpha = 0.12f)
    }
}

/**
 * Superficie translúcida reutilizable: cuando Liquid Glass tiene un `Backdrop` activo
 * usa refracción óptica real AGSL (`Kyant0/AndroidLiquidGlass`: lens + blur + vibrancy +
 * aberración cromática en elementos elevados, con degradación automática en API < 33).
 */
@Composable
fun Modifier.ytmaGlassSurface(
    shape: Shape,
    accentTint: Color? = null,
    isHighlighted: Boolean = false,
    elevated: Boolean = false
): Modifier {
    val isLight = isYtmaLightSurface()
    val isLiquidGlass = LocalLiquidGlassEnabled.current
    val backdrop = LocalLiquidGlassBackdrop.current
    val resolvedAccent = accentTint ?: MaterialTheme.colorScheme.primary
    return when {
        isLiquidGlass && backdrop != null -> {
            val surfaceTint = when {
                isHighlighted -> resolvedAccent.copy(alpha = if (isLight) 0.24f else 0.26f)
                isLight -> Color.White.copy(alpha = if (elevated) 0.34f else 0.24f)
                else -> Color.White.copy(alpha = if (elevated) 0.10f else 0.06f)
            }
            this.drawBackdrop(
                backdrop = backdrop,
                shape = { shape },
                effects = {
                    vibrancy()
                    blur(if (elevated) 10.dp.toPx() else 6.dp.toPx())
                    if (shape is CornerBasedShape) {
                        lens(
                            refractionHeight = if (elevated) 14.dp.toPx() else 10.dp.toPx(),
                            refractionAmount = if (elevated) 28.dp.toPx() else 18.dp.toPx(),
                            depthEffect = true,
                            chromaticAberration = elevated
                        )
                    }
                },
                onDrawSurface = {
                    drawRect(surfaceTint)
                }
            )
        }
        isLiquidGlass -> {
            val baseColor = when {
                isHighlighted -> resolvedAccent.copy(alpha = if (isLight) 0.24f else 0.30f)
                isLight -> Color.White.copy(alpha = if (elevated) 0.68f else 0.56f)
                else -> Color.White.copy(alpha = if (elevated) 0.14f else 0.10f)
            }
            val sheenBrush = Brush.linearGradient(
                colors = listOf(
                    Color.White.copy(alpha = if (isLight) 0.38f else 0.22f),
                    Color.Transparent,
                    resolvedAccent.copy(alpha = if (isHighlighted || elevated) 0.18f else 0.10f)
                )
            )
            val rimBrush = Brush.linearGradient(
                colors = if (isLight) {
                    listOf(
                        Color.White.copy(alpha = 0.90f),
                        Color(0x33606078),
                        resolvedAccent.copy(alpha = 0.36f)
                    )
                } else {
                    listOf(
                        Color.White.copy(alpha = if (elevated) 0.54f else 0.44f),
                        Color.White.copy(alpha = 0.10f),
                        resolvedAccent.copy(alpha = if (isHighlighted) 0.52f else 0.32f)
                    )
                }
            )
            this
                .clip(shape)
                .background(baseColor)
                .background(sheenBrush)
                .border(width = if (elevated) 1.3.dp else 1.1.dp, brush = rimBrush, shape = shape)
        }
        else -> {
            val bgColor = ytmaGlassContainerColor(
                accentTint = if (isHighlighted) resolvedAccent else null,
                alphaOverride = if (elevated && !isHighlighted) (if (isLight) 0.90f else 0.80f) else null
            )
            val borderColor = if (isHighlighted) resolvedAccent.copy(alpha = 0.45f) else ytmaGlassBorderColor()
            this
                .clip(shape)
                .background(bgColor)
                .border(width = 1.dp, color = borderColor, shape = shape)
        }
    }
}

@Composable
fun YtmaCircleIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 42.dp,
    iconSize: Dp = 21.dp,
    isHighlighted: Boolean = false,
    accentColor: Color = MaterialTheme.colorScheme.primary
) {
    val tint = if (isHighlighted) accentColor else MaterialTheme.colorScheme.onBackground
    Box(
        modifier = modifier
            .size(size)
            .ytmaGlassSurface(shape = CircleShape, accentTint = accentColor, isHighlighted = isHighlighted)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(iconSize)
        )
    }
}

@Composable
fun YtmaPillActionButton(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isHighlighted: Boolean = false,
    accentColor: Color = MaterialTheme.colorScheme.primary
) {
    val shape = RoundedCornerShape(24.dp)
    val contentColor = if (isHighlighted) accentColor else MaterialTheme.colorScheme.onBackground
    Row(
        modifier = modifier
            .height(44.dp)
            .ytmaGlassSurface(shape = shape, accentTint = accentColor, isHighlighted = isHighlighted)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Medium,
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun YtmaGroupedSection(
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(22.dp)
    Column(modifier = modifier.fillMaxWidth()) {
        if (title.isNotBlank()) {
            Text(
                text = title.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                letterSpacing = 1.1.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 12.dp, bottom = 8.dp)
            )
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .ytmaGlassSurface(shape = shape),
            content = content
        )
    }
}

@Composable
fun YtmaSettingsNavRow(
    icon: ImageVector,
    title: String,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(accentColor.copy(alpha = 0.18f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(19.dp)
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
fun YtmaSettingsSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    enabled: Boolean = true
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onBackground
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
    }
}

@Composable
fun YtmaFloatingBottomBar(
    currentRoute: String?,
    accentColor: Color,
    onSelectHome: () -> Unit,
    onSelectSearch: () -> Unit,
    onSelectLibrary: () -> Unit,
    modifier: Modifier = Modifier
) {
    val pillShape = RoundedCornerShape(36.dp)
    val isLight = isYtmaLightSurface()
    val isLiquidGlass = LocalLiquidGlassEnabled.current
    val isMaterialYou = LocalAppVisualStyle.current == AppVisualStyle.MATERIAL_YOU
    val safeAccent = accentColor.ensureContrastFor(isLight)
    val selectedBg = when {
        isMaterialYou -> MaterialTheme.colorScheme.secondaryContainer
        isLiquidGlass -> safeAccent.copy(alpha = if (isLight) 0.22f else 0.28f)
        else -> safeAccent.copy(alpha = if (isLight) 0.16f else 0.22f)
    }
    val selectedFg = if (isMaterialYou) MaterialTheme.colorScheme.onSecondaryContainer else safeAccent

    val items = listOf(
        Triple("home", stringResource(R.string.nav_home), Icons.Filled.Home to onSelectHome),
        Triple("search", stringResource(R.string.nav_search), Icons.Filled.Search to onSelectSearch),
        Triple("library", stringResource(R.string.nav_library), Icons.Filled.LibraryMusic to onSelectLibrary)
    )
    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .ytmaGlassSurface(shape = pillShape, accentTint = safeAccent, elevated = true)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items.forEach { (route, label, iconAndAction) ->
                val (icon, onClick) = iconAndAction
                val isSelected = currentRoute == route
                val itemShape = RoundedCornerShape(28.dp)
                Row(
                    modifier = Modifier
                        .height(52.dp)
                        .clip(itemShape)
                        .background(if (isSelected) selectedBg else Color.Transparent)
                        .then(
                            if (isSelected && isLiquidGlass) {
                                Modifier.border(
                                    1.dp,
                                    if (isLight) Color.Black.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.28f),
                                    itemShape
                                )
                            } else {
                                Modifier
                            }
                        )
                        .clickable(onClick = onClick)
                        .padding(horizontal = if (isSelected) 22.dp else 26.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = label,
                        tint = if (isSelected) selectedFg else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(26.dp)
                    )
                    AnimatedVisibility(
                        visible = isSelected,
                        enter = fadeIn() + expandHorizontally(),
                        exit = fadeOut() + shrinkHorizontally()
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = label,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = selectedFg,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}
