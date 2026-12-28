package com.ytma.app.data.scrobble

import android.util.Log
import com.ytma.app.constants.PlaybackConstants
import com.ytma.app.domain.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

/**
 * Reglas puras de scrobbling ListenBrainz sin dependencias Android (probables en JVM).
 */
object ListenBrainzProtocol {
    const val MIN_TRACK_DURATION_MS = 30_000L
    const val MAX_SCROBBLE_WAIT_MS = 240_000L
    private val VALID_TRUE_REGEX = Regex("\"valid\"\\s*:\\s*true", RegexOption.IGNORE_CASE)
    private val USER_NAME_REGEX = Regex("\"user_name\"\\s*:\\s*\"([^\"]+)\"")

    fun shouldScrobble(playedMs: Long, durationMs: Long): Boolean {
        if (durationMs < MIN_TRACK_DURATION_MS) return false
        val thresholdMs = minOf(durationMs / 2L, MAX_SCROBBLE_WAIT_MS)
        return playedMs >= thresholdMs
    }

    fun buildPayloadJson(
        listenType: String,
        artist: String,
        title: String,
        album: String?,
        listenedAtEpochSec: Long?
    ): String {
        val safeArtist = escapeJson(artist)
        val safeTitle = escapeJson(title)
        val releaseField = album?.takeIf { it.isNotBlank() }?.let {
            ""","release_name":"${escapeJson(it)}""""
        }.orEmpty()
        val listenedAtField = if (listenType == "single" && listenedAtEpochSec != null) {
            """"listened_at":$listenedAtEpochSec,"""
        } else {
            ""
        }
        return """{"listen_type":"$listenType","payload":[{${listenedAtField}"track_metadata":{"artist_name":"$safeArtist","track_name":"$safeTitle"$releaseField}}]}"""
    }

    fun parseValidateTokenUsername(responseJson: String): String? {
        if (!VALID_TRUE_REGEX.containsMatchIn(responseJson)) return null
        return USER_NAME_REGEX.find(responseJson)?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }
    }

    private fun escapeJson(raw: String): String = buildString(raw.length + 8) {
        raw.forEach { ch ->
            when (ch) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> if (ch < ' ') append(String.format("\\u%04x", ch.code)) else append(ch)
            }
        }
    }
}

/**
 * Cliente HTTPS opcional para ListenBrainz. Nunca registra el token del usuario en logs.
 */
object ListenBrainzScrobbler {
    private const val BASE_URL = "https://api.listenbrainz.org/1"
    private const val TIMEOUT_MS = 8_000

    suspend fun validateToken(token: String): Result<String> = withContext(Dispatchers.IO) {
        val cleanToken = token.trim()
        if (cleanToken.isEmpty()) return@withContext Result.failure(IllegalArgumentException("Token vacío"))
        runCatching {
            val connection = (URL("$BASE_URL/validate-token").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                setRequestProperty("Authorization", "Token $cleanToken")
            }
            try {
                val code = connection.responseCode
                val body = (if (code in 200..299) connection.inputStream else connection.errorStream)
                    ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                if (code !in 200..299) {
                    error("HTTP $code al validar el token")
                }
                ListenBrainzProtocol.parseValidateTokenUsername(body)
                    ?: error("Token inválido en ListenBrainz")
            } finally {
                connection.disconnect()
            }
        }
    }

    suspend fun submitPlayingNow(token: String, track: Track) {
        submitPayload(
            token = token,
            payloadJson = ListenBrainzProtocol.buildPayloadJson(
                listenType = "playing_now",
                artist = track.artistDisplay,
                title = track.title,
                album = track.album?.name,
                listenedAtEpochSec = null
            )
        )
    }

    suspend fun submitListen(token: String, track: Track, listenedAtEpochSec: Long) {
        submitPayload(
            token = token,
            payloadJson = ListenBrainzProtocol.buildPayloadJson(
                listenType = "single",
                artist = track.artistDisplay,
                title = track.title,
                album = track.album?.name,
                listenedAtEpochSec = listenedAtEpochSec
            )
        )
    }

    private suspend fun submitPayload(token: String, payloadJson: String) = withContext(Dispatchers.IO) {
        val cleanToken = token.trim()
        if (cleanToken.isEmpty()) return@withContext
        runCatching {
            val bytes = payloadJson.toByteArray(Charsets.UTF_8)
            val connection = (URL("$BASE_URL/submit-listens").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                setRequestProperty("Authorization", "Token $cleanToken")
                setRequestProperty("Content-Type", "application/json")
                setFixedLengthStreamingMode(bytes.size)
            }
            try {
                connection.outputStream.use { it.write(bytes) }
                val code = connection.responseCode
                if (code !in 200..299) {
                    Log.w(PlaybackConstants.LOG_TAG, "ListenBrainz respondio HTTP $code")
                }
            } finally {
                connection.disconnect()
            }
        }.onFailure { error ->
            Log.w(PlaybackConstants.LOG_TAG, "No se pudo enviar scrobble a ListenBrainz", error)
        }
    }
}
