package com.ytma.app.ui.components

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.ytma.app.R
import com.ytma.app.constants.PlaybackConstants
import com.ytma.app.domain.model.Track
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.random.Random

private val SafeGridPositions = listOf(
    -0.60f to -0.68f,
    0.00f to -0.68f,
    0.60f to -0.68f,
    -0.55f to -0.32f,
    0.55f to -0.32f,
    0.00f to 0.00f,
    -0.55f to 0.34f,
    0.55f to 0.34f,
    -0.60f to 0.68f,
    0.00f to 0.68f,
    0.60f to 0.68f
)

/**
 * Protector OLED/AMOLED negro puro (`#000000`): mantiene la pantalla encendida mostrando
 * la hora y la caratula mientras las desplaza cada 12 s para evitar quemado de pixeles.
 */
@Composable
fun OledSaverOverlay(
    currentTrack: Track?,
    onWake: () -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    var positionIndex by remember { mutableIntStateOf(5) }
    var nowMs by remember { mutableStateOf(System.currentTimeMillis()) }

    BackHandler(onBack = onWake)

    DisposableEffect(view) {
        val previousKeepScreenOn = view.keepScreenOn
        view.keepScreenOn = true
        val window = (view.context as? Activity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        controller?.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller?.hide(WindowInsetsCompat.Type.systemBars())
        onDispose {
            view.keepScreenOn = previousKeepScreenOn
            controller?.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    LaunchedEffect(Unit) {
        while (true) {
            nowMs = System.currentTimeMillis()
            delay(1_000L)
        }
    }

    LaunchedEffect(Unit) {
        while (true) {
            delay(PlaybackConstants.OLED_SHIFT_INTERVAL_MS)
            val candidates = SafeGridPositions.indices.filter { it != positionIndex }
            positionIndex = candidates[Random.nextInt(candidates.size)]
        }
    }

    val (targetX, targetY) = SafeGridPositions[positionIndex]
    val animX by animateFloatAsState(targetX, tween(1_200), label = "oled_x")
    val animY by animateFloatAsState(targetY, tween(1_200), label = "oled_y")

    val timeFormatter = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    val dateFormatter = remember { SimpleDateFormat("EEE d MMM", Locale.getDefault()) }
    val dateSnapshot = remember(nowMs / 1000L) { Date(nowMs) }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() },
                onClick = onWake
            ),
        contentAlignment = Alignment.Center
    ) {
        val maxShiftX = (constraints.maxWidth * 0.24f).toInt()
        val maxShiftY = (constraints.maxHeight * 0.26f).toInt()

        Column(
            modifier = Modifier
                .offset {
                    IntOffset(
                        x = (animX * maxShiftX).toInt(),
                        y = (animY * maxShiftY).toInt()
                    )
                }
                .padding(16.dp)
                .widthIn(max = 220.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = timeFormatter.format(dateSnapshot),
                fontSize = 52.sp,
                fontWeight = FontWeight.Light,
                color = Color.White.copy(alpha = 0.80f)
            )
            Text(
                text = dateFormatter.format(dateSnapshot),
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.48f)
            )
            if (currentTrack != null) {
                Spacer(modifier = Modifier.height(18.dp))
                ArtworkImage(
                    candidates = currentTrack.artworkFor(360),
                    contentDescription = currentTrack.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(116.dp)
                        .alpha(0.84f)
                        .clip(RoundedCornerShape(18.dp))
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = currentTrack.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = Color.White.copy(alpha = 0.72f),
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = currentTrack.artistDisplay,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.45f),
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = stringResource(R.string.oled_wake_hint),
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.25f)
            )
        }
    }
}
