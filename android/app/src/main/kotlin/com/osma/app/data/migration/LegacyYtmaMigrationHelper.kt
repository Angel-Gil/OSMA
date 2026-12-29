package com.osma.app.data.migration

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Log
import com.osma.app.constants.PlaybackConstants

data class DetectedBackupFile(
    val uri: Uri,
    val displayName: String,
    val lastModifiedMs: Long
)

data class LegacyYtmaStatus(
    val isInstalled: Boolean,
    val preservedDownloadsCount: Int,
    val autoDetectedBackup: DetectedBackupFile?
)

/**
 * Detecta la instalación previa de YTMA (`com.ytma.app`), cuenta descargas conservadas en
 * almacenamiento compartido, localiza respaldos JSON y lanza la desinstalación asistida.
 */
object LegacyYtmaMigrationHelper {

    const val LEGACY_YTMA_PACKAGE = "com.ytma.app"

    private val AUDIO_EXTENSIONS = setOf("mp3", "m4a", "opus", "webm")

    fun inspectStatus(context: Context): LegacyYtmaStatus = LegacyYtmaStatus(
        isInstalled = isLegacyYtmaInstalled(context),
        preservedDownloadsCount = countLegacyYtmaDownloads(context),
        autoDetectedBackup = findLatestLegacyBackup(context)
    )

    fun isLegacyYtmaInstalled(context: Context): Boolean = runCatching {
        val pm = context.packageManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageInfo(LEGACY_YTMA_PACKAGE, PackageManager.PackageInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(LEGACY_YTMA_PACKAGE, 0)
        }
        true
    }.getOrDefault(false)

    fun countLegacyYtmaDownloads(context: Context): Int {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return 0
        var count = 0
        runCatching {
            context.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                arrayOf(MediaStore.Audio.Media.DISPLAY_NAME),
                "${MediaStore.Audio.Media.RELATIVE_PATH} LIKE ?",
                arrayOf("%Music/YTMA%"),
                null
            )?.use { cursor ->
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
                while (cursor.moveToNext()) {
                    val ext = cursor.getString(nameCol).orEmpty().substringAfterLast('.', "").lowercase()
                    if (ext in AUDIO_EXTENSIONS) count++
                }
            }
        }
        runCatching {
            context.contentResolver.query(
                MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                arrayOf(MediaStore.Downloads.DISPLAY_NAME),
                "${MediaStore.Downloads.RELATIVE_PATH} LIKE ?",
                arrayOf("%Download/YTMA%"),
                null
            )?.use { cursor ->
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Downloads.DISPLAY_NAME)
                while (cursor.moveToNext()) {
                    val ext = cursor.getString(nameCol).orEmpty().substringAfterLast('.', "").lowercase()
                    if (ext in AUDIO_EXTENSIONS) count++
                }
            }
        }
        return count
    }

    fun findLatestLegacyBackup(context: Context): DetectedBackupFile? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        return runCatching {
            val projection = arrayOf(
                MediaStore.Downloads._ID,
                MediaStore.Downloads.DISPLAY_NAME,
                MediaStore.Downloads.DATE_MODIFIED
            )
            context.contentResolver.query(
                MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                projection,
                "${MediaStore.Downloads.DISPLAY_NAME} LIKE ? OR ${MediaStore.Downloads.DISPLAY_NAME} LIKE ?",
                arrayOf("ytma_respaldo%.json", "%ytma%respaldo%.json"),
                "${MediaStore.Downloads.DATE_MODIFIED} DESC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Downloads._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Downloads.DISPLAY_NAME)
                val modCol = cursor.getColumnIndexOrThrow(MediaStore.Downloads.DATE_MODIFIED)
                while (cursor.moveToNext()) {
                    val uri = Uri.withAppendedPath(
                        MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                        cursor.getLong(idCol).toString()
                    )
                    val name = cursor.getString(nameCol).orEmpty()
                    val readable = runCatching {
                        context.contentResolver.openInputStream(uri)?.use { true } ?: false
                    }.getOrDefault(false)
                    if (readable) {
                        return@use DetectedBackupFile(
                            uri = uri,
                            displayName = name,
                            lastModifiedMs = cursor.getLong(modCol) * 1000L
                        )
                    }
                }
                null
            }
        }.onFailure { error ->
            Log.w(PlaybackConstants.LOG_TAG, "No se pudo buscar respaldo previo de YTMA", error)
        }.getOrNull()
    }

    fun launchUninstallLegacyYtma(context: Context): Boolean = runCatching {
        val intent = Intent(Intent.ACTION_DELETE, Uri.parse("package:$LEGACY_YTMA_PACKAGE")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        true
    }.onFailure { error ->
        Log.w(PlaybackConstants.LOG_TAG, "No se pudo lanzar la desinstalación de YTMA", error)
    }.getOrDefault(false)

    fun launchLegacyYtmaApp(context: Context): Boolean = runCatching {
        val intent = context.packageManager.getLaunchIntentForPackage(LEGACY_YTMA_PACKAGE)
            ?.apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
            ?: return@runCatching false
        context.startActivity(intent)
        true
    }.getOrDefault(false)
}
