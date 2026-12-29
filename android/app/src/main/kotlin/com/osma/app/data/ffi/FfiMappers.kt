package com.osma.app.data.ffi

import com.osma.app.domain.model.AccountProfile
import com.osma.app.domain.model.ArtistDetail
import com.osma.app.domain.model.AudioQuality
import com.osma.app.domain.model.BackupImportSummary
import com.osma.app.domain.model.CollectionDetail
import com.osma.app.domain.model.CollectionSummary
import com.osma.app.domain.model.CollectionType
import com.osma.app.domain.model.EntityReference
import com.osma.app.domain.model.HomeChip
import com.osma.app.domain.model.HomeFeed
import com.osma.app.domain.model.HomeShelf
import com.osma.app.domain.model.LocalPlaylist
import com.osma.app.domain.model.LyricLine
import com.osma.app.domain.model.LyricWord
import com.osma.app.domain.model.LyricsData
import com.osma.app.domain.model.LyricsSyncType
import com.osma.app.domain.model.RecapArtistStat
import com.osma.app.domain.model.RecapSummary
import com.osma.app.domain.model.RecapTrackStat
import com.osma.app.domain.model.SearchFilter
import com.osma.app.domain.model.SearchResults
import com.osma.app.domain.model.SkipSegment
import com.osma.app.domain.model.StreamInfo
import com.osma.app.domain.model.StreamSourceType
import com.osma.app.domain.model.TaggedDownloadMetadata
import com.osma.app.domain.model.ThumbnailImage
import com.osma.app.domain.model.Track
import com.osma.app.domain.model.VideoAudioTrackOption
import com.osma.app.domain.model.VideoCaptionTrack
import com.osma.app.domain.model.VideoCodecPreference
import com.osma.app.domain.model.VideoStreamInfo
import com.osma.app.domain.model.VideoSubtitleCue
import com.osma.app.domain.model.YoutubeFeed
import com.osma.app.domain.model.YoutubeVideo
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
import uniffi.ytm_ffi.FfiResolvedVideoStream
import uniffi.ytm_ffi.FfiSearchFilter
import uniffi.ytm_ffi.FfiSearchResults
import uniffi.ytm_ffi.FfiSkipSegment
import uniffi.ytm_ffi.FfiStreamSourceKind
import uniffi.ytm_ffi.FfiTaggedDownloadMetadata
import uniffi.ytm_ffi.FfiThumbnail
import uniffi.ytm_ffi.FfiTrackItem
import uniffi.ytm_ffi.FfiTrackLyrics
import uniffi.ytm_ffi.FfiVideoAudioTrackOption
import uniffi.ytm_ffi.FfiVideoCaptionTrack
import uniffi.ytm_ffi.FfiVideoCodecPreference
import uniffi.ytm_ffi.FfiVideoSubtitleCue
import uniffi.ytm_ffi.FfiYoutubeFeed
import uniffi.ytm_ffi.FfiYoutubeVideoItem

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
    isExplicit = isExplicit,
    isTopicAudio = isTopicAudio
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
    isExplicit = isExplicit,
    isTopicAudio = isTopicAudio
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

fun VideoCodecPreference.toFfi(): FfiVideoCodecPreference = when (this) {
    VideoCodecPreference.AUTO -> FfiVideoCodecPreference.AUTO
    VideoCodecPreference.AV1 -> FfiVideoCodecPreference.AV1
    VideoCodecPreference.VP9 -> FfiVideoCodecPreference.VP9
    VideoCodecPreference.AVC -> FfiVideoCodecPreference.AVC
}

fun FfiVideoAudioTrackOption.toDomain(): VideoAudioTrackOption = VideoAudioTrackOption(
    id = id,
    displayName = displayName,
    languageCode = languageCode,
    isOriginal = isOriginal,
    isDefault = isDefault
)

fun FfiVideoCaptionTrack.toDomain(): VideoCaptionTrack = VideoCaptionTrack(
    languageCode = languageCode,
    name = name,
    baseUrl = baseUrl,
    isAutoGenerated = isAutoGenerated
)

fun FfiVideoSubtitleCue.toDomain(): VideoSubtitleCue = VideoSubtitleCue(
    startMs = startMs.toLong(),
    endMs = endMs.toLong(),
    text = text
)

fun FfiResolvedVideoStream.toDomain(): VideoStreamInfo = VideoStreamInfo(
    videoId = videoId,
    url = url,
    audioUrl = audioUrl,
    userAgent = userAgent,
    isHls = isHls,
    width = width.toInt(),
    height = height.toInt(),
    mimeType = mimeType,
    contentLength = contentLength?.toLong(),
    audioContentLength = audioContentLength?.toLong(),
    durationMs = durationMs.toLong(),
    loudnessDb = loudnessDb,
    videoCodec = videoCodec,
    availableCodecs = availableCodecs,
    audioTracks = audioTracks.map { it.toDomain() },
    selectedAudioTrackId = selectedAudioTrackId,
    captionTracks = captionTracks.map { it.toDomain() }
)

fun FfiYoutubeVideoItem.toDomain(): YoutubeVideo = YoutubeVideo(
    id = videoId,
    title = title,
    channelName = channelName,
    channelId = channelId,
    viewsText = viewsText,
    publishedText = publishedText,
    durationSeconds = durationSeconds?.toInt(),
    durationText = durationText,
    thumbnails = thumbnails.map { it.toDomain() }
)

fun FfiYoutubeFeed.toDomain(): YoutubeFeed = YoutubeFeed(
    chips = chips.map { HomeChip(it.title, it.params) },
    videos = videos.map { it.toDomain() }
)
