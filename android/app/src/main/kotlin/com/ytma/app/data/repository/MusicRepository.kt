package com.ytma.app.data.repository

import com.ytma.app.domain.model.AccountProfile
import com.ytma.app.domain.model.ArtistDetail
import com.ytma.app.domain.model.AudioQuality
import com.ytma.app.domain.model.BackupImportSummary
import com.ytma.app.domain.model.CollectionDetail
import com.ytma.app.domain.model.CollectionSummary
import com.ytma.app.domain.model.HomeFeed
import com.ytma.app.domain.model.LocalPlaylist
import com.ytma.app.domain.model.LyricsData
import com.ytma.app.domain.model.RecapSummary
import com.ytma.app.domain.model.SearchFilter
import com.ytma.app.domain.model.SearchResults
import com.ytma.app.domain.model.SkipSegment
import com.ytma.app.domain.model.StreamInfo
import com.ytma.app.domain.model.StreamSourceType
import com.ytma.app.domain.model.TaggedDownloadMetadata
import com.ytma.app.domain.model.Track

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
}
