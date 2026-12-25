package com.ytma.app.data.ffi

import com.ytma.app.domain.model.AccountProfile
import com.ytma.app.domain.model.ArtistDetail
import com.ytma.app.domain.model.AudioQuality
import com.ytma.app.domain.model.BackupImportSummary
import com.ytma.app.domain.model.CollectionDetail
import com.ytma.app.domain.model.CollectionSummary
import com.ytma.app.domain.model.CollectionType
import com.ytma.app.domain.model.EntityReference
import com.ytma.app.domain.model.HomeChip
import com.ytma.app.domain.model.HomeFeed
import com.ytma.app.domain.model.HomeShelf
import com.ytma.app.domain.model.LocalPlaylist
import com.ytma.app.domain.model.LyricLine
import com.ytma.app.domain.model.LyricWord
import com.ytma.app.domain.model.LyricsData
import com.ytma.app.domain.model.LyricsSyncType
import com.ytma.app.domain.model.RecapArtistStat
import com.ytma.app.domain.model.RecapSummary
import com.ytma.app.domain.model.RecapTrackStat
import com.ytma.app.domain.model.SearchFilter
import com.ytma.app.domain.model.SearchResults
import com.ytma.app.domain.model.SkipSegment
import com.ytma.app.domain.model.StreamInfo
import com.ytma.app.domain.model.StreamSourceType
import com.ytma.app.domain.model.TaggedDownloadMetadata
import com.ytma.app.domain.model.ThumbnailImage
import com.ytma.app.domain.model.Track
import uniffi.ytm_ffi.FfiAccountProfile
import uniffi.ytm_ffi.FfiArtistDetail
import uniffi.ytm_ffi.FfiAudioQuality
import uniffi.ytm_ffi.FfiBackupImportSummary
import uniffi.ytm_ffi.FfiCollectionDetail
import uniffi.ytm_ffi.FfiCollectionKind
import uniffi.ytm_ffi.FfiCollectionSummary
import uniffi.ytm_ffi.FfiEntityLink
import uniffi.ytm_ffi.FfiHomeChip
import uniffi.ytm_ffi.FfiHomeFeed
import uniffi.ytm_ffi.FfiHomeShelf
import uniffi.ytm_ffi.FfiLocalPlaylist
import uniffi.ytm_ffi.FfiLyricLine
import uniffi.ytm_ffi.FfiLyricWord
import uniffi.ytm_ffi.FfiLyricsSyncMode
import uniffi.ytm_ffi.FfiRecapSummary
import uniffi.ytm_ffi.FfiResolvedStream
import uniffi.ytm_ffi.FfiSearchFilter
import uniffi.ytm_ffi.FfiSearchResults
import uniffi.ytm_ffi.FfiSkipSegment
import uniffi.ytm_ffi.FfiStreamSourceKind
import uniffi.ytm_ffi.FfiTaggedDownloadMetadata
import uniffi.ytm_ffi.FfiThumbnail
import uniffi.ytm_ffi.FfiTrackItem
import uniffi.ytm_ffi.FfiTrackLyrics

fun FfiThumbnail.toDomain(): ThumbnailImage = ThumbnailImage(
    url = url,
    width = width.toInt(),
    height = height.toInt()
)

fun FfiEntityLink.toDomain(): EntityReference = EntityReference(
    name = name,
    browseId = browseId
)

fun FfiTrackItem.toDomain(): Track = Track(
    id = videoId,
    title = title,
    artists = artists.map { it.toDomain() },
    album = album?.toDomain(),
    durationSeconds = durationSeconds?.toInt(),
    thumbnails = thumbnails.map { it.toDomain() },
    isExplicit = isExplicit
)

fun FfiCollectionKind.toDomain(): CollectionType = when (this) {
    FfiCollectionKind.ALBUM -> CollectionType.ALBUM
    FfiCollectionKind.PLAYLIST -> CollectionType.PLAYLIST
    FfiCollectionKind.ARTIST -> CollectionType.ARTIST
    FfiCollectionKind.MIX -> CollectionType.MIX
}

fun FfiCollectionSummary.toDomain(): CollectionSummary = CollectionSummary(
    browseId = browseId,
    playlistId = playlistId,
    title = title,
    subtitle = subtitle,
    type = kind.toDomain(),
    thumbnails = thumbnails.map { it.toDomain() }
)

