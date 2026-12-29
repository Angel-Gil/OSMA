package com.osma.app.media

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.util.Log
import androidx.annotation.RequiresApi
import com.osma.app.constants.PlaybackConstants
import java.io.File
import java.io.IOException

data class SavedExportResult(
    val uriString: String,
    val fileName: String,
    val displayFolder: String,
    val sizeBytes: Long
)

/**
 * Exporta archivos descargados con cascada resiliente compatible con OEMs estrictos:
 * carpeta SAF (si fue elegida) → `Music/OSMA/` → `Download/OSMA/` → almacenamiento propio.
 */
object DownloadStorageTarget {

    const val DEFAULT_FOLDER_LABEL = "Música/OSMA"
    private const val DOWNLOADS_FALLBACK_LABEL = "Descargas/OSMA"
    private const val PRIVATE_FALLBACK_LABEL = "Música/OSMA (app)"

    fun describeTargetFolder(treeUriString: String?): String {
        if (treeUriString.isNullOrBlank()) return "$DEFAULT_FOLDER_LABEL (predeterminada)"
        return runCatching {
            val uri = Uri.parse(treeUriString)
            val docId = DocumentsContract.getTreeDocumentId(uri)
            val readable = docId.substringAfter(':', docId).ifBlank { docId }
            readable
        }.getOrDefault("Carpeta personalizada")
    }

    fun exportFile(
        context: Context,
        sourceFile: File,
        fileStem: String,
        extension: String,
        mimeType: String,
        treeUriString: String?
    ): SavedExportResult {
        val displayName = "$fileStem.$extension"
        if (!treeUriString.isNullOrBlank()) {
            val safSaved = exportToSafTree(context, sourceFile, displayName, mimeType, treeUriString)
            if (safSaved != null) return safSaved
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            exportToMediaStoreAudio(context, sourceFile, fileStem, extension, mimeType)?.let { return it }
            exportToMediaStoreDownloads(context, sourceFile, fileStem, extension, mimeType)?.let { return it }
        }
        return exportToLegacyMusicDir(context, sourceFile, displayName)
    }

