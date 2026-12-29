package com.osma.app.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.osma.app.domain.model.PlaybackState
import com.osma.app.domain.model.RepeatModeState
import com.osma.app.domain.model.formatMillis
import kotlinx.coroutines.flow.StateFlow

@Composable
fun NowPlayingControls(
    playbackState: PlaybackState,
    positionMsFlow: StateFlow<Long>,
    bufferedFractionFlow: StateFlow<Float>,
    accentColor: Color,
    onAccentColor: Color = Color.Black,
    qualityBadge: String? = null,
    isLosslessBadge: Boolean = false,
    onQualityBadgeClick: (() -> Unit)? = null,
    onTogglePlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit
) {
    val haptics = LocalHapticFeedback.current
    val positionMs by positionMsFlow.collectAsState()
    val bufferedFraction by bufferedFractionFlow.collectAsState()
    val progressFraction = if (playbackState.durationMs > 0L) {
        (positionMs.toFloat() / playbackState.durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    var isDraggingSlider by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    val sliderValue = if (isDraggingSlider) dragFraction else progressFraction

    WavySlider(
        value = sliderValue,
        onValueChange = { fraction ->
            isDraggingSlider = true
            dragFraction = fraction
        },
        onValueChangeFinished = {
            val targetMs = (dragFraction * playbackState.durationMs).toLong()
            isDraggingSlider = false
            onSeekTo(targetMs)
        },
        isPlaying = playbackState.isPlaying,
        bufferedFraction = bufferedFraction,
        accentColor = accentColor,
        modifier = Modifier.fillMaxWidth()
    )
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = formatMillis(
                if (isDraggingSlider) (dragFraction * playbackState.durationMs).toLong()
                else positionMs
            ),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (!qualityBadge.isNullOrBlank()) {
            val isLight = isOsmaLightSurface()
            val fg = if (isLosslessBadge) {
                if (isLight) Color(0xFF9A6B00) else Color(0xFFE8B85A)
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            }
            Text(
                text = qualityBadge,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Medium,
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .then(if (onQualityBadgeClick != null) Modifier.clickable(onClick = onQualityBadgeClick) else Modifier)
                    .padding(horizontal = 8.dp, vertical = 2.dp)
            )
        }
        Text(
            text = formatMillis(playbackState.durationMs),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
    Spacer(modifier = Modifier.height(14.dp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        OsmaCircleIconButton(
            icon = Icons.Filled.Shuffle,
            contentDescription = "Aleatorio",
            onClick = { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); onToggleShuffle() },
            size = 42.dp,
            iconSize = 20.dp,
            isHighlighted = playbackState.shuffleEnabled,
            accentColor = accentColor
        )
        OsmaCircleIconButton(
            icon = Icons.Filled.SkipPrevious,
            contentDescription = "Anterior",
            onClick = { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); onSkipPrevious() },
            size = 52.dp,
            iconSize = 28.dp
        )
        FilledIconButton(
            onClick = { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); onTogglePlayPause() },
            shape = CircleShape,
            colors = IconButtonDefaults.filledIconButtonColors(
                containerColor = accentColor,
                contentColor = onAccentColor
            ),
            modifier = Modifier
                .size(68.dp)
                .border(1.dp, Color.White.copy(alpha = 0.16f), CircleShape)
        ) {
            if (playbackState.isResolving || playbackState.isBuffering) {
                CircularProgressIndicator(color = onAccentColor, strokeWidth = 3.dp, modifier = Modifier.size(26.dp))
            } else {
                Icon(
                    imageVector = if (playbackState.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = if (playbackState.isPlaying) "Pausar" else "Reproducir",
                    modifier = Modifier.size(36.dp)
                )
            }
        }
        OsmaCircleIconButton(
            icon = Icons.Filled.SkipNext,
            contentDescription = "Siguiente",
            onClick = { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); onSkipNext() },
            size = 52.dp,
            iconSize = 28.dp
        )
        val repeatIcon = if (playbackState.repeatMode == RepeatModeState.ONE) Icons.Filled.RepeatOne else Icons.Filled.Repeat
        OsmaCircleIconButton(
            icon = repeatIcon,
            contentDescription = "Repetir",
            onClick = { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); onCycleRepeat() },
            size = 42.dp,
            iconSize = 20.dp,
            isHighlighted = playbackState.repeatMode != RepeatModeState.OFF,
            accentColor = accentColor
        )
    }
}
