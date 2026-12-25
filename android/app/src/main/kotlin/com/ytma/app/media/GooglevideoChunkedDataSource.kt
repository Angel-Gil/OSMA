package com.ytma.app.media

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.TransferListener
import com.ytma.app.constants.PlaybackConstants
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/**
 * DataSource de Media3 que inyecta el User-Agent del cliente InnerTube y lee streams
 * progresivos de `googlevideo.com` en bloques `&range=` sin duplicar el header `Range:`.
 */
@OptIn(UnstableApi::class)
class GooglevideoChunkedDataSource(
    private val headerRegistry: StreamHeaderRegistry,
    private val upstream: HttpDataSource
) : DataSource {

    class Factory(
        private val headerRegistry: StreamHeaderRegistry
    ) : DataSource.Factory {
        private val httpFactory = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(PlaybackConstants.HTTP_CONNECT_TIMEOUT_MS)
            .setReadTimeoutMs(PlaybackConstants.HTTP_READ_TIMEOUT_MS)

        override fun createDataSource(): DataSource =
            GooglevideoChunkedDataSource(headerRegistry, httpFactory.createDataSource())
    }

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
            if (!upstreamOpened) {
                openNextChunk()
            }

            val bytesRead = try {
                upstream.read(buffer, offset, length)
            } catch (error: IOException) {
                if (isRetryableNetworkFailure(error) && switchHostOnce()) {
                    closeUpstreamQuietly()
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
        val chunkSize = if (logicalPosition == 0L) {
            PlaybackConstants.FIRST_CHUNK_BYTES
        } else {
            PlaybackConstants.NEXT_CHUNK_BYTES
        }
        val end = logicalEndExclusive
        val chunkEndExclusive = if (end != null) {
            minOf(logicalPosition + chunkSize, end)
        } else {
            logicalPosition + chunkSize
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
                return
            } catch (error: IOException) {
                closeUpstreamQuietly()
                if (isRetryableNetworkFailure(error) && switchHostOnce()) {
                    continue
                }
                throw error
            }
        }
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
}
