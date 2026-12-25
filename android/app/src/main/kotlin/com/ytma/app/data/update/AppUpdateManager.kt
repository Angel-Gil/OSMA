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
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.ytma.app.R
import com.ytma.app.constants.PlaybackConstants
import com.ytma.app.domain.model.AppUpdateInfo
import com.ytma.app.domain.model.AppVersionComparator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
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

    fun checkForUpdateOnColdStart() {
        if (!coldStartChecked.compareAndSet(false, true)) return
        scope.launch { performCheck(isManual = false) }
    }

    fun checkNowManual() {
        scope.launch { performCheck(isManual = true) }
    }

    fun dismissUpdateDialog() {
        _availableUpdate.value = null
    }

    fun clearStatusMessage() {
        _checkStatusMessage.value = null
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
        val info = AppUpdateInfo(
            latestTag = tagName,
            currentVersion = currentVersion,
            releaseTitle = releaseJson.optString("name").ifBlank { tagName },
            releaseNotes = releaseJson.optString("body").trim().take(500),
            releasePageUrl = htmlUrl,
            apkDownloadUrl = pickBestApkAssetUrl(releaseJson.optJSONArray("assets"))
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

    private fun pickBestApkAssetUrl(assets: JSONArray?): String? {
        if (assets == null) return null
        val apkAssets = (0 until assets.length())
            .map { assets.getJSONObject(it) }
            .filter { it.optString("name").endsWith(".apk", ignoreCase = true) }
        val preferred = apkAssets.firstOrNull { it.optString("name").contains("release", ignoreCase = true) }
            ?: apkAssets.firstOrNull()
        return preferred?.optString("browser_download_url")?.takeIf { it.isNotBlank() }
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
