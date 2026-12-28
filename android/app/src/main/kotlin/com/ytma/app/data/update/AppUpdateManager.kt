package com.ytma.app.data.update

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.ytma.app.R
import com.ytma.app.constants.PlaybackConstants
import com.ytma.app.domain.model.ApkIntegrityVerifier
import com.ytma.app.domain.model.AppUpdateInfo
import com.ytma.app.domain.model.AppVersionComparator
import com.ytma.app.domain.model.UpdateDownloadState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Consulta los Releases de GitHub al abrir la app desde cero y envia una notificacion
 * del sistema si existe un tag superior a la version instalada (ej. `v0.1.1` > `0.1.0`).
 */
class AppUpdateManager(context: Context) {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val coldStartChecked = AtomicBoolean(false)

    val currentVersion: String = resolveInstalledVersion()

    private val _availableUpdate = MutableStateFlow<AppUpdateInfo?>(null)
    val availableUpdate: StateFlow<AppUpdateInfo?> = _availableUpdate.asStateFlow()

    private val _checkStatusMessage = MutableStateFlow<String?>(null)
    val checkStatusMessage: StateFlow<String?> = _checkStatusMessage.asStateFlow()

    private val _downloadState = MutableStateFlow<UpdateDownloadState>(UpdateDownloadState.Idle)
    val downloadState: StateFlow<UpdateDownloadState> = _downloadState.asStateFlow()

    fun checkForUpdateOnColdStart() {
        if (!coldStartChecked.compareAndSet(false, true)) return
        scope.launch { performCheck(isManual = false) }
    }

    fun checkNowManual() {
        scope.launch { performCheck(isManual = true) }
    }

    fun dismissUpdateDialog() {
        _availableUpdate.value = null
        if (_downloadState.value !is UpdateDownloadState.Downloading &&
            _downloadState.value !is UpdateDownloadState.Verifying
        ) {
            _downloadState.value = UpdateDownloadState.Idle
        }
    }

    fun clearStatusMessage() {
        _checkStatusMessage.value = null
    }

    fun downloadAndVerifyUpdate(info: AppUpdateInfo) {
        val currentState = _downloadState.value
        if (currentState is UpdateDownloadState.Downloading || currentState is UpdateDownloadState.Verifying) {
            return
        }
        val downloadUrl = info.apkDownloadUrl
        if (!ApkIntegrityVerifier.isAllowedDownloadUrl(downloadUrl)) {
            _downloadState.value = UpdateDownloadState.Error(
                "El lanzamiento no incluye un APK directo válido; ábrelo en GitHub."
            )
            return
        }
        scope.launch { executeApkDownload(info, downloadUrl!!) }
    }

    fun installDownloadedUpdate() {
        val ready = _downloadState.value as? UpdateDownloadState.ReadyToInstall ?: return
        val apkFile = File(ready.apkFilePath)
        if (!apkFile.isFile) {
            _downloadState.value = UpdateDownloadState.Error("El APK descargado ya no está disponible.")
            return
        }
        launchApkInstaller(apkFile)
    }

    private fun performCheck(isManual: Boolean) {
        val releaseJson = fetchLatestReleaseJson()
        if (releaseJson == null) {
            if (isManual) {
                _checkStatusMessage.value = "No se pudo comprobar actualizaciones en GitHub"
            }
            return
        }

        val tagName = releaseJson.optString("tag_name").trim()
        if (tagName.isEmpty()) return

        if (!AppVersionComparator.isNewerVersion(tagName, currentVersion)) {
            if (isManual) {
                _checkStatusMessage.value = "Ya tienes la última versión (v$currentVersion)"
            }
            return
        }

        val htmlUrl = releaseJson.optString("html_url")
            .ifBlank { "https://github.com/Angel-Gil/YTMA/releases/tag/$tagName" }
        val assets = releaseJson.optJSONArray("assets")
        val apkCandidate = pickBestApkAsset(assets)
        val sha256Url = pickSha256AssetUrl(assets)
        val info = AppUpdateInfo(
            latestTag = tagName,
            currentVersion = currentVersion,
            releaseTitle = releaseJson.optString("name").ifBlank { tagName },
            releaseNotes = releaseJson.optString("body").trim().take(500),
            releasePageUrl = htmlUrl,
            apkDownloadUrl = apkCandidate?.url,
            expectedSha256 = apkCandidate?.digestSha256,
            sha256AssetUrl = sha256Url
        )
        _availableUpdate.value = info
        postUpdateNotification(info)
    }

