package com.osma.app.ui.components

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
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
import com.osma.app.R
import com.osma.app.constants.PlaybackConstants
import com.osma.app.domain.model.Track
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.hypot
import kotlin.random.Random

/**
 * Protector OLED/AMOLED negro puro (`#000000`): reloj en formato 12 h y caratula
 * desplazandose aleatoriamente por toda el area segura para evitar quemado de pixeles.
 */
@Composable
fun OledSaverOverlay(
    currentTrack: Track?,
    onWake: () -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val density = LocalDensity.current
    var targetX by remember { mutableFloatStateOf(Random.nextFloat() * 1.6f - 0.8f) }
    var targetY by remember { mutableFloatStateOf(Random.nextFloat() * 1.6f - 0.8f) }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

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
            var nextX = targetX
            var nextY = targetY
            repeat(10) {
                val candX = Random.nextFloat() * 1.9f - 0.95f
                val candY = Random.nextFloat() * 1.9f - 0.95f
                nextX = candX
                nextY = candY
                if (hypot(candX - targetX, candY - targetY) >= 0.85f) return@repeat
            }
            targetX = nextX
            targetY = nextY
        }
    }

    val moveSpec = tween<Float>(durationMillis = 1_400, easing = FastOutSlowInEasing)
    val animX by animateFloatAsState(targetX, moveSpec, label = "oled_x")
    val animY by animateFloatAsState(targetY, moveSpec, label = "oled_y")

    val timeFormatter = remember { SimpleDateFormat("h:mm", Locale.getDefault()) }
    val amPmFormatter = remember { SimpleDateFormat("a", Locale.getDefault()) }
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
        val blockW = with(density) { 216.dp.roundToPx() }
        val blockH = with(density) { 300.dp.roundToPx() }
        val maxShiftX = ((constraints.maxWidth - blockW) / 2).coerceAtLeast(0)
        val maxShiftY = ((constraints.maxHeight - blockH) / 2).coerceAtLeast(0)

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
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = timeFormatter.format(dateSnapshot),
                    fontSize = 54.sp,
                    fontWeight = FontWeight.Light,
                    color = Color.White.copy(alpha = 0.82f)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = amPmFormatter.format(dateSnapshot).uppercase(Locale.getDefault()),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Normal,
                    color = Color.White.copy(alpha = 0.56f),
                    modifier = Modifier.padding(bottom = 8.dp)
                )
            }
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
