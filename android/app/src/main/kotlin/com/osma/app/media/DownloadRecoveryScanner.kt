package com.osma.app.media

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.util.Log
import com.osma.app.constants.PlaybackConstants
import com.osma.app.domain.model.AudioQuality
import com.osma.app.domain.model.DownloadedTrack
import com.osma.app.domain.model.EntityReference
import com.osma.app.domain.model.Track
import java.io.File

/**
 * Recupera descargas creadas antes de actualizar la app (indice antiguo `osma_downloads`,
 * carpeta `Música/OSMA` en MediaStore y carpeta SAF personalizada).
 */
object DownloadRecoveryScanner {

    private val AUDIO_EXTENSIONS = setOf("mp3", "m4a", "opus", "webm")

    fun recoverMissingEntries(
        context: Context,
        existing: List<DownloadedTrack>,
        legacyIndexFile: File,
        configuredTreeUri: String?,
        readTrackFromLegacyJson: (org.json.JSONObject) -> Track
    ): List<DownloadedTrack> {
        val byUri = LinkedHashMap<String, DownloadedTrack>()
        existing.forEach { byUri[it.localUri] = it }
        val knownIds = existing.map { it.track.id }.toMutableSet()

        if (legacyIndexFile.exists()) {
            runCatching {
                val array = org.json.JSONArray(legacyIndexFile.readText(Charsets.UTF_8))
                for (i in 0 until array.length()) {
                    val item = array.getJSONObject(i)
                    val uri = item.getString("localUri")
                    if (uri in byUri || !DownloadStorageTarget.exists(context, uri)) continue
                    val track = readTrackFromLegacyJson(item.getJSONObject("track"))
                    byUri[uri] = DownloadedTrack(
                        track = track,
                        quality = AudioQuality.fromStorageKey(item.optString("quality")),
                        localUri = uri,
                        isHls = item.optBoolean("isHls", false),
                        sizeBytes = item.optLong("sizeBytes", 0L),
                        downloadedAtMs = item.optLong("downloadedAtMs", System.currentTimeMillis()),
                        fileName = item.optString("fileName", track.title),
                        displayFolder = item.optString("displayFolder", DownloadStorageTarget.DEFAULT_FOLDER_LABEL)
                    )
                    knownIds.add(track.id)
                }
            }.onFailure { error ->
                Log.w(PlaybackConstants.LOG_TAG, "No se pudo migrar índice previo", error)
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            scanMediaStore(context, byUri, knownIds)
            scanMediaStoreDownloads(context, byUri, knownIds)
        }
        if (!configuredTreeUri.isNullOrBlank()) {
            scanSafTree(context, configuredTreeUri, byUri, knownIds)
        }
        return byUri.values.sortedByDescending { it.downloadedAtMs }
    }

    private fun scanMediaStore(
        context: Context,
        byUri: MutableMap<String, DownloadedTrack>,
        knownIds: MutableSet<String>
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.DISPLAY_NAME,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.SIZE,
            MediaStore.Audio.Media.DATE_ADDED,
            MediaStore.Audio.Media.RELATIVE_PATH
        )
        runCatching {
            context.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                projection,
                "${MediaStore.Audio.Media.RELATIVE_PATH} LIKE ? OR ${MediaStore.Audio.Media.RELATIVE_PATH} LIKE ?",
                arrayOf("%Music/OSMA%", "%Music/YTMA%"),
                "${MediaStore.Audio.Media.DATE_ADDED} DESC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
                val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
                val relPathCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.RELATIVE_PATH)

                while (cursor.moveToNext()) {
                    val uri = Uri.withAppendedPath(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, cursor.getLong(idCol).toString()).toString()
                    if (uri in byUri) continue
                    val displayName = cursor.getString(nameCol).orEmpty()
                    val ext = displayName.substringAfterLast('.', "").lowercase()
                    if (ext !in AUDIO_EXTENSIONS) continue
                    val id = "recovered_${displayName.hashCode()}"
                    if (!knownIds.add(id)) continue
                    val title = cursor.getString(titleCol)?.takeIf { it.isNotBlank() }
                        ?: displayName.substringBeforeLast('.')
                    val artist = cursor.getString(artistCol)?.takeIf { it.isNotBlank() && it != "<unknown>" }
                        ?: "Artista desconocido"
                    val relPath = cursor.getString(relPathCol).orEmpty()
                    val folderLabel = if (relPath.contains("YTMA", ignoreCase = true)) {
                        "Música/YTMA (conservada)"
                    } else {
                        DownloadStorageTarget.DEFAULT_FOLDER_LABEL
                    }
                    byUri[uri] = DownloadedTrack(
                        track = Track(
                            id = id,
                            title = title,
                            artists = artist.split(',').map { EntityReference(it.trim(), null) },
                            album = null,
                            durationSeconds = (cursor.getLong(durationCol) / 1000L).toInt().takeIf { it > 0 },
                            thumbnails = emptyList(),
                            isExplicit = false
                        ),
                        quality = AudioQuality.HIGH,
                        localUri = uri,
                        isHls = false,
                        sizeBytes = cursor.getLong(sizeCol),
                        downloadedAtMs = cursor.getLong(dateCol) * 1000L,
                        fileName = displayName,
                        displayFolder = folderLabel
                    )
                }
            }
        }.onFailure { error ->
            Log.w(PlaybackConstants.LOG_TAG, "No se pudo escanear MediaStore OSMA/YTMA", error)
        }
    }

    private fun scanMediaStoreDownloads(
        context: Context,
        byUri: MutableMap<String, DownloadedTrack>,
        knownIds: MutableSet<String>
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        val projection = arrayOf(
            MediaStore.Downloads._ID,
            MediaStore.Downloads.DISPLAY_NAME,
            MediaStore.Downloads.SIZE,
            MediaStore.Downloads.DATE_ADDED,
            MediaStore.Downloads.RELATIVE_PATH
        )
        runCatching {
            context.contentResolver.query(
                MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                projection,
                "${MediaStore.Downloads.RELATIVE_PATH} LIKE ? OR ${MediaStore.Downloads.RELATIVE_PATH} LIKE ?",
                arrayOf("%Download/OSMA%", "%Download/YTMA%"),
                "${MediaStore.Downloads.DATE_ADDED} DESC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Downloads._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Downloads.DISPLAY_NAME)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Downloads.SIZE)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Downloads.DATE_ADDED)
                val relPathCol = cursor.getColumnIndexOrThrow(MediaStore.Downloads.RELATIVE_PATH)
                while (cursor.moveToNext()) {
                    val uri = Uri.withAppendedPath(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cursor.getLong(idCol).toString()).toString()
                    if (uri in byUri) continue
                    val displayName = cursor.getString(nameCol).orEmpty()
                    val ext = displayName.substringAfterLast('.', "").lowercase()
                    if (ext !in AUDIO_EXTENSIONS) continue
                    val id = "recovered_dl_${displayName.hashCode()}"
                    if (!knownIds.add(id)) continue
                    val base = displayName.substringBeforeLast('.')
                    val title = base.substringBefore(" - ").ifBlank { base }
                    val artistPart = base.substringAfter(" - ", "Artista desconocido")
                    val relPath = cursor.getString(relPathCol).orEmpty()
                    val folderLabel = if (relPath.contains("YTMA", ignoreCase = true)) {
                        "Descargas/YTMA (conservada)"
                    } else {
                        "Descargas/OSMA"
                    }
                    byUri[uri] = DownloadedTrack(
                        track = Track(
                            id = id,
                            title = title,
                            artists = artistPart.split(',').map { EntityReference(it.trim(), null) },
                            album = null,
                            durationSeconds = null,
                            thumbnails = emptyList(),
                            isExplicit = false
                        ),
                        quality = AudioQuality.HIGH,
                        localUri = uri,
                        isHls = false,
                        sizeBytes = cursor.getLong(sizeCol),
                        downloadedAtMs = cursor.getLong(dateCol) * 1000L,
                        fileName = displayName,
                        displayFolder = folderLabel
                    )
                }
            }
        }.onFailure { error ->
            Log.w(PlaybackConstants.LOG_TAG, "No se pudo escanear Descargas/OSMA-YTMA", error)
        }
    }

    private fun scanSafTree(
        context: Context,
        treeUriString: String,
        byUri: MutableMap<String, DownloadedTrack>,
        knownIds: MutableSet<String>
    ) {
        runCatching {
            val treeUri = Uri.parse(treeUriString)
            val parentId = DocumentsContract.getTreeDocumentId(treeUri)
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentId)
            val projection = arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_SIZE,
                DocumentsContract.Document.COLUMN_LAST_MODIFIED
            )
            context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val sizeCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_SIZE)
                val modCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_LAST_MODIFIED)

                while (cursor.moveToNext()) {
                    val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, cursor.getString(idCol))
                    val uriStr = docUri.toString()
                    if (uriStr in byUri) continue
                    val displayName = cursor.getString(nameCol).orEmpty()
                    val ext = displayName.substringAfterLast('.', "").lowercase()
                    if (ext !in AUDIO_EXTENSIONS) continue
                    val id = "recovered_saf_${displayName.hashCode()}"
                    if (!knownIds.add(id)) continue

                    val retriever = MediaMetadataRetriever()
                    val (title, artist, durationSec) = runCatching {
                        retriever.setDataSource(context, docUri)
                        Triple(
                            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE),
                            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST),
                            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()?.div(1000L)?.toInt()
                        )
                    }.getOrDefault(Triple(null, null, null)).also { runCatching { retriever.release() } }

                    byUri[uriStr] = DownloadedTrack(
                        track = Track(
                            id = id,
                            title = title?.takeIf { it.isNotBlank() } ?: displayName.substringBeforeLast('.'),
                            artists = (artist?.takeIf { it.isNotBlank() } ?: "Artista desconocido")
                                .split(',').map { EntityReference(it.trim(), null) },
                            album = null,
                            durationSeconds = durationSec?.takeIf { it > 0 },
                            thumbnails = emptyList(),
                            isExplicit = false
                        ),
                        quality = AudioQuality.HIGH,
                        localUri = uriStr,
                        isHls = false,
                        sizeBytes = cursor.getLong(sizeCol),
                        downloadedAtMs = cursor.getLong(modCol),
                        fileName = displayName,
                        displayFolder = DownloadStorageTarget.describeTargetFolder(treeUriString)
                    )
                }
            }
        }.onFailure { error ->
            Log.w(PlaybackConstants.LOG_TAG, "No se pudo escanear carpeta SAF", error)
        }
    }
}