    private fun fetchLatestReleaseJson(): JSONObject? {
        val direct = fetchJsonString(PlaybackConstants.GITHUB_LATEST_RELEASE_URL)
        if (direct != null) {
            return runCatching { JSONObject(direct) }.getOrNull()
        }
        val listRaw = fetchJsonString(PlaybackConstants.GITHUB_RELEASES_LIST_URL) ?: return null
        return runCatching {
            val array = JSONArray(listRaw)
            (0 until array.length())
                .map { array.getJSONObject(it) }
                .firstOrNull { !it.optBoolean("draft", false) }
        }.getOrNull()
    }

    private fun fetchJsonString(urlString: String): String? {
        var connection: HttpURLConnection? = null
        return runCatching {
            connection = (URL(urlString).openConnection() as HttpURLConnection).apply {
                connectTimeout = PlaybackConstants.HTTP_CONNECT_TIMEOUT_MS
                readTimeout = PlaybackConstants.HTTP_READ_TIMEOUT_MS
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "YTMA-Android/$currentVersion")
            }
            val code = connection?.responseCode ?: return@runCatching null
            if (code !in 200..299) return@runCatching null
            connection?.inputStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
        }.onFailure { error ->
            Log.w(PlaybackConstants.LOG_TAG, "No se pudo consultar releases en GitHub", error)
        }.also {
            connection?.disconnect()
        }.getOrNull()
    }

    private data class ApkAssetCandidate(val url: String, val digestSha256: String?)

    private fun pickBestApkAsset(assets: JSONArray?): ApkAssetCandidate? {
        if (assets == null) return null
        val apkAssets = (0 until assets.length())
            .map { assets.getJSONObject(it) }
            .filter { it.optString("name").endsWith(".apk", ignoreCase = true) }
        val preferred = apkAssets.firstOrNull { it.optString("name").contains("release", ignoreCase = true) }
            ?: apkAssets.firstOrNull()
            ?: return null
        val url = preferred.optString("browser_download_url").takeIf { it.isNotBlank() } ?: return null
        val digest = ApkIntegrityVerifier.extractSha256Hex(preferred.optString("digest"))
        return ApkAssetCandidate(url = url, digestSha256 = digest)
    }

    private fun pickSha256AssetUrl(assets: JSONArray?): String? {
        if (assets == null) return null
        return (0 until assets.length())
            .map { assets.getJSONObject(it) }
            .firstOrNull { it.optString("name").endsWith(".sha256", ignoreCase = true) }
            ?.optString("browser_download_url")
            ?.takeIf { ApkIntegrityVerifier.isAllowedDownloadUrl(it) }
    }

    private fun executeApkDownload(info: AppUpdateInfo, downloadUrl: String) {
        val updatesDir = File(appContext.cacheDir, "app_updates").apply {
            if (exists()) deleteRecursively()
            mkdirs()
        }
        val apkFile = File(updatesDir, "ytma-update.apk")
        _downloadState.value = UpdateDownloadState.Downloading(0)

        var connection: HttpURLConnection? = null
        try {
            connection = (URL(downloadUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = PlaybackConstants.HTTP_CONNECT_TIMEOUT_MS
                readTimeout = 30_000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "YTMA-Android/$currentVersion")
            }
            val code = connection.responseCode
            if (code !in 200..299) {
                apkFile.delete()
                _downloadState.value = UpdateDownloadState.Error("Error al descargar el APK (HTTP $code).")
                return
            }

            val totalBytes = connection.contentLengthLong
            val digest = MessageDigest.getInstance("SHA-256")
            var downloadedBytes = 0L
            var lastReportedPct = -1

            connection.inputStream.use { input ->
                FileOutputStream(apkFile).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        digest.update(buffer, 0, read)
                        downloadedBytes += read
                        if (totalBytes > 0L) {
                            val pct = ((downloadedBytes * 100L) / totalBytes).toInt().coerceIn(0, 100)
                            if (pct != lastReportedPct) {
                                lastReportedPct = pct
                                _downloadState.value = UpdateDownloadState.Downloading(pct)
                            }
                        }
                    }
                }
            }

            _downloadState.value = UpdateDownloadState.Verifying
            val actualSha256 = digest.digest().joinToString("") { "%02x".format(it) }
            val expectedSha256 = info.expectedSha256
                ?: info.sha256AssetUrl?.let { fetchJsonString(it) }?.let(ApkIntegrityVerifier::extractSha256Hex)

            if (expectedSha256 != null && !ApkIntegrityVerifier.matchesSha256(actualSha256, expectedSha256)) {
                apkFile.delete()
                _downloadState.value = UpdateDownloadState.Error(
                    "La firma SHA-256 del APK no coincide. Descarga cancelada."
                )
                return
            }

            val archiveInfo = appContext.packageManager.getPackageArchiveInfo(apkFile.absolutePath, 0)
            if (archiveInfo == null || archiveInfo.packageName != appContext.packageName) {
                apkFile.delete()
                _downloadState.value = UpdateDownloadState.Error(
                    "El APK descargado no corresponde a YTMA."
                )
                return
            }

            _downloadState.value = UpdateDownloadState.ReadyToInstall(
                apkFilePath = apkFile.absolutePath,
                verifiedSha256 = expectedSha256 != null
            )
            launchApkInstaller(apkFile)
        } catch (error: Exception) {
            apkFile.delete()
            Log.w(PlaybackConstants.LOG_TAG, "Error descargando actualización APK", error)
            _downloadState.value = UpdateDownloadState.Error(
                "No se pudo completar la descarga. Puedes abrirla en el navegador."
            )
        } finally {
            connection?.disconnect()
        }
    }

    private fun launchApkInstaller(apkFile: File) {
        if (!appContext.packageManager.canRequestPackageInstalls()) {
            _checkStatusMessage.value = appContext.getString(R.string.update_permission_required)
            runCatching {
                val settingsIntent = Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${appContext.packageName}")
                ).apply { flags = Intent.FLAG_ACTIVITY_NEW_TASK }
                appContext.startActivity(settingsIntent)
            }
            return
        }
        runCatching {
            val apkUri = FileProvider.getUriForFile(
                appContext,
                "${appContext.packageName}.fileprovider",
                apkFile
            )
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(apkUri, "application/vnd.android.package-archive")
                flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK
            }
            appContext.startActivity(installIntent)
        }.onFailure { error ->
            Log.w(PlaybackConstants.LOG_TAG, "No se pudo lanzar el instalador de Android", error)
            _downloadState.value = UpdateDownloadState.Error(
                "No se pudo abrir el instalador del sistema."
            )
        }
    }

    private fun postUpdateNotification(info: AppUpdateInfo) {
        ensureNotificationChannel()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }
        val viewIntent = Intent(Intent.ACTION_VIEW, Uri.parse(info.targetOpenUrl)).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        val pendingIntent = PendingIntent.getActivity(
            appContext,
            PlaybackConstants.UPDATE_NOTIFICATION_ID,
            viewIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notification = NotificationCompat.Builder(appContext, PlaybackConstants.UPDATE_NOTIFICATION_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_music_note)
            .setContentTitle(appContext.getString(R.string.update_notification_title, info.latestTag))
            .setContentText(appContext.getString(R.string.update_notification_body, info.latestTag))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        runCatching {
            NotificationManagerCompat.from(appContext).notify(PlaybackConstants.UPDATE_NOTIFICATION_ID, notification)
        }.onFailure { error ->
            Log.w(PlaybackConstants.LOG_TAG, "No se pudo mostrar notificación de actualización", error)
        }
    }

    private fun ensureNotificationChannel() {
        val manager = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val channel = NotificationChannel(
            PlaybackConstants.UPDATE_NOTIFICATION_CHANNEL_ID,
            appContext.getString(R.string.update_channel_name),
            NotificationManager.IMPORTANCE_DEFAULT
        )
        manager.createNotificationChannel(channel)
    }

    @Suppress("DEPRECATION")
    private fun resolveInstalledVersion(): String = runCatching {
        val info = appContext.packageManager.getPackageInfo(appContext.packageName, 0)
        info.versionName?.takeIf { it.isNotBlank() } ?: "0.1.0"
    }.getOrDefault("0.1.0")
}
