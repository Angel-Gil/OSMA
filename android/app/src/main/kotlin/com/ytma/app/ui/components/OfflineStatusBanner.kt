package com.ytma.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ytma.app.R
import com.ytma.app.domain.model.ConnectivityBannerState
import com.ytma.app.ui.theme.YtmaOfflineBannerAccent
import com.ytma.app.ui.theme.YtmaOfflineBannerBg
import com.ytma.app.ui.theme.YtmaOnlineBannerAccent
import com.ytma.app.ui.theme.YtmaOnlineBannerBg

/**
 * Informa sin alarma que canciones pre-descargadas/descargadas seguiran reproduciendose
 * durante cortes de internet y confirma cuando la conexion regresa.
 */
@Composable
fun OfflineStatusBanner(
    banner: ConnectivityBannerState,
    modifier: Modifier = Modifier
) {
    val visible = !banner.isOnline || banner.justRecovered
    AnimatedVisibility(
        visible = visible,
        enter = expandVertically(),
        exit = shrinkVertically(),
        modifier = modifier
    ) {
        val isOffline = !banner.isOnline
        val background = if (isOffline) YtmaOfflineBannerBg else YtmaOnlineBannerBg
        val accent = if (isOffline) YtmaOfflineBannerAccent else YtmaOnlineBannerAccent

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(background)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (isOffline) Icons.Filled.CloudOff else Icons.Filled.CloudDone,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                if (isOffline) {
                    Text(
                        text = stringResource(R.string.offline_title),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = accent
                    )
                    val bodyText = when {
                        banner.currentTrackGuaranteed && banner.guaranteedUpcomingTitles.isNotEmpty() -> {
                            val preview = banner.guaranteedUpcomingTitles.take(4).joinToString(", ")
                            stringResource(
                                R.string.offline_current_and_upcoming,
                                banner.guaranteedUpcomingTitles.size,
                                preview
                            )
                        }
                        banner.currentTrackGuaranteed -> stringResource(R.string.offline_current_only)
                        banner.guaranteedUpcomingTitles.isNotEmpty() -> {
                            val preview = banner.guaranteedUpcomingTitles.take(4).joinToString(", ")
                            stringResource(
                                R.string.offline_upcoming_format,
                                banner.guaranteedUpcomingTitles.size,
                                preview
                            )
                        }
                        else -> stringResource(R.string.offline_no_upcoming)
                    }
                    Text(
                        text = bodyText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                } else {
                    Text(
                        text = stringResource(R.string.online_recovered),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = accent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
