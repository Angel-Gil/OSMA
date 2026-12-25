package com.ytma.app.media

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import android.util.Log
import com.ytma.app.constants.PlaybackConstants
import com.ytma.app.domain.model.EntityReference
import com.ytma.app.domain.model.StreamInfo
import com.ytma.app.domain.model.StreamSourceType
import com.ytma.app.domain.model.ThumbnailImage
import com.ytma.app.domain.model.Track
import java.util.concurrent.ConcurrentHashMap

/**
 * Escanea archivos de audio locales guardados en el dispositivo via `MediaStore.Audio`.
 */
object DeviceAudioScanner {
    const val DEVICE_TRACK_PREFIX = "device_"
    private const val MIN_DURATION_MS = 15_000L
    private val ALBUM_ART_BASE: Uri = Uri.parse("content://media/external/audio/albumart")
    private val uriCache = ConcurrentHashMap<String, Pair<String, Long>>()

    fun isDeviceTrack(trackId: String): Boolean = trackId.startsWith(DEVICE_TRACK_PREFIX)

    fun scan(context: Context): List<Track> = runCatching {
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DURATION
        )
        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0 AND ${MediaStore.Audio.Media.DURATION} >= ?"
        val selectionArgs = arrayOf(MIN_DURATION_MS.toString())
        val sortOrder = "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC"

        val results = mutableListOf<Track>()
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

            while (cursor.moveToNext()) {
                val mediaId = cursor.getLong(idIdx)
                val trackId = "$DEVICE_TRACK_PREFIX$mediaId"
                val contentUri = ContentUris.withAppendedId(
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                    mediaId
                ).toString()
                val title = cursor.getString(titleIdx)?.trim().orEmpty()
                if (title.isEmpty()) continue
                val artist = cursor.getString(artistIdx)?.takeIf { it.isNotBlank() && it != "<unknown>" }
                    ?: "Desconocido"
                val album = cursor.getString(albumIdx)?.takeIf { it.isNotBlank() && it != "<unknown>" }
                val albumId = cursor.getLong(albumIdIdx)
                val durationMs = cursor.getLong(durationIdx).coerceAtLeast(0L)
                val artworkUri = if (albumId > 0L) {
                    ContentUris.withAppendedId(ALBUM_ART_BASE, albumId).toString()
                } else {
                    null
                }
                uriCache[trackId] = contentUri to durationMs
                results += Track(
                    id = trackId,
                    title = title,
                    artists = listOf(EntityReference(artist, null)),
                    album = album?.let { EntityReference(it, null) },
                    durationSeconds = (durationMs / 1000L).toInt().takeIf { it > 0 },
                    thumbnails = artworkUri?.let { listOf(ThumbnailImage(it, 512, 512)) }.orEmpty(),
                    isExplicit = false
                )
            }
        }
        results
    }.onFailure { error ->
        Log.w(PlaybackConstants.LOG_TAG, "No se pudo escanear musica del dispositivo", error)
    }.getOrDefault(emptyList())

    fun findStream(trackId: String): StreamInfo? {
        if (!isDeviceTrack(trackId)) return null
        val cached = uriCache[trackId]
        val uri = cached?.first ?: run {
            val numericId = trackId.removePrefix(DEVICE_TRACK_PREFIX).toLongOrNull() ?: return null
            ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, numericId).toString()
        }
        val durationMs = cached?.second ?: 0L
        return StreamInfo(
            videoId = trackId,
            url = uri,
            userAgent = "YTMA/DeviceMedia",
            isHls = false,
            sourceType = StreamSourceType.OFFLINE_DOWNLOAD,
            mimeType = "audio/mpeg",
            itag = 0,
            bitrateBps = null,
            contentLength = null,
            durationMs = durationMs,
            loudnessDb = null
        )
    }
}
