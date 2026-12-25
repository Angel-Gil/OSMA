package com.ytma.app.media

import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import com.ytma.app.domain.model.StreamInfo

@OptIn(UnstableApi::class)
class AdaptiveMediaSourceFactory(
    private val dataSourceFactory: DataSource.Factory
) {
    private val hlsFactory = HlsMediaSource.Factory(dataSourceFactory)
    private val progressiveFactory = ProgressiveMediaSource.Factory(dataSourceFactory)

    fun create(mediaItem: MediaItem, streamInfo: StreamInfo): MediaSource =
        if (streamInfo.isHls) {
            hlsFactory.createMediaSource(mediaItem)
        } else {
            progressiveFactory.createMediaSource(mediaItem)
        }
}
