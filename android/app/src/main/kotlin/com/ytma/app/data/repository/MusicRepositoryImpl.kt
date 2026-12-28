package com.ytma.app.data.repository

import com.ytma.app.constants.PlaybackConstants
import com.ytma.app.data.ffi.RustMusicDataSource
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import java.util.concurrent.ConcurrentHashMap

class MusicRepositoryImpl(
    private val remoteDataSource: RustMusicDataSource
) : MusicRepository {

    private data class CachedStream(
        val streamInfo: StreamInfo,
        val cachedAtMs: Long
    )

    // Alcance propio para que la cancelacion de una llamada rapida no aborte resoluciones compartidas.
    private val repoScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val streamCache = ConcurrentHashMap<String, CachedStream>()
    private val inFlightStreams = ConcurrentHashMap<String, Deferred<StreamInfo>>()

    override suspend fun getHomeFeed(chipParams: String?): HomeFeed =
        remoteDataSource.getHomeFeed(chipParams)

    override suspend fun search(query: String): SearchResults =
        remoteDataSource.search(query)

    override suspend fun searchFiltered(query: String, filter: SearchFilter): SearchResults =
        remoteDataSource.searchFiltered(query, filter)

    override suspend fun searchSuggestions(query: String): List<String> =
        remoteDataSource.searchSuggestions(query)

    override suspend fun getArtistDetail(browseId: String): ArtistDetail =
        remoteDataSource.getArtistDetail(browseId)

    override suspend fun getCollection(browseId: String): CollectionDetail =
        remoteDataSource.getCollection(browseId)

    override suspend fun getRadioQueue(videoId: String): List<Track> =
        remoteDataSource.getRadioQueue(videoId)

    override suspend fun resolveStream(videoId: String, forceRefresh: Boolean): StreamInfo =
        resolveCoalesced(cacheKey = videoId, forceRefresh = forceRefresh) {
            remoteDataSource.resolveStream(videoId)
        }

    override suspend fun resolveTrackStream(
        track: Track,
        quality: AudioQuality,
        forceRefresh: Boolean
    ): StreamInfo {
        val cacheKey = "${track.id}_${quality.storageKey}"
        return resolveCoalesced(cacheKey = cacheKey, forceRefresh = forceRefresh) {
            remoteDataSource.resolveStreamForTrack(track, quality)
        }
    }

    private suspend fun resolveCoalesced(
        cacheKey: String,
        forceRefresh: Boolean,
        fetcher: suspend () -> StreamInfo
    ): StreamInfo {
        if (!forceRefresh) {
            val cached = streamCache[cacheKey]
            val ageMs = System.currentTimeMillis() - (cached?.cachedAtMs ?: 0L)
            if (cached != null && ageMs < PlaybackConstants.STREAM_CACHE_TTL_MS) {
                return cached.streamInfo
            }
            inFlightStreams[cacheKey]?.let { existing ->
                if (existing.isActive) return existing.await()
            }
        }
        val created = repoScope.async {
            val resolved = fetcher()
            streamCache[cacheKey] = CachedStream(resolved, System.currentTimeMillis())
            resolved
        }
        val winner = if (forceRefresh) {
            inFlightStreams.put(cacheKey, created)?.cancel()
            created
        } else {
            val prior = inFlightStreams.putIfAbsent(cacheKey, created)
            if (prior != null && prior.isActive) {
                created.cancel()
                prior
            } else {
                if (prior != null) inFlightStreams[cacheKey] = created
                created
            }
        }
        winner.invokeOnCompletion {
            inFlightStreams.remove(cacheKey, winner)
        }
        return winner.await()
    }

    override fun reportStreamRefused(videoId: String, sourceType: StreamSourceType) {
        streamCache.entries.removeIf { (key, _) -> key == videoId || key.startsWith("${videoId}_") }
        inFlightStreams.entries.removeIf { (key, job) ->
            val match = key == videoId || key.startsWith("${videoId}_")
            if (match) job.cancel()
            match
        }
        if (sourceType == StreamSourceType.VISION_OS_PROGRESSIVE) {
            // Al confirmarse el corte de 1 MiB, invalidar otros progresivos cacheados.
            streamCache.entries.removeIf { (_, entry) ->
                entry.streamInfo.sourceType == StreamSourceType.VISION_OS_PROGRESSIVE
            }
        }
        remoteDataSource.reportStreamRefused(videoId, sourceType)
    }

    override fun resetNetworkState() {
        streamCache.clear()
        inFlightStreams.values.forEach { it.cancel() }
        inFlightStreams.clear()
        remoteDataSource.resetNetworkState()
    }

    override fun setCookieSession(cookie: String?): Boolean {
        streamCache.clear()
        inFlightStreams.values.forEach { it.cancel() }
        inFlightStreams.clear()
        return remoteDataSource.setCookieSession(cookie)
    }

    override fun isSignedIn(): Boolean = remoteDataSource.isSignedIn()

    override suspend fun getAccountProfile(): AccountProfile? = remoteDataSource.getAccountProfile()

    override suspend fun getLikedSongs(): List<Track> = remoteDataSource.getLikedSongs()

    override suspend fun getSavedPlaylists(): List<CollectionSummary> = remoteDataSource.getSavedPlaylists()

    override suspend fun getSavedAlbums(): List<CollectionSummary> = remoteDataSource.getSavedAlbums()

    override suspend fun setTrackLike(videoId: String, liked: Boolean) =
        remoteDataSource.setTrackLike(videoId, liked)

    override fun recordHistory(track: Track) = remoteDataSource.recordHistory(track)

    override suspend fun getHistory(): List<Track> = remoteDataSource.getHistory()

    override fun clearHistory() = remoteDataSource.clearHistory()

    override fun getRecapSummary(windowDays: Int?): RecapSummary =
        remoteDataSource.getRecapSummary(windowDays)

    override suspend fun exportLocalBackupJson(): String =
        remoteDataSource.exportLocalBackupJson()

    override suspend fun importLocalBackupJson(rawJson: String): BackupImportSummary =
        remoteDataSource.importLocalBackupJson(rawJson)

    override fun toggleLocalLike(track: Track): Boolean = remoteDataSource.toggleLocalLike(track)

    override fun getLocalLikes(): List<Track> = remoteDataSource.getLocalLikes()

    override fun getLocalPlaylists(): List<LocalPlaylist> = remoteDataSource.getLocalPlaylists()

    override fun getLocalPlaylist(playlistId: String): LocalPlaylist? =
        remoteDataSource.getLocalPlaylist(playlistId)

    override fun createLocalPlaylist(title: String): LocalPlaylist? =
        remoteDataSource.createLocalPlaylist(title)

    override fun renameLocalPlaylist(playlistId: String, title: String): Boolean =
        remoteDataSource.renameLocalPlaylist(playlistId, title)

    override fun deleteLocalPlaylist(playlistId: String): Boolean =
        remoteDataSource.deleteLocalPlaylist(playlistId)

    override fun addTrackToLocalPlaylist(playlistId: String, track: Track): Boolean =
        remoteDataSource.addTrackToLocalPlaylist(playlistId, track)

    override fun removeTrackFromLocalPlaylist(playlistId: String, videoId: String): Boolean =
        remoteDataSource.removeTrackFromLocalPlaylist(playlistId, videoId)

    override suspend fun getLyrics(
        videoId: String,
        title: String,
        artist: String,
        durationSeconds: Int?
    ): LyricsData = remoteDataSource.getLyrics(videoId, title, artist, durationSeconds)

    override suspend fun getSkipSegments(videoId: String, durationSeconds: Int?): List<SkipSegment> =
        remoteDataSource.getSkipSegments(videoId, durationSeconds)

    override suspend fun prepareAndTagDownload(filePath: String, track: Track): TaggedDownloadMetadata =
        remoteDataSource.prepareAndTagDownload(filePath, track)

    override suspend fun encodePcmToMp3File(
        pcmPath: String,
        mp3Path: String,
        sampleRate: Int,
        channels: Int,
        quality: AudioQuality
    ) = remoteDataSource.encodePcmToMp3File(pcmPath, mp3Path, sampleRate, channels, quality)
}
