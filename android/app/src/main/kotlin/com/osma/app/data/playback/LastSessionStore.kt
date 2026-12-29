package com.osma.app.data.playback

import android.content.Context
import android.util.Log
import com.osma.app.constants.PlaybackConstants
import com.osma.app.domain.model.EntityReference
import com.osma.app.domain.model.ThumbnailImage
import com.osma.app.domain.model.Track
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class SavedPlaybackSession(
    val queue: List<Track>,
    val currentIndex: Int,
    val positionMs: Long
)

/**
 * Persiste la ultima cola, indice y posicion en disco para restaurar la sesion en pausa al abrir.
 */
class LastSessionStore(context: Context) {

    private val sessionFile = File(context.applicationContext.filesDir, SESSION_FILE_NAME)

    fun save(queue: List<Track>, currentIndex: Int, positionMs: Long) {
        if (queue.isEmpty() || currentIndex !in queue.indices) return
        runCatching {
            val root = JSONObject().apply {
                put("currentIndex", currentIndex)
                put("positionMs", positionMs.coerceAtLeast(0L))
                put("queue", JSONArray().apply {
                    queue.take(MAX_SAVED_QUEUE).forEach { track -> put(trackToJson(track)) }
                })
            }
            val temp = File(sessionFile.parentFile, "$SESSION_FILE_NAME.tmp")
            temp.writeText(root.toString())
            if (!temp.renameTo(sessionFile)) {
                sessionFile.writeText(root.toString())
                temp.delete()
            }
        }.onFailure { error ->
            Log.w(PlaybackConstants.LOG_TAG, "No se pudo guardar ultima sesion", error)
        }
    }

    fun load(): SavedPlaybackSession? = runCatching {
        if (!sessionFile.isFile) return null
        val root = JSONObject(sessionFile.readText())
        val queueJson = root.optJSONArray("queue") ?: return null
        val tracks = buildList {
            for (index in 0 until queueJson.length()) {
                val obj = queueJson.optJSONObject(index) ?: continue
                parseTrack(obj)?.let { add(it) }
            }
        }
        if (tracks.isEmpty()) return null
        val savedIndex = root.optInt("currentIndex", 0).coerceIn(0, tracks.lastIndex)
        val savedPos = root.optLong("positionMs", 0L).coerceAtLeast(0L)
        SavedPlaybackSession(queue = tracks, currentIndex = savedIndex, positionMs = savedPos)
    }.onFailure { error ->
        Log.w(PlaybackConstants.LOG_TAG, "Sesion previa invalida; omitiendo", error)
    }.getOrNull()

    private fun trackToJson(track: Track): JSONObject = JSONObject().apply {
        put("id", track.id)
        put("title", track.title)
        put("durationSeconds", track.durationSeconds ?: JSONObject.NULL)
        put("isExplicit", track.isExplicit)
        put("artists", JSONArray().apply {
            track.artists.forEach { artist ->
                put(JSONObject().apply {
                    put("name", artist.name)
                    put("browseId", artist.browseId ?: JSONObject.NULL)
                })
            }
        })
        track.album?.let { album ->
            put("album", JSONObject().apply {
                put("name", album.name)
                put("browseId", album.browseId ?: JSONObject.NULL)
            })
        }
        put("thumbnails", JSONArray().apply {
            track.thumbnails.forEach { thumb ->
                put(JSONObject().apply {
                    put("url", thumb.url)
                    put("width", thumb.width)
                    put("height", thumb.height)
                })
            }
        })
    }

    private fun parseTrack(obj: JSONObject): Track? {
        val id = obj.optString("id").trim()
        val title = obj.optString("title").trim()
        if (id.isEmpty() || title.isEmpty()) return null
        val artistsArr = obj.optJSONArray("artists")
        val artists = buildList {
            if (artistsArr != null) {
                for (i in 0 until artistsArr.length()) {
                    val a = artistsArr.optJSONObject(i) ?: continue
                    val name = a.optString("name").trim()
                    if (name.isNotEmpty()) {
                        add(EntityReference(name, a.optString("browseId").takeIf { it.isNotBlank() && it != "null" }))
                    }
                }
            }
        }
        val albumObj = obj.optJSONObject("album")
        val album = albumObj?.optString("name")?.takeIf { it.isNotBlank() }?.let { name ->
            EntityReference(name, albumObj.optString("browseId").takeIf { it.isNotBlank() && it != "null" })
        }
        val thumbsArr = obj.optJSONArray("thumbnails")
        val thumbs = buildList {
            if (thumbsArr != null) {
                for (i in 0 until thumbsArr.length()) {
                    val t = thumbsArr.optJSONObject(i) ?: continue
                    val url = t.optString("url").trim()
                    if (url.isNotEmpty()) {
                        add(ThumbnailImage(url, t.optInt("width", 0), t.optInt("height", 0)))
                    }
                }
            }
        }
        val duration = if (obj.isNull("durationSeconds")) null else obj.optInt("durationSeconds")
        return Track(
            id = id,
            title = title,
            artists = artists,
            album = album,
            durationSeconds = duration,
            thumbnails = thumbs,
            isExplicit = obj.optBoolean("isExplicit", false)
        )
    }

    companion object {
        private const val SESSION_FILE_NAME = "last_session.json"
        private const val MAX_SAVED_QUEUE = 100
    }
}
