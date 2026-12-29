package com.osma.app.media

import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Process
import android.util.Log
import com.osma.app.constants.PlaybackConstants
import com.osma.app.data.auth.SecureSessionStore
import com.osma.app.data.repository.MusicRepository
import com.osma.app.domain.model.ActiveDownloadProgress
import com.osma.app.domain.model.AudioQuality
import com.osma.app.domain.model.DownloadFormat
import com.osma.app.domain.model.DownloadedTrack
import com.osma.app.domain.model.EntityReference
import com.osma.app.domain.model.StreamInfo
import com.osma.app.domain.model.StreamSourceType
import com.osma.app.domain.model.ThumbnailImage
import com.osma.app.domain.model.Track
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * Gestiona descargas permanentes etiquetadas (MP3/M4A en carpeta elegida o `Música/OSMA`),
 * recuperacion automatica tras actualizaciones y pre-descargas temporales LRU.
 */
class AudioOfflineStore(
    context: Context,
    private val repository: MusicRepository,
    private val sessionStore: SecureSessionStore,
    private val networkMonitor: NetworkMonitor
) {
    private data class PreloadEntry(
        val file: File,
        val isHls: Boolean,
        val mimeType: String,
        val itag: Int,
        val bitrateBps: Long?,
        val durationMs: Long,
        val loudnessDb: Float?,
        var lastUsedMs: Long
    )

    private data class DownloadRequest(
        val track: Track,
        val quality: AudioQuality,
        val format: DownloadFormat,
        val overrideTreeUri: String?
    )

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val metaDir = File(appContext.filesDir, DOWNLOADS_META_DIR).apply { mkdirs() }
    private val indexFile = File(metaDir, INDEX_FILE_NAME)
    private val legacyIndexFile = File(appContext.filesDir, "$LEGACY_DOWNLOADS_DIR/$INDEX_FILE_NAME")
    private val stagingDir = File(appContext.cacheDir, STAGING_DIR_NAME).apply { mkdirs() }
    private val preloadsDir = File(appContext.cacheDir, PRELOADS_DIR_NAME).apply { mkdirs() }

    private val _downloadedTracks = MutableStateFlow<List<DownloadedTrack>>(emptyList())
    val downloadedTracks: StateFlow<List<DownloadedTrack>> = _downloadedTracks.asStateFlow()

    private val _activeProgress = MutableStateFlow<ActiveDownloadProgress?>(null)
    val activeProgress: StateFlow<ActiveDownloadProgress?> = _activeProgress.asStateFlow()

    private val _completionNotice = MutableStateFlow<String?>(null)
    val completionNotice: StateFlow<String?> = _completionNotice.asStateFlow()

    private val preloadEntries = ConcurrentHashMap<String, PreloadEntry>()
    private val _preloadedIds = MutableStateFlow<Set<String>>(emptySet())
    val preloadedIds: StateFlow<Set<String>> = _preloadedIds.asStateFlow()

    private val downloadQueue = Channel<DownloadRequest>(Channel.UNLIMITED)
    private val workerReleased = Channel<Unit>(Channel.CONFLATED)
    private val activeDownloadWorkers = AtomicInteger(0)
    private val cpuWorkMutex = Mutex()
    private val indexMutex = Mutex()
    private var queuedTotal = 0
    private var queuedCompleted = 0

    init {
        preloadsDir.listFiles()?.forEach { it.deleteRecursively() }
        stagingDir.listFiles()?.forEach { it.deleteRecursively() }
        val initial = loadDownloadsIndex()
        _downloadedTracks.value = initial
        scope.launch {
            val recovered = DownloadRecoveryScanner.recoverMissingEntries(
                context = appContext,
                existing = initial,
                legacyIndexFile = legacyIndexFile,
                configuredTreeUri = sessionStore.getDownloadTreeUri(),
                readTrackFromLegacyJson = ::readTrack
            )
            if (recovered.size != initial.size) {
                _downloadedTracks.value = recovered
                persistDownloadsIndex(recovered)
            }
        }
        startDownloadWorker()
    }

    fun clearCompletionNotice() {
        _completionNotice.value = null
    }

    fun rescanRecoveredDownloads() {
        scope.launch {
            val current = _downloadedTracks.value
            val recovered = DownloadRecoveryScanner.recoverMissingEntries(
                context = appContext,
                existing = current,
                legacyIndexFile = legacyIndexFile,
                configuredTreeUri = sessionStore.getDownloadTreeUri(),
                readTrackFromLegacyJson = ::readTrack
            )
            if (recovered.size != current.size) {
                _downloadedTracks.value = recovered
                persistDownloadsIndex(recovered)
            }
        }
    }

    fun enqueueDownload(
        tracks: List<Track>,
        quality: AudioQuality,
        format: DownloadFormat = sessionStore.getPreferredDownloadFormat(),
        overrideTreeUri: String? = null
    ) {
        val currentEntries = _downloadedTracks.value
        val truncatedIds = currentEntries
            .filter { it.sizeBytes in 1L..TRUNCATED_ENTRY_MAX_BYTES }
            .map { it.track.id }
            .toSet()
        val completeIds = currentEntries
            .filter { it.track.id !in truncatedIds }
            .map { it.track.id }
            .toSet()

        val pending = tracks.distinctBy { it.id }
            .filter { !DeviceAudioScanner.isDeviceTrack(it.id) && it.id !in completeIds }
        if (sessionStore.isWifiOnlyDownloadsEnabled() && !networkMonitor.isWifiConnected.value) {
            _completionNotice.value = "Descargas configuradas solo por Wi-Fi"
            return
        }
        if (pending.isEmpty()) {
            _completionNotice.value = if (tracks.size == 1) {
                "Ya está en Descargas"
            } else {
                "Todas las canciones ya están descargadas"
            }
            return
        }
        // Permite re-descargar automaticamente archivos antiguos truncados (~7 s).
        pending.filter { it.id in truncatedIds }.forEach { removeDownload(it.id) }

        val firstTrack = pending.first()
        val newTotal = synchronized(this) {
            queuedTotal += pending.size
            queuedTotal
        }
        if (_activeProgress.value == null) {
            _activeProgress.value = ActiveDownloadProgress(
                currentTitle = firstTrack.title,
                completedCount = queuedCompleted,
                totalCount = maxOf(newTotal, 1),
                currentTrackFraction = 0.02f,
                stageLabel = "Iniciando descarga",
                currentTrackId = firstTrack.id
            )
        }
        pending.forEach { track -> downloadQueue.trySend(DownloadRequest(track, quality, format, overrideTreeUri)) }
    }

    fun removeDownload(videoId: String) {
        val target = _downloadedTracks.value.firstOrNull { it.track.id == videoId } ?: return
        DownloadStorageTarget.delete(appContext, target.localUri)
        val updated = _downloadedTracks.value.filterNot { it.track.id == videoId }
        _downloadedTracks.value = updated
        persistDownloadsIndex(updated)
    }

    suspend fun preloadTrack(track: Track, quality: AudioQuality, protectedIds: Set<String>): Boolean {
        if (_downloadedTracks.value.any { it.track.id == track.id }) return true
        val existing = preloadEntries[track.id]
        if (existing != null && existing.file.exists()) {
            existing.lastUsedMs = System.currentTimeMillis()
            return true
        }
        val result = runCatching {
            val profile = networkMonitor.bandwidthProfile.value
            val stream = repository.resolveTrackStream(track, quality)
            val downloaded = StreamFileDownloader.download(
                stream = stream,
                targetDir = preloadsDir,
                videoId = track.id,
                progressiveConcurrency = profile.progressiveChunkConcurrency,
                hlsConcurrency = profile.hlsSegmentConcurrency
            ) {}
            val entry = PreloadEntry(
                file = downloaded.file,
                isHls = downloaded.isHls,
                mimeType = if (downloaded.isHls) "application/x-mpegURL" else stream.mimeType,
                itag = stream.itag,
                bitrateBps = stream.bitrateBps,
                durationMs = stream.durationMs,
                loudnessDb = stream.loudnessDb,
                lastUsedMs = System.currentTimeMillis()
            )
            preloadEntries[track.id] = entry
            evictExcessPreloads(protectedIds)
            _preloadedIds.value = preloadEntries.keys.toSet()
            true
        }.onFailure { error ->
            Log.w(PlaybackConstants.LOG_TAG, "No se pudo pre-descargar ${track.id}", error)
        }
        return result.getOrDefault(false)
    }

    fun findLocalStream(videoId: String): StreamInfo? {
        if (DeviceAudioScanner.isDeviceTrack(videoId)) {
            return DeviceAudioScanner.findStream(videoId)
        }
        val permanent = _downloadedTracks.value.firstOrNull { it.track.id == videoId }
        if (permanent != null && DownloadStorageTarget.exists(appContext, permanent.localUri)) {
            val mime = when {
                permanent.isHls -> "application/x-mpegURL"
                permanent.fileName.endsWith(".mp3", ignoreCase = true) -> "audio/mpeg"
                permanent.fileName.endsWith(".opus", ignoreCase = true) -> "audio/ogg"
                else -> "audio/mp4"
            }
            return StreamInfo(
                videoId = videoId,
                url = permanent.localUri,
                userAgent = LOCAL_USER_AGENT,
                isHls = permanent.isHls,
                sourceType = StreamSourceType.OFFLINE_DOWNLOAD,
                mimeType = mime,
                itag = 0,
                bitrateBps = null,
                contentLength = permanent.sizeBytes.takeIf { !permanent.isHls },
                durationMs = (permanent.track.durationSeconds ?: 0) * 1000L,
                loudnessDb = null
            )
        }
        val preloaded = preloadEntries[videoId] ?: return null
        if (!preloaded.file.exists()) {
            preloadEntries.remove(videoId)
            _preloadedIds.value = preloadEntries.keys.toSet()
            return null
        }
        preloaded.lastUsedMs = System.currentTimeMillis()
        return StreamInfo(
            videoId = videoId,
            url = Uri.fromFile(preloaded.file).toString(),
            userAgent = LOCAL_USER_AGENT,
            isHls = preloaded.isHls,
            sourceType = StreamSourceType.TEMP_PRELOADED,
            mimeType = preloaded.mimeType,
            itag = preloaded.itag,
            bitrateBps = preloaded.bitrateBps,
            contentLength = preloaded.file.length().takeIf { !preloaded.isHls },
            durationMs = preloaded.durationMs,
            loudnessDb = preloaded.loudnessDb
        )
    }

    fun release() {
        downloadQueue.close()
        scope.cancel()
    }

    private fun startDownloadWorker() {
        scope.launch {
            for (request in downloadQueue) {
                while (activeDownloadWorkers.get() >= networkMonitor.bandwidthProfile.value.downloadTrackWorkers) {
                    workerReleased.receive()
                }
                activeDownloadWorkers.incrementAndGet()
                scope.launch {
                    try {
                        processDownloadRequest(request)
                    } finally {
                        activeDownloadWorkers.decrementAndGet()
                        workerReleased.trySend(Unit)
                    }
                }
            }
        }
    }

    // Serializa el trabajo intensivo de CPU en prioridad baja para evitar calentamiento y lag.
    private suspend fun <T> runCoolCpuWork(block: suspend () -> T): T = cpuWorkMutex.withLock {
        withContext(Dispatchers.Default) {
            val tid = Process.myTid()
            val previousPriority = runCatching { Process.getThreadPriority(tid) }.getOrNull()
            runCatching { Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND) }
            try {
                block()
            } finally {
                if (previousPriority != null) {
                    runCatching { Process.setThreadPriority(previousPriority) }
                }
            }
        }
    }

    private suspend fun processDownloadRequest(request: DownloadRequest) {
        val track = request.track
        val trackStagingDir = File(stagingDir, track.id).apply { mkdirs() }
        try {
            updateProgress(track.id, track.title, 0.03f, "Resolviendo audio")
            var stream = repository.resolveTrackStream(track, request.quality)
            // Para M4A (o Android < 10) preferir AAC nativo evita contenedores WebM incompatibles.
            if ((request.format == DownloadFormat.M4A || Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) &&
                stream.mimeType.contains("webm", ignoreCase = true)
            ) {
                stream = repository.resolveTrackStream(track, AudioQuality.NORMAL)
            }

            val profile = networkMonitor.bandwidthProfile.value
            val dlWeight = if (request.format == DownloadFormat.MP3) 0.68f else 0.85f
            val rawDownloaded = StreamFileDownloader.download(
                stream = stream,
                targetDir = trackStagingDir,
                videoId = track.id,
                progressiveConcurrency = profile.progressiveChunkConcurrency,
                hlsConcurrency = profile.hlsSegmentConcurrency
            ) { fraction ->
                updateProgress(track.id, track.title, fraction * dlWeight, "Descargando")
            }

            updateProgress(track.id, track.title, dlWeight + 0.04f, "Preparando audio")
            val remuxed = runCoolCpuWork {
                AudioContainerRemuxer.remuxToStandardContainer(
                    downloaded = rawDownloaded,
                    streamMimeType = stream.mimeType,
                    stagingDir = trackStagingDir,
                    videoId = track.id
                )
            }

            val finalContainerFile: File
            val finalExt: String
            val finalMime: String
            val isHlsFallback: Boolean

            if (request.format == DownloadFormat.MP3 && !remuxed.isHlsFallback) {
                val pcmFile = File(trackStagingDir, "${track.id}.pcm")
                val mp3File = File(trackStagingDir, "${track.id}.mp3")
                runCoolCpuWork {
                    val decoded = AudioPcmDecoder.decodeToPcmFile(remuxed.file, pcmFile) { fraction ->
                        updateProgress(track.id, track.title, 0.72f + (fraction * 0.14f), "Convirtiendo a MP3")
                    }
                    updateProgress(track.id, track.title, 0.88f, "Codificando MP3")
                    repository.encodePcmToMp3File(
                        pcmPath = decoded.pcmFile.absolutePath,
                        mp3Path = mp3File.absolutePath,
                        sampleRate = decoded.sampleRate,
                        channels = decoded.channels,
                        quality = request.quality
                    )
                }
                pcmFile.delete()
                finalContainerFile = mp3File
                finalExt = DownloadFormat.MP3.extension
                finalMime = DownloadFormat.MP3.mimeType
                isHlsFallback = false
            } else {
                finalContainerFile = remuxed.file
                finalExt = remuxed.extension
                finalMime = remuxed.mimeType
                isHlsFallback = remuxed.isHlsFallback
            }

            updateProgress(track.id, track.title, 0.94f, "Guardando metadatos")
            val taggedMeta = runCatching {
                runCoolCpuWork { repository.prepareAndTagDownload(finalContainerFile.absolutePath, track) }
            }.onFailure { error ->
                Log.w(PlaybackConstants.LOG_TAG, "Usando metadatos base para ${track.id}", error)
            }.getOrNull()

            val fallbackStem = sanitizeFallbackStem(track.title, track.artistDisplay)
            val finalStem = taggedMeta?.fileStem?.takeIf { it.isNotBlank() } ?: fallbackStem
            val targetTreeUri = request.overrideTreeUri ?: sessionStore.getDownloadTreeUri()

            val exported = DownloadStorageTarget.exportFile(
                context = appContext,
                sourceFile = finalContainerFile,
                fileStem = finalStem,
                extension = finalExt,
                mimeType = finalMime,
                treeUriString = targetTreeUri
            )
            val realDurationSec = (AudioPcmDecoder.readDurationMs(appContext, exported.uriString) / 1000L)
                .toInt()
                .takeIf { it > 0 } ?: track.durationSeconds

            val displayTrack = if (taggedMeta != null) {
                track.copy(
                    title = taggedMeta.title.ifBlank { track.title },
                    durationSeconds = realDurationSec,
                    artists = taggedMeta.artistsDisplay
                        .split(',')
                        .mapNotNull { name -> name.trim().takeIf { it.isNotEmpty() }?.let { EntityReference(it, null) } }
                        .ifEmpty { track.artists }
                )
            } else {
                track.copy(durationSeconds = realDurationSec)
            }
            val entry = DownloadedTrack(
                track = displayTrack,
                quality = request.quality,
                localUri = exported.uriString,
                isHls = isHlsFallback,
                sizeBytes = exported.sizeBytes,
                downloadedAtMs = System.currentTimeMillis(),
                fileName = exported.fileName,
                displayFolder = exported.displayFolder
            )
            indexMutex.withLock {
                val updated = listOf(entry) + _downloadedTracks.value.filterNot { it.track.id == track.id }
                _downloadedTracks.value = updated
                persistDownloadsIndex(updated)
            }
            updateProgress(track.id, track.title, 1f, "Listo")
            _completionNotice.value = "Descarga lista: ${exported.fileName}"
        } catch (error: Exception) {
            Log.w(PlaybackConstants.LOG_TAG, "Error descargando ${track.id}", error)
            _completionNotice.value = "Error al descargar ${track.title}"
        } finally {
            trackStagingDir.deleteRecursively()
            val doneNow = synchronized(this) {
                queuedCompleted += 1
                if (queuedCompleted >= queuedTotal) {
                    queuedCompleted = 0
                    queuedTotal = 0
                    true
                } else {
                    false
                }
            }
            if (doneNow) _activeProgress.value = null
        }
    }

    private fun updateProgress(trackId: String, title: String, fraction: Float, stage: String) {
        _activeProgress.update {
            ActiveDownloadProgress(
                currentTitle = title,
                completedCount = queuedCompleted,
                totalCount = maxOf(queuedTotal, queuedCompleted + 1),
                currentTrackFraction = fraction.coerceIn(0f, 1f),
                stageLabel = stage,
                currentTrackId = trackId
            )
        }
    }

    private fun sanitizeFallbackStem(title: String, artist: String): String =
        "$title - $artist"
            .replace(Regex("""[\\/:*?"<>|]"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim(' ', '.')
            .ifBlank { "cancion_osma" }

    private fun evictExcessPreloads(protectedIds: Set<String>) {
        val maxEntries = maxOf(PlaybackConstants.MAX_TEMP_PRELOAD_TRACKS, protectedIds.size + 4)
        if (preloadEntries.size <= maxEntries) return
        val candidates = preloadEntries.entries
            .filter { it.key !in protectedIds }
            .sortedBy { it.value.lastUsedMs }
        for ((id, entry) in candidates) {
            if (preloadEntries.size <= maxEntries) break
            if (entry.isHls) entry.file.parentFile?.deleteRecursively() else entry.file.delete()
            preloadEntries.remove(id)
        }
    }

    private fun loadDownloadsIndex(): List<DownloadedTrack> {
        if (!indexFile.exists()) return emptyList()
        return runCatching {
            val array = JSONArray(indexFile.readText(Charsets.UTF_8))
            buildList {
                for (i in 0 until array.length()) {
                    val item = array.getJSONObject(i)
                    val uri = item.getString("localUri")
                    if (!DownloadStorageTarget.exists(appContext, uri)) continue
                    add(
                        DownloadedTrack(
                            track = readTrack(item.getJSONObject("track")),
                            quality = AudioQuality.fromStorageKey(item.optString("quality")),
                            localUri = uri,
                            isHls = item.optBoolean("isHls", false),
                            sizeBytes = item.optLong("sizeBytes", 0L),
                            downloadedAtMs = item.optLong("downloadedAtMs", 0L),
                            fileName = item.optString("fileName", ""),
                            displayFolder = item.optString("displayFolder", DownloadStorageTarget.DEFAULT_FOLDER_LABEL)
                        )
                    )
                }
            }
        }.onFailure { error ->
            Log.w(PlaybackConstants.LOG_TAG, "No se pudo leer índice de descargas", error)
        }.getOrDefault(emptyList())
    }

    private fun persistDownloadsIndex(entries: List<DownloadedTrack>) {
        runCatching {
            val array = JSONArray()
            entries.forEach { entry ->
                array.put(
                    JSONObject()
                        .put("track", writeTrack(entry.track))
                        .put("quality", entry.quality.storageKey)
                        .put("localUri", entry.localUri)
                        .put("isHls", entry.isHls)
                        .put("sizeBytes", entry.sizeBytes)
                        .put("downloadedAtMs", entry.downloadedAtMs)
                        .put("fileName", entry.fileName)
                        .put("displayFolder", entry.displayFolder)
                )
            }
            val tmp = File(metaDir, "$INDEX_FILE_NAME.tmp")
            tmp.writeText(array.toString(), Charsets.UTF_8)
            if (!tmp.renameTo(indexFile)) {
                tmp.copyTo(indexFile, overwrite = true)
                tmp.delete()
            }
        }.onFailure { error ->
            Log.w(PlaybackConstants.LOG_TAG, "No se pudo persistir índice de descargas", error)
        }
    }

    private fun writeTrack(track: Track): JSONObject = JSONObject()
        .put("id", track.id)
        .put("title", track.title)
        .put("durationSeconds", track.durationSeconds ?: JSONObject.NULL)
        .put("isExplicit", track.isExplicit)
        .put("artists", JSONArray().apply {
            track.artists.forEach { put(JSONObject().put("name", it.name).put("browseId", it.browseId ?: JSONObject.NULL)) }
        })
        .put("thumbnails", JSONArray().apply {
            track.thumbnails.forEach { put(JSONObject().put("url", it.url).put("width", it.width).put("height", it.height)) }
        })

    private fun readTrack(obj: JSONObject): Track {
        val artistsArr = obj.optJSONArray("artists") ?: JSONArray()
        val artists = (0 until artistsArr.length()).map { idx ->
            val a = artistsArr.getJSONObject(idx)
            EntityReference(a.optString("name"), a.optString("browseId").takeIf { it.isNotBlank() && it != "null" })
        }
        val thumbsArr = obj.optJSONArray("thumbnails") ?: JSONArray()
        val thumbs = (0 until thumbsArr.length()).map { idx ->
            val t = thumbsArr.getJSONObject(idx)
            ThumbnailImage(t.optString("url"), t.optInt("width"), t.optInt("height"))
        }
        return Track(
            id = obj.getString("id"),
            title = obj.getString("title"),
            artists = artists,
            album = null,
            durationSeconds = if (obj.isNull("durationSeconds")) null else obj.optInt("durationSeconds"),
            thumbnails = thumbs,
            isExplicit = obj.optBoolean("isExplicit", false)
        )
    }

    companion object {
        private const val DOWNLOADS_META_DIR = "osma_downloads_meta"
        private const val LEGACY_DOWNLOADS_DIR = "osma_downloads"
        private const val STAGING_DIR_NAME = "osma_staging"
        private const val PRELOADS_DIR_NAME = "osma_preloads"
        private const val INDEX_FILE_NAME = "downloads_index.json"
        private const val LOCAL_USER_AGENT = "OSMA-Local/1.0"
        private const val TRUNCATED_ENTRY_MAX_BYTES = 260L * 1024L
    }
}
