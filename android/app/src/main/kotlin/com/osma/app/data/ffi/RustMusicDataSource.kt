package com.osma.app.data.ffi

import com.osma.app.domain.model.AccountProfile
import com.osma.app.domain.model.AppException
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import uniffi.ytm_ffi.FfiException
import uniffi.ytm_ffi.FfiYtmClient
import java.io.File

/**
 * Envuelve el cliente UniFFI ejecutando todas las llamadas bloqueantes en Dispatchers.IO.
 */
class RustMusicDataSource(
    cacheDir: File,
    languageTag: String,
    countryCode: String
) {
    private val nativeClient: FfiYtmClient = FfiYtmClient(
        cacheDir = cacheDir.absolutePath,
        hl = languageTag,
        gl = countryCode
    )

    suspend fun getHomeFeed(chipParams: String?): HomeFeed = runFfiCall {
        nativeClient.getHomeFeed(chipParams).toDomain()
    }

    suspend fun search(query: String): SearchResults = runFfiCall {
        nativeClient.search(query).toDomain()
    }

    suspend fun searchFiltered(query: String, filter: SearchFilter): SearchResults = runFfiCall {
        nativeClient.searchFiltered(query, filter.toFfi()).toDomain()
    }

    suspend fun searchSuggestions(query: String): List<String> = runFfiCall {
        nativeClient.searchSuggestions(query)
    }

    suspend fun getArtistDetail(browseId: String): ArtistDetail = runFfiCall {
        nativeClient.getArtistDetail(browseId).toDomain()
    }

    suspend fun getCollection(browseId: String): CollectionDetail = runFfiCall {
        nativeClient.getCollection(browseId).toDomain()
    }

    suspend fun getRadioQueue(videoId: String): List<Track> = runFfiCall {
        nativeClient.getRadioQueue(videoId).map { it.toDomain() }
    }

    suspend fun resolveStream(videoId: String): StreamInfo = runFfiCall {
        nativeClient.resolveStream(videoId).toDomain()
    }

    suspend fun resolveStreamForTrack(track: Track, quality: AudioQuality): StreamInfo = runFfiCall {
        nativeClient.resolveStreamForTrack(track.id, track.title, track.artistDisplay, quality.toFfi()).toDomain()
    }

    fun reportStreamRefused(videoId: String, sourceType: StreamSourceType) {
        nativeClient.reportStreamRefused(videoId, sourceType.toFfi())
    }

    fun resetNetworkState() {
        nativeClient.resetNetworkState()
    }

    fun setCookieSession(cookie: String?): Boolean =
        nativeClient.setCookieSession(cookie)

    fun isSignedIn(): Boolean = nativeClient.isSignedIn()

    fun setPreferTopicAudio(enabled: Boolean) {
        nativeClient.setPreferTopicAudio(enabled)
    }

    suspend fun resolveTopicTrack(track: Track): Track = runFfiCall {
        nativeClient.resolveTopicTrack(track.toFfi()).toDomain()
    }

    suspend fun getAccountProfile(): AccountProfile? = runFfiCall {
        nativeClient.getAccountProfile()?.toDomain()
    }

    suspend fun getLikedSongs(): List<Track> = runFfiCall {
        nativeClient.getLikedSongs().map { it.toDomain() }
    }

    suspend fun getSavedPlaylists(): List<CollectionSummary> = runFfiCall {
        nativeClient.getSavedPlaylists().map { it.toDomain() }
    }

    suspend fun getSavedAlbums(): List<CollectionSummary> = runFfiCall {
        nativeClient.getSavedAlbums().map { it.toDomain() }
    }

    suspend fun setTrackLike(videoId: String, liked: Boolean) = runFfiCall {
        nativeClient.setTrackLike(videoId, liked)
    }

    fun recordHistory(track: Track) {
        nativeClient.recordHistory(track.toFfi())
    }

    suspend fun getHistory(): List<Track> = runFfiCall {
        nativeClient.getHistory().map { it.toDomain() }
    }

    fun clearHistory() {
        nativeClient.clearHistory()
    }

    fun getRecapSummary(windowDays: Int?): RecapSummary =
        nativeClient.getRecapSummary(windowDays?.toUInt()).toDomain()

    suspend fun exportLocalBackupJson(): String = runFfiCall {
        nativeClient.exportLocalBackupJson()
    }

    suspend fun importLocalBackupJson(rawJson: String): BackupImportSummary = runFfiCall {
        nativeClient.importLocalBackupJson(rawJson).toDomain()
    }

    fun toggleLocalLike(track: Track): Boolean = nativeClient.toggleLocalLike(track.toFfi())

    fun getLocalLikes(): List<Track> = nativeClient.getLocalLikes().map { it.toDomain() }

    fun getLocalPlaylists(): List<LocalPlaylist> = nativeClient.getLocalPlaylists().map { it.toDomain() }

    fun getLocalPlaylist(playlistId: String): LocalPlaylist? = nativeClient.getLocalPlaylist(playlistId)?.toDomain()

    fun createLocalPlaylist(title: String): LocalPlaylist? = nativeClient.createLocalPlaylist(title)?.toDomain()

    fun renameLocalPlaylist(playlistId: String, title: String): Boolean = nativeClient.renameLocalPlaylist(playlistId, title)

    fun deleteLocalPlaylist(playlistId: String): Boolean = nativeClient.deleteLocalPlaylist(playlistId)

    fun addTrackToLocalPlaylist(playlistId: String, track: Track): Boolean =
        nativeClient.addTrackToLocalPlaylist(playlistId, track.toFfi())

    fun removeTrackFromLocalPlaylist(playlistId: String, videoId: String): Boolean =
        nativeClient.removeTrackFromLocalPlaylist(playlistId, videoId)

    suspend fun getLyrics(
        videoId: String,
        title: String,
        artist: String,
        durationSeconds: Int?
    ): LyricsData = runFfiCall {
        nativeClient.getLyrics(videoId, title, artist, durationSeconds?.toUInt()).toDomain()
    }

    suspend fun getSkipSegments(videoId: String, durationSeconds: Int?): List<SkipSegment> = runFfiCall {
        nativeClient.getSkipSegments(videoId, durationSeconds?.toUInt()).map { it.toDomain() }
    }

    suspend fun prepareAndTagDownload(filePath: String, track: Track): TaggedDownloadMetadata = runFfiCall {
        nativeClient.prepareAndTagDownload(filePath, track.toFfi()).toDomain()
    }

    suspend fun encodePcmToMp3File(
        pcmPath: String,
        mp3Path: String,
        sampleRate: Int,
        channels: Int,
        quality: AudioQuality
    ) = runFfiCall {
        nativeClient.encodePcmToMp3File(pcmPath, mp3Path, sampleRate.toUInt(), channels.toUByte(), quality.toFfi())
    }

    suspend fun getYoutubeHome(chipParams: String?): YoutubeFeed = runFfiCall {
        nativeClient.getYoutubeHome(chipParams).toDomain()
    }

    suspend fun searchYoutube(query: String): List<YoutubeVideo> = runFfiCall {
        nativeClient.searchYoutube(query).map { it.toDomain() }
    }

    suspend fun getYoutubeRelated(videoId: String): List<YoutubeVideo> = runFfiCall {
        nativeClient.getYoutubeRelated(videoId).map { it.toDomain() }
    }

    suspend fun resolveVideoStream(videoId: String, maxHeight: Int): VideoStreamInfo = runFfiCall {
        nativeClient.resolveVideoStream(videoId, maxHeight.coerceAtLeast(0).toUInt()).toDomain()
    }

    suspend fun resolveVideoStreamWithOptions(
        videoId: String,
        maxHeight: Int,
        codec: VideoCodecPreference,
        preferredAudioTrackId: String?
    ): VideoStreamInfo = runFfiCall {
        nativeClient.resolveVideoStreamWithOptions(
            videoId = videoId,
            maxHeight = maxHeight.coerceAtLeast(0).toUInt(),
            codec = codec.toFfi(),
            preferredAudioTrackId = preferredAudioTrackId
        ).toDomain()
    }

    suspend fun fetchVideoSubtitles(baseUrl: String): List<VideoSubtitleCue> = runFfiCall {
        nativeClient.fetchVideoSubtitles(baseUrl).map { it.toDomain() }
    }

    suspend fun resolveVideoDownloadStream(videoId: String, maxHeight: Int): VideoStreamInfo = runFfiCall {
        nativeClient.resolveVideoDownloadStream(videoId, maxHeight.coerceAtLeast(0).toUInt()).toDomain()
    }

    private suspend fun <T> runFfiCall(block: () -> T): T = withContext(Dispatchers.IO) {
        try {
            block()
        } catch (error: FfiException.Core) {
            throw when (error.code) {
                "NETWORK", "HTTP_STATUS" -> AppException.Network(error.detail, error)
                "STREAM_UNAVAILABLE" -> AppException.StreamUnavailable(error.detail, error)
                else -> AppException.Unexpected(error.detail, error)
            }
        } catch (error: Exception) {
            throw AppException.Unexpected(error.message ?: "Error al comunicar con Rust", error)
        }
    }
}
