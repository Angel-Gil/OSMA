package com.ytma.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.unit.dp
import com.ytma.app.domain.model.PlaybackState
import com.ytma.app.domain.model.RepeatModeState
import com.ytma.app.domain.model.formatMillis
import kotlinx.coroutines.flow.StateFlow

@Composable
fun NowPlayingControls(
    playbackState: PlaybackState,
    positionMsFlow: StateFlow<Long>,
    bufferedFractionFlow: StateFlow<Float>,
    accentColor: Color,
    onAccentColor: Color = Color.Black,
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

    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
        // Barra sutil de buffer real precargado detras del Slider.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp)
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(Color.White.copy(alpha = 0.14f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(bufferedFraction.coerceIn(0f, 1f))
                    .height(4.dp)
                    .background(accentColor.copy(alpha = 0.34f))
            )
        }
        Slider(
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
            colors = SliderDefaults.colors(
                thumbColor = accentColor,
                activeTrackColor = accentColor,
                inactiveTrackColor = Color.Transparent
            ),
            modifier = Modifier.fillMaxWidth()
        )
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = formatMillis(
                if (isDraggingSlider) (dragFraction * playbackState.durationMs).toLong()
                else positionMs
            ),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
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
        IconButton(onClick = { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); onToggleShuffle() }) {
            Icon(
                imageVector = Icons.Filled.Shuffle,
                contentDescription = null,
                tint = if (playbackState.shuffleEnabled) accentColor
                else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        IconButton(
            onClick = { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); onSkipPrevious() },
            modifier = Modifier.size(52.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.SkipPrevious,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.size(34.dp)
            )
        }
        FilledIconButton(
            onClick = { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); onTogglePlayPause() },
            shape = CircleShape,
            colors = IconButtonDefaults.filledIconButtonColors(
                containerColor = accentColor,
                contentColor = onAccentColor
            ),
            modifier = Modifier.size(72.dp)
        ) {
            if (playbackState.isResolving || playbackState.isBuffering) {
                CircularProgressIndicator(
                    color = onAccentColor,
                    strokeWidth = 3.dp,
                    modifier = Modifier.size(28.dp)
                )
            } else {
                Icon(
                    imageVector = if (playbackState.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(38.dp)
                )
            }
        }
        IconButton(
            onClick = { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); onSkipNext() },
            modifier = Modifier.size(52.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.SkipNext,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.size(34.dp)
            )
        }
        IconButton(onClick = { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); onCycleRepeat() }) {
            val icon = if (playbackState.repeatMode == RepeatModeState.ONE) {
                Icons.Filled.RepeatOne
            } else {
                Icons.Filled.Repeat
            }
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (playbackState.repeatMode != RepeatModeState.OFF) accentColor
                else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
