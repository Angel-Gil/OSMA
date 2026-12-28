package com.ytma.app.media

import android.content.ContentUris
import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Log
import com.ytma.app.constants.PlaybackConstants
import com.ytma.app.domain.model.EntityReference
import com.ytma.app.domain.model.LocalAudioItem
import com.ytma.app.domain.model.LocalLibraryFilter
import com.ytma.app.domain.model.LocalTrackTechnicalInfo
import com.ytma.app.domain.model.StreamInfo
import com.ytma.app.domain.model.StreamSourceType
import com.ytma.app.domain.model.ThumbnailImage
import com.ytma.app.domain.model.Track
import java.util.concurrent.ConcurrentHashMap

/**
 * Escanea archivos de audio locales (incluyendo FLAC, WAV, ALAC, OPUS, OGG, M4A y MP3)
 * con ruta de carpeta y MIME real para ExoPlayer.
 */
object DeviceAudioScanner {
    const val DEVICE_TRACK_PREFIX = "device_"
    private const val MIN_SCAN_DURATION_MS = 3_000L
    private val ALBUM_ART_BASE: Uri = Uri.parse("content://media/external/audio/albumart")

    private data class CachedDeviceStream(
        val uri: String,
        val durationMs: Long,
        val mimeType: String
    )

    private val streamCache = ConcurrentHashMap<String, CachedDeviceStream>()
    private val itemCache = ConcurrentHashMap<String, LocalAudioItem>()

    fun isDeviceTrack(trackId: String): Boolean = trackId.startsWith(DEVICE_TRACK_PREFIX)

    fun scan(context: Context): List<Track> = scanDetailed(context).map { it.track }

    @Suppress("DEPRECATION")
    fun scanDetailed(context: Context): List<LocalAudioItem> = runCatching {
        val useRelativePath = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
        val pathColumn = if (useRelativePath) {
            MediaStore.Audio.Media.RELATIVE_PATH
        } else {
            MediaStore.Audio.Media.DATA
        }
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.MIME_TYPE,
            MediaStore.Audio.Media.DISPLAY_NAME,
            MediaStore.Audio.Media.SIZE,
            pathColumn
        )
        // No filtramos por IS_MUSIC != 0 para no perder archivos FLAC/OPUS en ROMs restrictivas.
        val selection = "${MediaStore.Audio.Media.DURATION} >= ?"
        val selectionArgs = arrayOf(MIN_SCAN_DURATION_MS.toString())
        val sortOrder = "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC"

