package com.osma.app.data.repository

import com.osma.app.domain.model.AccountProfile
import com.osma.app.domain.model.ArtistDetail
import com.osma.app.domain.model.AudioQuality
import com.osma.app.domain.model.BackupImportSummary
import com.osma.app.domain.model.CollectionDetail
import com.osma.app.domain.model.CollectionSummary
import com.osma.app.domain.model.HomeFeed
import com.osma.app.domain.model.LocalPlaylist
import com.osma.app.domain.model.LyricsData
import com.osma.app.domain.model.RecapSummary
import com.osma.app.domain.model.SearchFilter
import com.osma.app.domain.model.SearchResults
import com.osma.app.domain.model.SkipSegment
import com.osma.app.domain.model.StreamInfo
import com.osma.app.domain.model.StreamSourceType
import com.osma.app.domain.model.TaggedDownloadMetadata
import com.osma.app.domain.model.Track
import com.osma.app.domain.model.VideoCodecPreference
import com.osma.app.domain.model.VideoStreamInfo
import com.osma.app.domain.model.VideoSubtitleCue
import com.osma.app.domain.model.YoutubeFeed
import com.osma.app.domain.model.YoutubeVideo

interface MusicRepository {
    suspend fun getHomeFeed(chipParams: String? = null): HomeFeed
    suspend fun search(query: String): SearchResults
    suspend fun searchFiltered(query: String, filter: SearchFilter): SearchResults
    suspend fun searchSuggestions(query: String): List<String>
    suspend fun getArtistDetail(browseId: String): ArtistDetail
    suspend fun getCollection(browseId: String): CollectionDetail
    suspend fun getRadioQueue(videoId: String): List<Track>
    suspend fun resolveStream(videoId: String, forceRefresh: Boolean = false): StreamInfo
    suspend fun resolveTrackStream(track: Track, quality: AudioQuality, forceRefresh: Boolean = false): StreamInfo
    fun reportStreamRefused(videoId: String, sourceType: StreamSourceType)
    fun resetNetworkState()
    fun setPreferTopicAudio(enabled: Boolean)
    suspend fun resolveTopicTrack(track: Track): Track

    fun setCookieSession(cookie: String?): Boolean
    fun isSignedIn(): Boolean
    suspend fun getAccountProfile(): AccountProfile?
    suspend fun getLikedSongs(): List<Track>
    suspend fun getSavedPlaylists(): List<CollectionSummary>
    suspend fun getSavedAlbums(): List<CollectionSummary>
    suspend fun setTrackLike(videoId: String, liked: Boolean)
    fun recordHistory(track: Track)
    suspend fun getHistory(): List<Track>
    fun clearHistory()
    fun getRecapSummary(windowDays: Int?): RecapSummary
    suspend fun exportLocalBackupJson(): String
    suspend fun importLocalBackupJson(rawJson: String): BackupImportSummary
    fun toggleLocalLike(track: Track): Boolean
    fun getLocalLikes(): List<Track>
    fun getLocalPlaylists(): List<LocalPlaylist>
    fun getLocalPlaylist(playlistId: String): LocalPlaylist?
    fun createLocalPlaylist(title: String): LocalPlaylist?
    fun renameLocalPlaylist(playlistId: String, title: String): Boolean
    fun deleteLocalPlaylist(playlistId: String): Boolean
    fun addTrackToLocalPlaylist(playlistId: String, track: Track): Boolean
    fun removeTrackFromLocalPlaylist(playlistId: String, videoId: String): Boolean
    suspend fun getLyrics(videoId: String, title: String, artist: String, durationSeconds: Int?): LyricsData
    suspend fun getSkipSegments(videoId: String, durationSeconds: Int?): List<SkipSegment>
    suspend fun prepareAndTagDownload(filePath: String, track: Track): TaggedDownloadMetadata
    suspend fun encodePcmToMp3File(
        pcmPath: String,
        mp3Path: String,
        sampleRate: Int,
        channels: Int,
        quality: AudioQuality
    )
    suspend fun getYoutubeHome(chipParams: String? = null): YoutubeFeed
    suspend fun searchYoutube(query: String): List<YoutubeVideo>
    suspend fun getYoutubeRelated(videoId: String): List<YoutubeVideo>
    suspend fun resolveVideoStream(videoId: String, maxHeight: Int): VideoStreamInfo
    suspend fun resolveVideoStreamWithOptions(
        videoId: String,
        maxHeight: Int,
        codec: VideoCodecPreference,
        preferredAudioTrackId: String?
    ): VideoStreamInfo
    suspend fun fetchVideoSubtitles(baseUrl: String): List<VideoSubtitleCue>
    suspend fun resolveVideoDownloadStream(videoId: String, maxHeight: Int): VideoStreamInfo
}