    fun exportVideoFile(
        context: Context,
        sourceFile: File,
        fileStem: String,
        treeUriString: String?
    ): SavedExportResult {
        val displayName = "$fileStem.mp4"
        if (!treeUriString.isNullOrBlank()) {
            exportToSafTree(context, sourceFile, displayName, "video/mp4", treeUriString)?.let { return it }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            insertAndWriteMediaStore(
                context = context,
                collection = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY),
                sourceFile = sourceFile,
                fileStem = fileStem,
                extension = "mp4",
                mimeType = "video/mp4",
                relativePath = "${Environment.DIRECTORY_MOVIES}/OSMA/",
                folderLabel = "Películas/OSMA",
                markIsMusic = false
            )?.let { return it }
            exportToMediaStoreDownloads(context, sourceFile, fileStem, "mp4", "video/mp4")?.let { return it }
        }
        val baseDir = context.getExternalFilesDir(Environment.DIRECTORY_MOVIES) ?: context.filesDir
        val folder = File(baseDir, "OSMA").apply { mkdirs() }
        val destination = File(folder, displayName)
        sourceFile.copyTo(destination, overwrite = true)
        return SavedExportResult(
            uriString = Uri.fromFile(destination).toString(),
            fileName = displayName,
            displayFolder = "Películas/OSMA",
            sizeBytes = destination.length()
        )
    }

    fun exists(context: Context, uriString: String): Boolean {
        val uri = Uri.parse(uriString)
        return when (uri.scheme) {
            "content" -> runCatching {
                context.contentResolver.openFileDescriptor(uri, "r")?.use { true } ?: false
            }.getOrDefault(false)
            "file" -> uri.path?.let { File(it).exists() } ?: false
            else -> File(uriString).exists()
        }
    }

    fun delete(context: Context, uriString: String) {
        val uri = Uri.parse(uriString)
        runCatching {
            when (uri.scheme) {
                "content" -> {
                    if (DocumentsContract.isDocumentUri(context, uri)) {
                        DocumentsContract.deleteDocument(context.contentResolver, uri)
                    } else {
                        context.contentResolver.delete(uri, null, null)
                    }
                }
                "file" -> uri.path?.let { File(it).delete() }
                else -> File(uriString).delete()
            }
        }.onFailure { error ->
            Log.w(PlaybackConstants.LOG_TAG, "No se pudo borrar descarga $uriString", error)
        }
    }

    private fun exportToSafTree(
        context: Context,
        sourceFile: File,
        displayName: String,
        mimeType: String,
        treeUriString: String
    ): SavedExportResult? = runCatching {
        val resolver = context.contentResolver
        val treeUri = Uri.parse(treeUriString)
        val parentDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, parentDocId)
        val targetDocUri = DocumentsContract.createDocument(resolver, parentDocUri, mimeType, displayName)
            ?: return@runCatching null
        resolver.openOutputStream(targetDocUri, "wt")?.use { output ->
            sourceFile.inputStream().use { input -> input.copyTo(output) }
        } ?: throw IOException("OutputStream nulo en carpeta SAF")
        SavedExportResult(
            uriString = targetDocUri.toString(),
            fileName = displayName,
            displayFolder = describeTargetFolder(treeUriString),
            sizeBytes = sourceFile.length()
        )
    }.onFailure { error ->
        Log.w(PlaybackConstants.LOG_TAG, "Fallo SAF; usando respaldo MediaStore", error)
    }.getOrNull()

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun exportToMediaStoreAudio(
        context: Context,
        sourceFile: File,
        fileStem: String,
        extension: String,
        mimeType: String
    ): SavedExportResult? {
        val collection = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val relativePath = "${Environment.DIRECTORY_MUSIC}/OSMA/"
        return insertAndWriteMediaStore(
            context = context,
            collection = collection,
            sourceFile = sourceFile,
            fileStem = fileStem,
            extension = extension,
            mimeType = mimeType,
            relativePath = relativePath,
            folderLabel = DEFAULT_FOLDER_LABEL,
            markIsMusic = true
        )
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun exportToMediaStoreDownloads(
        context: Context,
        sourceFile: File,
        fileStem: String,
        extension: String,
        mimeType: String
    ): SavedExportResult? {
        val collection = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val relativePath = "${Environment.DIRECTORY_DOWNLOADS}/OSMA/"
        return insertAndWriteMediaStore(
            context = context,
            collection = collection,
            sourceFile = sourceFile,
            fileStem = fileStem,
            extension = extension,
            mimeType = mimeType,
            relativePath = relativePath,
            folderLabel = DOWNLOADS_FALLBACK_LABEL,
            markIsMusic = false
        )
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun insertAndWriteMediaStore(
        context: Context,
        collection: Uri,
        sourceFile: File,
        fileStem: String,
        extension: String,
        mimeType: String,
        relativePath: String,
        folderLabel: String,
        markIsMusic: Boolean
    ): SavedExportResult? {
        val resolver = context.contentResolver
        for (attempt in 1..3) {
            val candidateName = if (attempt == 1) "$fileStem.$extension" else "$fileStem ($attempt).$extension"
            var insertedUri: Uri? = null
            try {
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, candidateName)
                    put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                    put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                    if (markIsMusic) put(MediaStore.Audio.Media.IS_MUSIC, 1)
                }
                insertedUri = resolver.insert(collection, values)
                    ?: throw IOException("MediaStore.insert devolvió null para $candidateName")
                resolver.openOutputStream(insertedUri, "w")?.use { output ->
                    sourceFile.inputStream().use { input -> input.copyTo(output) }
                } ?: throw IOException("No se pudo abrir OutputStream en $insertedUri")
                val publishValues = ContentValues().apply {
                    put(MediaStore.MediaColumns.IS_PENDING, 0)
                }
                resolver.update(insertedUri, publishValues, null, null)
                return SavedExportResult(
                    uriString = insertedUri.toString(),
                    fileName = candidateName,
                    displayFolder = folderLabel,
                    sizeBytes = sourceFile.length()
                )
            } catch (error: Exception) {
                insertedUri?.let { uri -> runCatching { resolver.delete(uri, null, null) } }
                Log.w(PlaybackConstants.LOG_TAG, "Fallo MediaStore ($folderLabel, intento $attempt)", error)
            }
        }
        return null
    }

    private fun exportToLegacyMusicDir(
        context: Context,
        sourceFile: File,
        displayName: String
    ): SavedExportResult {
        val baseDir = context.getExternalFilesDir(Environment.DIRECTORY_MUSIC) ?: context.filesDir
        val folder = File(baseDir, "OSMA").apply { mkdirs() }
        val destination = File(folder, displayName)
        sourceFile.copyTo(destination, overwrite = true)
        return SavedExportResult(
            uriString = Uri.fromFile(destination).toString(),
            fileName = displayName,
            displayFolder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) PRIVATE_FALLBACK_LABEL else DEFAULT_FOLDER_LABEL,
            sizeBytes = destination.length()
        )
    }
}
