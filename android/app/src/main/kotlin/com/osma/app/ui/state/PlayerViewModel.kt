package com.osma.app.ui.state

import android.view.TextureView
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.osma.app.domain.model.PlaybackState
import com.osma.app.domain.model.Track
import com.osma.app.domain.model.VideoCaptionTrack
import com.osma.app.domain.model.VideoCodecPreference
import com.osma.app.domain.model.YoutubeVideo
import com.osma.app.media.QueuePlaybackManager
import kotlinx.coroutines.flow.StateFlow

class PlayerViewModel(
    private val queueManager: QueuePlaybackManager
) : ViewModel() {

    val state: StateFlow<PlaybackState> = queueManager.state
    val positionMs: StateFlow<Long> = queueManager.positionMs
    val bufferedFraction: StateFlow<Float> = queueManager.bufferedFraction

    fun playTrackWithRadio(track: Track) = queueManager.playTrackWithRadio(track)

    fun playCollection(tracks: List<Track>, startIndex: Int = 0, shuffle: Boolean = false) =
        queueManager.playCollection(tracks, startIndex, shuffle)

    fun playNext(track: Track) = queueManager.playNext(track)

    fun addToQueue(track: Track) = queueManager.addToQueue(track)

    fun addTracksToQueue(tracks: List<Track>) = queueManager.addTracksToQueue(tracks)

    fun togglePlayPause() = queueManager.togglePlayPause()

    fun seekTo(positionMs: Long) = queueManager.seekTo(positionMs)

    fun skipNext() = queueManager.skipNext()

    fun skipPrevious() = queueManager.skipPrevious()

    fun toggleShuffle() = queueManager.toggleShuffle()

    fun cycleRepeat() = queueManager.cycleRepeatMode()

    fun playQueueIndex(index: Int) = queueManager.playQueueIndex(index)

    fun removeFromQueue(index: Int) = queueManager.removeFromQueue(index)

    fun moveQueueItem(fromIndex: Int, toIndex: Int) = queueManager.moveQueueItem(fromIndex, toIndex)

    fun clearUpcomingQueue() = queueManager.clearUpcomingQueue()

    fun startRadio(track: Track) = queueManager.startRadio(track)

    fun startArtistRadio(radioPlaylistId: String?, fallbackTracks: List<Track>) =
        queueManager.startArtistRadio(radioPlaylistId, fallbackTracks)

    fun setPlaybackSpeed(speed: Float) = queueManager.setPlaybackSpeed(speed)

    fun setPlaybackPitch(pitch: Float) = queueManager.setPlaybackPitch(pitch)

    fun setSkipSilence(enabled: Boolean) = queueManager.setSkipSilence(enabled)

    fun setCrossfadeSeconds(seconds: Int) = queueManager.setCrossfadeSeconds(seconds)

    fun setVolumeNormalization(enabled: Boolean) = queueManager.setVolumeNormalization(enabled)

    fun setAutoplayEnabled(enabled: Boolean) = queueManager.setAutoplayEnabled(enabled)

    fun setSmartShuffleEnabled(enabled: Boolean) = queueManager.setSmartShuffleEnabled(enabled)

    fun setAbLoopStart() = queueManager.setAbLoopStart()

    fun setAbLoopEnd() = queueManager.setAbLoopEnd()

    fun clearAbLoop() = queueManager.clearAbLoop()

    fun setRememberAudioForCurrentTrack(remember: Boolean) =
        queueManager.setRememberAudioForCurrentTrack(remember)

    fun resetAudioTuning() = queueManager.resetAudioTuning()

    fun dismissError() = queueManager.dismissError()

    fun playYoutubeVideo(video: YoutubeVideo, queue: List<YoutubeVideo> = emptyList(), resumePositionMs: Long = 0L) =
        queueManager.playYoutubeVideo(video, queue, resumePositionMs)

    fun attachVideoTextureView(textureView: TextureView?) =
        queueManager.attachVideoTextureView(textureView)

    fun setVideoMaxHeight(maxHeight: Int) =
        queueManager.setVideoMaxHeight(maxHeight)

    fun setVideoCodecPreference(codec: VideoCodecPreference) =
        queueManager.setVideoCodecPreference(codec)

    fun selectVideoAudioTrack(trackId: String?) =
        queueManager.selectVideoAudioTrack(trackId)

    fun selectVideoCaptionTrack(caption: VideoCaptionTrack?) =
        queueManager.selectVideoCaptionTrack(caption)

    fun setVideoLoopEnabled(enabled: Boolean) =
        queueManager.setVideoLoopEnabled(enabled)

    fun setAppInForeground(inForeground: Boolean) =
        queueManager.setAppInForeground(inForeground)

    class Factory(private val queueManager: QueuePlaybackManager) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            PlayerViewModel(queueManager) as T
    }
}