fun FfiHomeChip.toDomain(): HomeChip = HomeChip(title = title, params = params)

fun FfiHomeShelf.toDomain(): HomeShelf = HomeShelf(
    title = title,
    tracks = tracks.map { it.toDomain() },
    collections = collections.map { it.toDomain() }
)

fun FfiHomeFeed.toDomain(): HomeFeed = HomeFeed(
    chips = chips.map { it.toDomain() },
    shelves = shelves.map { it.toDomain() },
    continuation = continuation
)

fun FfiSearchResults.toDomain(): SearchResults = SearchResults(
    tracks = tracks.map { it.toDomain() },
    collections = collections.map { it.toDomain() }
)

fun FfiCollectionDetail.toDomain(): CollectionDetail = CollectionDetail(
    summary = summary.toDomain(),
    description = description,
    tracks = tracks.map { it.toDomain() }
)

fun AudioQuality.toFfi(): FfiAudioQuality = when (this) {
    AudioQuality.LOW -> FfiAudioQuality.LOW
    AudioQuality.NORMAL -> FfiAudioQuality.NORMAL
    AudioQuality.HIGH -> FfiAudioQuality.HIGH
}

fun FfiLocalPlaylist.toDomain(): LocalPlaylist = LocalPlaylist(
    id = id,
    title = title,
    tracks = tracks.map { it.toDomain() },
    createdAtSecs = createdAtSecs.toLong()
)

fun FfiStreamSourceKind.toDomain(): StreamSourceType = when (this) {
    FfiStreamSourceKind.VISION_OS_PROGRESSIVE -> StreamSourceType.VISION_OS_PROGRESSIVE
    FfiStreamSourceKind.VISION_OS_HLS -> StreamSourceType.VISION_OS_HLS
    FfiStreamSourceKind.IOS_APP_PROGRESSIVE -> StreamSourceType.IOS_APP_PROGRESSIVE
    FfiStreamSourceKind.IOS_APP_HLS -> StreamSourceType.IOS_APP_HLS
    FfiStreamSourceKind.ANDROID_APP_PROGRESSIVE -> StreamSourceType.ANDROID_APP_PROGRESSIVE
    FfiStreamSourceKind.IOS_PRODUCER_PROGRESSIVE -> StreamSourceType.IOS_PRODUCER_PROGRESSIVE
    FfiStreamSourceKind.IOS_PRODUCER_HLS -> StreamSourceType.IOS_PRODUCER_HLS
}

fun StreamSourceType.toFfi(): FfiStreamSourceKind = when (this) {
    StreamSourceType.VISION_OS_PROGRESSIVE -> FfiStreamSourceKind.VISION_OS_PROGRESSIVE
    StreamSourceType.VISION_OS_HLS -> FfiStreamSourceKind.VISION_OS_HLS
    StreamSourceType.IOS_APP_PROGRESSIVE -> FfiStreamSourceKind.IOS_APP_PROGRESSIVE
    StreamSourceType.IOS_APP_HLS -> FfiStreamSourceKind.IOS_APP_HLS
    StreamSourceType.ANDROID_APP_PROGRESSIVE -> FfiStreamSourceKind.ANDROID_APP_PROGRESSIVE
    StreamSourceType.IOS_PRODUCER_PROGRESSIVE -> FfiStreamSourceKind.IOS_PRODUCER_PROGRESSIVE
    StreamSourceType.IOS_PRODUCER_HLS -> FfiStreamSourceKind.IOS_PRODUCER_HLS
    StreamSourceType.OFFLINE_DOWNLOAD, StreamSourceType.TEMP_PRELOADED -> FfiStreamSourceKind.VISION_OS_PROGRESSIVE
}

fun FfiResolvedStream.toDomain(): StreamInfo = StreamInfo(
    videoId = videoId,
    url = url,
    userAgent = userAgent,
    isHls = isHls,
    sourceType = sourceKind.toDomain(),
    mimeType = mimeType,
    itag = itag.toInt(),
    bitrateBps = bitrateBps?.toLong(),
    contentLength = contentLength?.toLong(),
    durationMs = durationMs.toLong(),
    loudnessDb = loudnessDb
)

