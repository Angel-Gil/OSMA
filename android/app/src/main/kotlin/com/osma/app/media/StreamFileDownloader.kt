package com.osma.app.media

import com.osma.app.constants.PlaybackConstants
import com.osma.app.domain.model.StreamInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlin.coroutines.coroutineContext

data class DownloadedFileResult(
    val file: File,
    val isHls: Boolean,
    val sizeBytes: Long
)

/**
 * Descarga paralela de streams progresivos (4 bloques simultaneos < 1 MiB) y HLS
 * (5 segmentos simultaneos) con validacion de tamano completo y progreso fluido.
 */
object StreamFileDownloader {

    private val MAP_URI_REGEX = Regex("""URI="([^"]+)"""")
    private const val PROGRESSIVE_PARALLEL_CHUNK_BYTES = 900L * 1024L
    private const val PROGRESSIVE_CONCURRENCY = 4
    private const val HLS_CONCURRENCY = 5
    private const val STREAM_BUFFER_BYTES = 64 * 1024

    suspend fun download(
        stream: StreamInfo,
        targetDir: File,
        videoId: String,
        progressiveConcurrency: Int = PROGRESSIVE_CONCURRENCY,
        hlsConcurrency: Int = HLS_CONCURRENCY,
        onProgress: (Float) -> Unit
    ): DownloadedFileResult {
        if (!targetDir.exists()) targetDir.mkdirs()
        return if (stream.isHls) {
            downloadHls(stream, targetDir, videoId, hlsConcurrency.coerceAtLeast(1), onProgress)
        } else {
            downloadProgressive(stream, targetDir, videoId, progressiveConcurrency.coerceAtLeast(1), onProgress)
        }
    }

    private suspend fun downloadProgressive(
        stream: StreamInfo,
        targetDir: File,
        videoId: String,
        concurrency: Int,
        onProgress: (Float) -> Unit
    ): DownloadedFileResult {
        val totalLength = stream.contentLength ?: GooglevideoUrlHelper.parseClen(stream.url)
        if (totalLength == null || totalLength <= 0L) {
            return downloadProgressiveSequential(stream, targetDir, videoId, onProgress)
        }
        val finalFile = File(targetDir, "$videoId.audio")
        val partFiles = ArrayList<File>()
        val downloadedBytes = AtomicLong(0L)
        val semaphore = Semaphore(concurrency)

        try {
            val ranges = ArrayList<Pair<Long, Long>>()
            var cursor = 0L
            while (cursor < totalLength) {
                val endInclusive = minOf(cursor + PROGRESSIVE_PARALLEL_CHUNK_BYTES, totalLength) - 1L
                ranges.add(cursor to endInclusive)
                cursor = endInclusive + 1L
            }
            ranges.indices.forEach { idx -> partFiles.add(File(targetDir, "${videoId}_chunk_$idx.part")) }

            coroutineScope {
                ranges.mapIndexed { idx, (start, end) ->
                    async(Dispatchers.IO) {
                        semaphore.withPermit {
                            coroutineContext.ensureActive()
                            fetchRangeToFile(
                                stream = stream,
                                start = start,
                                endInclusive = end,
                                outputFile = partFiles[idx],
                                onBytesAdded = { added ->
                                    val done = downloadedBytes.addAndGet(added)
                                    onProgress((done.toFloat() / totalLength.toFloat()).coerceIn(0f, 1f))
                                }
                            )
                        }
                    }
                }.awaitAll()
            }

            FileOutputStream(finalFile).use { output ->
                for (chunk in partFiles) {
                    chunk.inputStream().use { input -> input.copyTo(output, STREAM_BUFFER_BYTES) }
                }
            }
            if (finalFile.length() != totalLength) {
                throw IOException("Descarga incompleta para $videoId (${finalFile.length()} / $totalLength)")
            }
            onProgress(1f)
            return DownloadedFileResult(finalFile, isHls = false, sizeBytes = finalFile.length())
        } finally {
            partFiles.forEach { if (it.exists()) it.delete() }
        }
    }

    private suspend fun downloadProgressiveSequential(
        stream: StreamInfo,
        targetDir: File,
        videoId: String,
        onProgress: (Float) -> Unit
    ): DownloadedFileResult {
        val partFile = File(targetDir, "$videoId.part")
        val finalFile = File(targetDir, "$videoId.audio")
        var activeUrl = stream.url
        var switchedHost = false
        var position = 0L

        try {
            FileOutputStream(partFile).use { output ->
                while (true) {
                    coroutineContext.ensureActive()
                    val chunkSize = if (position == 0L) PlaybackConstants.FIRST_CHUNK_BYTES else PlaybackConstants.NEXT_CHUNK_BYTES
                    val endInclusive = position + chunkSize - 1L
                    val bytes = try {
                        fetchBytes(GooglevideoUrlHelper.appendRangeQuery(activeUrl, position, endInclusive), stream.userAgent)
                    } catch (error: IOException) {
                        val fallback = if (!switchedHost) GooglevideoUrlHelper.buildSecondaryClusterUrl(activeUrl) else null
                        if (fallback != null) {
                            switchedHost = true
                            activeUrl = fallback
                            fetchBytes(GooglevideoUrlHelper.appendRangeQuery(activeUrl, position, endInclusive), stream.userAgent)
                        } else {
                            throw error
                        }
                    }
                    if (bytes.isEmpty()) break
                    output.write(bytes)
                    position += bytes.size.toLong()
                    if (bytes.size.toLong() < chunkSize) break
                }
            }
            if (partFile.length() <= 0L) throw IOException("Descarga vacía para $videoId")
            if (finalFile.exists()) finalFile.delete()
            if (!partFile.renameTo(finalFile)) {
                partFile.copyTo(finalFile, overwrite = true)
                partFile.delete()
            }
            onProgress(1f)
            return DownloadedFileResult(finalFile, isHls = false, sizeBytes = finalFile.length())
        } catch (error: Exception) {
            if (partFile.exists()) partFile.delete()
            throw error
        }
    }

    private suspend fun downloadHls(
        stream: StreamInfo,
        targetDir: File,
        videoId: String,
        concurrency: Int,
        onProgress: (Float) -> Unit
    ): DownloadedFileResult {
        val tempDir = File(targetDir, "hls_${videoId}_tmp")
        val finalDir = File(targetDir, "hls_$videoId")
        if (tempDir.exists()) tempDir.deleteRecursively()
        tempDir.mkdirs()

        try {
            val baseUrl = URL(stream.url)
            val playlistText = String(fetchBytes(stream.url, stream.userAgent), Charsets.UTF_8)
            val lines = playlistText.lines()
            data class HlsDownloadTask(val remoteUrl: String, val localName: String)

            val tasks = ArrayList<HlsDownloadTask>()
            val localLines = ArrayList<String>(lines.size)
            var index = 0

            for (rawLine in lines) {
                val trimmed = rawLine.trim()
                if (trimmed.startsWith("#EXT-X-MAP:")) {
                    val uri = MAP_URI_REGEX.find(trimmed)?.groupValues?.getOrNull(1)
                    if (uri != null) {
                        val fileName = String.format("init_%04d.bin", index)
                        tasks.add(HlsDownloadTask(URL(baseUrl, uri).toString(), fileName))
                        localLines.add(trimmed.replace(uri, fileName))
                        index += 1
                    } else {
                        localLines.add(rawLine)
                    }
                } else if (trimmed.isNotEmpty() && !trimmed.startsWith('#')) {
                    val fileName = String.format("seg_%04d.bin", index)
                    tasks.add(HlsDownloadTask(URL(baseUrl, trimmed).toString(), fileName))
                    localLines.add(fileName)
                    index += 1
                } else {
                    localLines.add(rawLine)
                }
            }
            if (tasks.isEmpty()) throw IOException("Playlist HLS sin segmentos")

            val completed = AtomicInteger(0)
            val totalBytes = AtomicLong(0L)
            val semaphore = Semaphore(concurrency)

            coroutineScope {
                tasks.map { task ->
                    async(Dispatchers.IO) {
                        semaphore.withPermit {
                            coroutineContext.ensureActive()
                            val bytes = fetchBytes(task.remoteUrl, stream.userAgent)
                            File(tempDir, task.localName).writeBytes(bytes)
                            totalBytes.addAndGet(bytes.size.toLong())
                            val count = completed.incrementAndGet()
                            onProgress((count.toFloat() / tasks.size.toFloat()).coerceIn(0f, 1f))
                        }
                    }
                }.awaitAll()
            }

            File(tempDir, "index.m3u8").writeText(localLines.joinToString("\n"), Charsets.UTF_8)
            if (finalDir.exists()) finalDir.deleteRecursively()
            if (!tempDir.renameTo(finalDir)) {
                tempDir.copyRecursively(finalDir, overwrite = true)
                tempDir.deleteRecursively()
            }
            onProgress(1f)
            return DownloadedFileResult(File(finalDir, "index.m3u8"), isHls = true, sizeBytes = totalBytes.get())
        } catch (error: Exception) {
            if (tempDir.exists()) tempDir.deleteRecursively()
            throw error
        }
    }

    private fun fetchRangeToFile(
        stream: StreamInfo,
        start: Long,
        endInclusive: Long,
        outputFile: File,
        onBytesAdded: (Long) -> Unit
    ) {
        val urls = buildList {
            add(stream.url)
            GooglevideoUrlHelper.buildSecondaryClusterUrl(stream.url)?.let { add(it) }
        }
        var lastError: IOException? = null
        for (baseUrl in urls) {
            val connection = (URL(GooglevideoUrlHelper.appendRangeQuery(baseUrl, start, endInclusive)).openConnection() as HttpURLConnection).apply {
                connectTimeout = PlaybackConstants.HTTP_CONNECT_TIMEOUT_MS
                readTimeout = PlaybackConstants.HTTP_READ_TIMEOUT_MS
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", stream.userAgent)
                setRequestProperty("Connection", "keep-alive")
            }
            try {
                val code = connection.responseCode
                if (code !in 200..299) {
                    throw IOException("HTTP $code en bloque $start-$endInclusive")
                }
                var written = 0L
                connection.inputStream.use { input ->
                    FileOutputStream(outputFile).use { output ->
                        val buffer = ByteArray(STREAM_BUFFER_BYTES)
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            written += read.toLong()
                            onBytesAdded(read.toLong())
                        }
                    }
                }
                val expected = (endInclusive - start) + 1L
                if (written < expected) {
                    throw IOException("Bloque truncado: $written / $expected")
                }
                // No desconectar en éxito para reutilizar sockets TCP/TLS desde el pool keep-alive.
                return
            } catch (error: IOException) {
                connection.disconnect()
                lastError = error
            }
        }
        throw lastError ?: IOException("No se pudo descargar bloque $start-$endInclusive")
    }

    private fun fetchBytes(urlString: String, userAgent: String): ByteArray {
        val connection = (URL(urlString).openConnection() as HttpURLConnection).apply {
            connectTimeout = PlaybackConstants.HTTP_CONNECT_TIMEOUT_MS
            readTimeout = PlaybackConstants.HTTP_READ_TIMEOUT_MS
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", userAgent)
            setRequestProperty("Connection", "keep-alive")
        }
        return try {
            val code = connection.responseCode
            if (code !in 200..299) throw IOException("HTTP $code al descargar audio")
            connection.inputStream.use { it.readBytes() }
        } catch (error: Exception) {
            connection.disconnect()
            throw error
        }
    }
}
