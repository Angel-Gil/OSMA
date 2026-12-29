package com.osma.app.media

import android.net.Uri
import android.os.Process
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.TransferListener
import com.osma.app.constants.PlaybackConstants
import com.osma.app.domain.model.BandwidthProfile
import com.osma.app.domain.model.BandwidthTurboPolicy
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import java.util.concurrent.Executors
import java.util.concurrent.Future

/**
 * DataSource de Media3 que inyecta el User-Agent del cliente InnerTube y lee streams
 * progresivos de `googlevideo.com` en bloques `&range=` sin duplicar el header `Range:`.
 */
@OptIn(UnstableApi::class)
class GooglevideoChunkedDataSource(
    private val headerRegistry: StreamHeaderRegistry,
    private val upstream: HttpDataSource,
    private val bandwidthProfileProvider: () -> BandwidthProfile = { BandwidthTurboPolicy.NORMAL }
) : DataSource {

    class Factory(
        private val headerRegistry: StreamHeaderRegistry,
        private val bandwidthProfileProvider: () -> BandwidthProfile = { BandwidthTurboPolicy.NORMAL }
    ) : DataSource.Factory {
        private val httpFactory = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(PlaybackConstants.HTTP_CONNECT_TIMEOUT_MS)
            .setReadTimeoutMs(PlaybackConstants.HTTP_READ_TIMEOUT_MS)

        override fun createDataSource(): DataSource =
            GooglevideoChunkedDataSource(headerRegistry, httpFactory.createDataSource(), bandwidthProfileProvider)
    }

    private data class PrefetchedChunk(
        val startOffset: Long,
        val bytes: ByteArray
    )

    private var activeUrl: String = ""
    private var passthroughMode: Boolean = false
    private var upstreamOpened: Boolean = false
    private var switchedToSecondaryHost: Boolean = false
    private var logicalPosition: Long = 0L
    private var logicalEndExclusive: Long? = null
    private var expectedChunkBytes: Long = 0L
    private var readChunkBytes: Long = 0L
    private var requestHeaders: Map<String, String> = emptyMap()
    private var requestFlags: Int = 0
    private var activeMemoryChunk: ByteArray? = null
    private var activeMemoryOffset: Int = 0
    private var prefetchFuture: Future<PrefetchedChunk?>? = null
    private var prefetchStartOffset: Long = -1L

    override fun addTransferListener(transferListener: TransferListener) {
        upstream.addTransferListener(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        val rawUrl = dataSpec.uri.toString()
        val matchedUserAgent = headerRegistry.userAgentFor(rawUrl)
        requestHeaders = buildHeaders(dataSpec.httpRequestHeaders, matchedUserAgent)
        requestFlags = dataSpec.flags
        switchedToSecondaryHost = false

        val specWithHeaders = dataSpec.buildUpon()
            .setHttpRequestHeaders(requestHeaders)
            .build()

        if (!GooglevideoUrlHelper.isProgressiveGooglevideoUrl(rawUrl)) {
            passthroughMode = true
            activeUrl = rawUrl
            return openPassthrough(specWithHeaders)
        }

        passthroughMode = false
        activeUrl = rawUrl
        val totalLength = GooglevideoUrlHelper.parseClen(rawUrl)
        logicalPosition = dataSpec.position.coerceAtLeast(0L)
        logicalEndExclusive = when {
            dataSpec.length != C.LENGTH_UNSET.toLong() -> logicalPosition + dataSpec.length
            totalLength != null -> totalLength
            else -> null
        }

        openNextChunk()
        val end = logicalEndExclusive
        return if (end != null) (end - logicalPosition).coerceAtLeast(0L) else C.LENGTH_UNSET.toLong()
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (passthroughMode) {
            return readPassthrough(buffer, offset, length)
        }

        while (true) {
            val end = logicalEndExclusive
            if (end != null && logicalPosition >= end) {
                return C.RESULT_END_OF_INPUT
            }
            val memoryBytes = activeMemoryChunk
            if (memoryBytes != null) {
                val remaining = memoryBytes.size - activeMemoryOffset
                if (remaining > 0) {
                    val toCopy = minOf(length, remaining)
                    System.arraycopy(memoryBytes, activeMemoryOffset, buffer, offset, toCopy)
                    activeMemoryOffset += toCopy
                    logicalPosition += toCopy.toLong()
                    readChunkBytes += toCopy.toLong()
                    if (activeMemoryOffset >= memoryBytes.size) {
                        activeMemoryChunk = null
                        activeMemoryOffset = 0
                    }
                    return toCopy
                } else {
                    activeMemoryChunk = null
                    activeMemoryOffset = 0
                }
            }
            if (!upstreamOpened) {
                openNextChunk()
                continue
            }

            val bytesRead = try {
                upstream.read(buffer, offset, length)
            } catch (error: IOException) {
                if (isRetryableNetworkFailure(error) && switchHostOnce()) {
                    closeUpstreamQuietly()
                    cancelPrefetch()
                    openNextChunk()
                    continue
                }
                throw error
            }

            if (bytesRead != C.RESULT_END_OF_INPUT) {
                logicalPosition += bytesRead.toLong()
                readChunkBytes += bytesRead.toLong()
                return bytesRead
            }

            closeUpstreamQuietly()
            if (end != null && logicalPosition >= end) return C.RESULT_END_OF_INPUT
            if (readChunkBytes == 0L || (end == null && readChunkBytes < expectedChunkBytes)) {
                return C.RESULT_END_OF_INPUT
            }
            openNextChunk()
        }
    }

    override fun getUri(): Uri? =
        upstream.uri ?: activeUrl.takeIf { it.isNotEmpty() }?.let(Uri::parse)

    override fun getResponseHeaders(): Map<String, List<String>> = upstream.responseHeaders

    override fun close() {
        passthroughMode = false
        activeUrl = ""
        cancelPrefetch()
        activeMemoryChunk = null
        activeMemoryOffset = 0
        closeUpstreamQuietly()
    }

    private fun openPassthrough(spec: DataSpec): Long {
        return try {
            val length = upstream.open(spec)
            upstreamOpened = true
            length
        } catch (error: IOException) {
            if (isRetryableNetworkFailure(error) && switchHostOnce()) {
                closeUpstreamQuietly()
                val fallbackSpec = spec.buildUpon().setUri(Uri.parse(activeUrl)).build()
                val length = upstream.open(fallbackSpec)
                upstreamOpened = true
                return length
            }
            throw error
        }
    }

    private fun readPassthrough(buffer: ByteArray, offset: Int, length: Int): Int {
        return try {
            upstream.read(buffer, offset, length)
        } catch (error: IOException) {
            if (isRetryableNetworkFailure(error) && switchHostOnce()) {
                closeUpstreamQuietly()
                val retrySpec = DataSpec.Builder()
                    .setUri(Uri.parse(activeUrl))
                    .setHttpRequestHeaders(requestHeaders)
                    .setFlags(requestFlags)
                    .build()
                upstream.open(retrySpec)
                upstreamOpened = true
                return upstream.read(buffer, offset, length)
            }
            throw error
        }
    }

    private fun openNextChunk() {
        val profile = bandwidthProfileProvider()
        val chunkSize = if (logicalPosition == 0L) {
            PlaybackConstants.FIRST_CHUNK_BYTES
        } else {
            profile.streamingNextChunkBytes
        }
        val end = logicalEndExclusive
        val chunkEndExclusive = if (end != null) {
            minOf(logicalPosition + chunkSize, end)
        } else {
            logicalPosition + chunkSize
        }

        // Si el bloque k+1 ya fue pre-leído en RAM, se sirve de inmediato sin espera de red.
        val ready = consumeMatchingPrefetch(logicalPosition)
        if (ready != null && ready.bytes.isNotEmpty()) {
            activeMemoryChunk = ready.bytes
            activeMemoryOffset = 0
            expectedChunkBytes = ready.bytes.size.toLong()
            readChunkBytes = 0L
            scheduleReadAhead(logicalPosition + ready.bytes.size.toLong(), profile)
            return
        }

        val chunkEndInclusive = (chunkEndExclusive - 1L).coerceAtLeast(logicalPosition)
        expectedChunkBytes = (chunkEndInclusive - logicalPosition) + 1L
        readChunkBytes = 0L

        while (true) {
            val chunkUrl = GooglevideoUrlHelper.appendRangeQuery(
                activeUrl,
                logicalPosition,
                chunkEndInclusive
            )
            // position=0 y length=LENGTH_UNSET impiden un segundo header HTTP Range.
            val chunkSpec = DataSpec.Builder()
                .setUri(Uri.parse(chunkUrl))
                .setPosition(0L)
                .setLength(C.LENGTH_UNSET.toLong())
                .setHttpRequestHeaders(requestHeaders)
                .setFlags(requestFlags)
                .build()
            try {
                upstream.open(chunkSpec)
                upstreamOpened = true
                scheduleReadAhead(chunkEndExclusive, profile)
                return
            } catch (error: IOException) {
                closeUpstreamQuietly()
                cancelPrefetch()
                if (isRetryableNetworkFailure(error) && switchHostOnce()) {
                    continue
                }
                throw error
            }
        }
    }

    private fun consumeMatchingPrefetch(expectedStart: Long): PrefetchedChunk? {
        val future = prefetchFuture ?: return null
        val startOffset = prefetchStartOffset
        prefetchFuture = null
        prefetchStartOffset = -1L
        if (startOffset != expectedStart) {
            future.cancel(true)
            return null
        }
        return runCatching { future.get() }.getOrNull()
    }

    private fun scheduleReadAhead(nextStartOffset: Long, profile: BandwidthProfile) {
        cancelPrefetch()
        if (!profile.enableStreamingReadAhead) return
        val end = logicalEndExclusive
        if (end != null && nextStartOffset >= end) return
        val urlSnapshot = activeUrl
        if (urlSnapshot.isEmpty()) return
        val nextSize = profile.streamingNextChunkBytes
        val nextEndExclusive = if (end != null) minOf(nextStartOffset + nextSize, end) else nextStartOffset + nextSize
        val nextEndInclusive = (nextEndExclusive - 1L).coerceAtLeast(nextStartOffset)
        val userAgent = requestHeaders["User-Agent"]
        prefetchStartOffset = nextStartOffset
        prefetchFuture = READ_AHEAD_EXECUTOR.submit<PrefetchedChunk?> {
            runCatching {
                val targetUrl = GooglevideoUrlHelper.appendRangeQuery(urlSnapshot, nextStartOffset, nextEndInclusive)
                val connection = (URL(targetUrl).openConnection() as HttpURLConnection).apply {
                    connectTimeout = PlaybackConstants.HTTP_CONNECT_TIMEOUT_MS
                    readTimeout = PlaybackConstants.HTTP_READ_TIMEOUT_MS
                    instanceFollowRedirects = true
                    setRequestProperty("Connection", "keep-alive")
                    if (!userAgent.isNullOrBlank()) setRequestProperty("User-Agent", userAgent)
                }
                try {
                    if (connection.responseCode !in 200..299) {
                        connection.disconnect()
                        return@runCatching null
                    }
                    val bytes = connection.inputStream.use { it.readBytes() }
                    if (bytes.isEmpty()) null else PrefetchedChunk(nextStartOffset, bytes)
                } catch (_: Exception) {
                    connection.disconnect()
                    null
                }
            }.getOrNull()
        }
    }

    private fun cancelPrefetch() {
        prefetchFuture?.cancel(true)
        prefetchFuture = null
        prefetchStartOffset = -1L
    }

    private fun buildHeaders(
        original: Map<String, String>,
        userAgent: String?
    ): Map<String, String> {
        if (userAgent.isNullOrBlank()) return original
        return buildMap {
            putAll(original)
            put("User-Agent", userAgent)
        }
    }

    private fun switchHostOnce(): Boolean {
        if (switchedToSecondaryHost) return false
        val secondary = GooglevideoUrlHelper.buildSecondaryClusterUrl(activeUrl) ?: return false
        switchedToSecondaryHost = true
        activeUrl = secondary
        return true
    }

    private fun isRetryableNetworkFailure(error: IOException): Boolean =
        error is SocketTimeoutException || error is UnknownHostException

    private fun closeUpstreamQuietly() {
        if (upstreamOpened) {
            upstreamOpened = false
            runCatching { upstream.close() }
        }
    }

    companion object {
        private val READ_AHEAD_EXECUTOR = Executors.newSingleThreadExecutor { runnable ->
            Thread {
                runCatching { Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND) }
                runnable.run()
            }.apply {
                isDaemon = true
                name = "osma-stream-readahead"
            }
        }
    }
}
