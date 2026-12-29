package com.osma.app.media

import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import com.osma.app.domain.model.StreamInfo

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

    fun createVideo(videoItem: MediaItem, audioItem: MediaItem?, isHls: Boolean): MediaSource = when {
        isHls -> hlsFactory.createMediaSource(videoItem)
        audioItem != null -> MergingMediaSource(
            progressiveFactory.createMediaSource(videoItem),
            progressiveFactory.createMediaSource(audioItem)
        )
        else -> progressiveFactory.createMediaSource(videoItem)
    }
}