        val results = mutableListOf<LocalAudioItem>()
        context.contentResolver.query(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            projection,
            selection,
            selectionArgs,
            sortOrder
        )?.use { cursor ->
            val idIdx = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val titleIdx = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val artistIdx = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val albumIdx = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
            val albumIdIdx = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
            val durationIdx = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
            val mimeIdx = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.MIME_TYPE)
            val nameIdx = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
            val sizeIdx = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)
            val pathIdx = cursor.getColumnIndexOrThrow(pathColumn)

            while (cursor.moveToNext()) {
                val rawMime = cursor.getString(mimeIdx)
                val displayName = cursor.getString(nameIdx)
                if (!LocalLibraryFilter.isSupportedAudioFile(rawMime, displayName)) continue

                val mediaId = cursor.getLong(idIdx)
                val trackId = "$DEVICE_TRACK_PREFIX$mediaId"
                val contentUri = ContentUris.withAppendedId(
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                    mediaId
                ).toString()

                val rawTitle = cursor.getString(titleIdx)?.trim().orEmpty()
                val title = rawTitle.ifEmpty {
                    displayName?.substringBeforeLast('.')?.trim().orEmpty()
                }
                if (title.isEmpty()) continue

                val artist = cursor.getString(artistIdx)?.takeIf { it.isNotBlank() && it != "<unknown>" }
                    ?: "Desconocido"
                val album = cursor.getString(albumIdx)?.takeIf { it.isNotBlank() && it != "<unknown>" }
                val albumId = cursor.getLong(albumIdIdx)
                val durationMs = cursor.getLong(durationIdx).coerceAtLeast(0L)
                val sizeBytes = cursor.getLong(sizeIdx).coerceAtLeast(0L)
                val rawPath = cursor.getString(pathIdx)
                val folderRaw = if (useRelativePath) {
                    rawPath
                } else {
                    rawPath?.substringBeforeLast('/', "")
                }
                val folderPath = LocalLibraryFilter.normalizeFolderPath(folderRaw)
                val folderName = LocalLibraryFilter.folderDisplayName(folderPath)
                val (formatBadge, resolvedMime) = LocalLibraryFilter.detectAudioFormat(rawMime, displayName)
                val isLossless = LocalLibraryFilter.isLosslessFormat(formatBadge)
                val artworkUri = if (albumId > 0L) {
                    ContentUris.withAppendedId(ALBUM_ART_BASE, albumId).toString()
                } else {
                    null
                }

                streamCache[trackId] = CachedDeviceStream(
                    uri = contentUri,
                    durationMs = durationMs,
                    mimeType = resolvedMime
                )
                val track = Track(
                    id = trackId,
                    title = title,
                    artists = listOf(EntityReference(artist, null)),
                    album = album?.let { EntityReference(it, null) },
                    durationSeconds = (durationMs / 1000L).toInt().takeIf { it > 0 },
                    thumbnails = artworkUri?.let { listOf(ThumbnailImage(it, 512, 512)) }.orEmpty(),
                    isExplicit = false
                )
                val localItem = LocalAudioItem(
                    track = track,
                    contentUri = contentUri,
                    folderPath = folderPath,
                    folderName = folderName,
                    mimeType = resolvedMime,
                    formatBadge = formatBadge,
                    isLossless = isLossless,
                    fileSizeBytes = sizeBytes,
                    durationMs = durationMs,
                    displayName = displayName.orEmpty()
                )
                itemCache[trackId] = localItem
                results += localItem
            }
        }
        results
    }.onFailure { error ->
        Log.w(PlaybackConstants.LOG_TAG, "No se pudo escanear musica del dispositivo", error)
    }.getOrDefault(emptyList())

    fun findLocalItem(trackId: String): LocalAudioItem? = itemCache[trackId]

    fun inspectTechnicalDetails(context: Context, contentUri: String): LocalTrackTechnicalInfo {
        val uri = runCatching { Uri.parse(contentUri) }.getOrNull() ?: return LocalTrackTechnicalInfo()
        var codecMime: String? = null
        var sampleRateHz: Int? = null
        var channelCount: Int? = null
        var bitrateKbps: Int? = null

        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(context, uri, null)
            for (index in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(index)
                val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/", ignoreCase = true)) {
                    codecMime = mime
                    if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                        sampleRateHz = format.getInteger(MediaFormat.KEY_SAMPLE_RATE).takeIf { it > 0 }
                    }
                    if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                        channelCount = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT).takeIf { it > 0 }
                    }
                    if (format.containsKey(MediaFormat.KEY_BIT_RATE)) {
                        val bps = format.getInteger(MediaFormat.KEY_BIT_RATE)
                        if (bps > 0) bitrateKbps = (bps / 1000).coerceAtLeast(1)
                    }
                    break
                }
            }
        } catch (error: Exception) {
            Log.w(PlaybackConstants.LOG_TAG, "No se pudo leer MediaExtractor para $contentUri", error)
        } finally {
            runCatching { extractor.release() }
        }

        var albumArtist: String? = null
        var year: String? = null
        var genre: String? = null
        var composer: String? = null
        var trackNumber: String? = null
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            albumArtist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST)?.takeIf { it.isNotBlank() }
            year = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_YEAR)?.takeIf { it.isNotBlank() }
            genre = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_GENRE)?.takeIf { it.isNotBlank() }
            composer = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_COMPOSER)?.takeIf { it.isNotBlank() }
            trackNumber = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_CD_TRACK_NUMBER)?.takeIf { it.isNotBlank() }
            if (bitrateKbps == null) {
                val rawBitrate = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toLongOrNull()
                if (rawBitrate != null && rawBitrate > 0L) {
                    bitrateKbps = (rawBitrate / 1000L).toInt().coerceAtLeast(1)
                }
            }
        } catch (error: Exception) {
            Log.w(PlaybackConstants.LOG_TAG, "No se pudo leer MediaMetadataRetriever para $contentUri", error)
        } finally {
            runCatching { retriever.release() }
        }

        val codecLabel = codecMime?.let { LocalLibraryFilter.detectAudioFormat(it, null).first }
        return LocalTrackTechnicalInfo(
            codecLabel = codecLabel,
            sampleRateHz = sampleRateHz,
            channelCount = channelCount,
            bitrateKbps = bitrateKbps,
            albumArtist = albumArtist,
            year = year,
            genre = genre,
            composer = composer,
            trackNumber = trackNumber
        )
    }

    fun findStream(trackId: String): StreamInfo? {
        if (!isDeviceTrack(trackId)) return null
        val cached = streamCache[trackId]
        val uri = cached?.uri ?: run {
            val numericId = trackId.removePrefix(DEVICE_TRACK_PREFIX).toLongOrNull() ?: return null
            ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, numericId).toString()
        }
        val durationMs = cached?.durationMs ?: 0L
        val mimeType = cached?.mimeType ?: "audio/mpeg"
        return StreamInfo(
            videoId = trackId,
            url = uri,
            userAgent = "YTMA/DeviceMedia",
            isHls = false,
            sourceType = StreamSourceType.OFFLINE_DOWNLOAD,
            mimeType = mimeType,
            itag = 0,
            bitrateBps = null,
            contentLength = null,
            durationMs = durationMs,
            loudnessDb = null
        )
    }
}