fun Track.toFfi(): FfiTrackItem = FfiTrackItem(
    videoId = id,
    title = title,
    artists = artists.map { FfiEntityLink(name = it.name, browseId = it.browseId) },
    album = album?.let { FfiEntityLink(name = it.name, browseId = it.browseId) },
    durationSeconds = durationSeconds?.toUInt(),
    thumbnails = thumbnails.map { FfiThumbnail(it.url, it.width.toUInt(), it.height.toUInt()) },
    isExplicit = isExplicit
)

fun FfiAccountProfile.toDomain(): AccountProfile = AccountProfile(
    name = name,
    handle = handle,
    avatarUrl = avatarUrl
)

fun FfiLyricsSyncMode.toDomain(): LyricsSyncType = when (this) {
    FfiLyricsSyncMode.SYLLABLE -> LyricsSyncType.SYLLABLE
    FfiLyricsSyncMode.WORD -> LyricsSyncType.WORD
    FfiLyricsSyncMode.LINE -> LyricsSyncType.LINE
    FfiLyricsSyncMode.PLAIN -> LyricsSyncType.PLAIN
    FfiLyricsSyncMode.UNAVAILABLE -> LyricsSyncType.UNAVAILABLE
}

fun SearchFilter.toFfi(): FfiSearchFilter = when (this) {
    SearchFilter.ALL -> FfiSearchFilter.ALL
    SearchFilter.SONGS -> FfiSearchFilter.SONGS
    SearchFilter.ALBUMS -> FfiSearchFilter.ALBUMS
    SearchFilter.PLAYLISTS -> FfiSearchFilter.PLAYLISTS
    SearchFilter.ARTISTS -> FfiSearchFilter.ARTISTS
}

fun FfiArtistDetail.toDomain(): ArtistDetail = ArtistDetail(
    browseId = browseId,
    name = name,
    subtitle = subtitle,
    description = description,
    thumbnails = thumbnails.map { it.toDomain() },
    radioPlaylistId = radioPlaylistId,
    topSongs = topSongs.map { it.toDomain() },
    albums = albums.map { it.toDomain() },
    singles = singles.map { it.toDomain() }
)

fun FfiRecapSummary.toDomain(): RecapSummary = RecapSummary(
    totalPlays = totalPlays.toInt(),
    totalMinutes = totalMinutes.toLong(),
    topTracks = topTracks.map {
        RecapTrackStat(
            track = it.track.toDomain(),
            playCount = it.playCount.toInt(),
            totalSeconds = it.totalSeconds.toLong()
        )
    },
    topArtists = topArtists.map {
        RecapArtistStat(
            name = it.name,
            browseId = it.browseId,
            thumbnailUrl = it.thumbnailUrl,
            playCount = it.playCount.toInt(),
            totalSeconds = it.totalSeconds.toLong()
        )
    }
)

fun FfiBackupImportSummary.toDomain(): BackupImportSummary = BackupImportSummary(
    likesAdded = likesAdded.toInt(),
    playlistsAdded = playlistsAdded.toInt(),
    historyAdded = historyAdded.toInt()
)

fun FfiLyricWord.toDomain(): LyricWord = LyricWord(
    startMs = startMs.toLong(),
    endMs = endMs.toLong(),
    text = text
)

fun FfiLyricLine.toDomain(): LyricLine = LyricLine(
    startMs = startMs.toLong(),
    endMs = endMs.toLong(),
    text = text,
    words = words.map { it.toDomain() },
    isInstrumental = isInstrumental
)

fun FfiTrackLyrics.toDomain(): LyricsData = LyricsData(
    provider = provider,
    syncType = syncMode.toDomain(),
    lines = lines.map { it.toDomain() }
)

fun FfiSkipSegment.toDomain(): SkipSegment = SkipSegment(
    startMs = startMs.toLong(),
    endMs = endMs.toLong(),
    category = category
)

fun FfiTaggedDownloadMetadata.toDomain(): TaggedDownloadMetadata = TaggedDownloadMetadata(
    fileStem = fileStem,
    title = title,
    artistsDisplay = artistsDisplay,
    album = album,
    releaseYear = releaseYear?.toInt(),
    genre = genre
)
