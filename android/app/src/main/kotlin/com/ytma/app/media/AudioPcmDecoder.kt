package com.ytma.app.media

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.Log
import com.ytma.app.constants.PlaybackConstants
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

data class DecodedPcmInfo(
    val pcmFile: File,
    val sampleRate: Int,
    val channels: Int,
    val durationMs: Long
)

/**
 * Decodifica audio comprimido (AAC/M4A/Opus/WebM) a PCM s16le usando `MediaCodec`
 * para que `shine-rs` genere archivos `.mp3` reales sin FFmpeg ni binarios externos.
 */
object AudioPcmDecoder {

    private const val TIMEOUT_US = 10_000L
    private const val OUTPUT_BUFFER_BYTES = 64 * 1024

    fun decodeToPcmFile(
        inputFile: File,
        outputPcmFile: File,
        onProgress: (Float) -> Unit
    ): DecodedPcmInfo {
        if (outputPcmFile.exists()) outputPcmFile.delete()
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(inputFile.absolutePath)
            val trackIndex = (0 until extractor.trackCount).firstOrNull { index ->
                extractor.getTrackFormat(index).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: throw IOException("No se encontró pista de audio en ${inputFile.name}")
            val inputFormat = extractor.getTrackFormat(trackIndex)
            val mime = inputFormat.getString(MediaFormat.KEY_MIME)
                ?: throw IOException("MIME de audio ausente")
            val durationUs = if (inputFormat.containsKey(MediaFormat.KEY_DURATION)) {
                inputFormat.getLong(MediaFormat.KEY_DURATION).coerceAtLeast(0L)
            } else 0L
            var sampleRate = if (inputFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                inputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            } else 44_100
            var channels = if (inputFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                inputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            } else 2

            extractor.selectTrack(trackIndex)
            val decoder = MediaCodec.createDecoderByType(mime).also {
                codec = it
                it.configure(inputFormat, null, null, 0)
                it.start()
            }

            val bufferInfo = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            var scratch = ByteArray(0)
            var lastReportedPercent = -1

            BufferedOutputStream(FileOutputStream(outputPcmFile), OUTPUT_BUFFER_BYTES).use { out ->
                while (!outputDone) {
                    if (!inputDone) {
                        val inIndex = decoder.dequeueInputBuffer(TIMEOUT_US)
                        if (inIndex >= 0) {
                            val inBuffer = decoder.getInputBuffer(inIndex)
                            val sampleSize = if (inBuffer != null) extractor.readSampleData(inBuffer, 0) else -1
                            if (sampleSize < 0) {
                                decoder.queueInputBuffer(inIndex, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                decoder.queueInputBuffer(inIndex, 0, sampleSize, extractor.sampleTime.coerceAtLeast(0L), 0)
                                extractor.advance()
                            }
                        }
                    }

                    val outIndex = decoder.dequeueOutputBuffer(bufferInfo, TIMEOUT_US)
                    when {
                        outIndex >= 0 -> {
                            val outBuffer = decoder.getOutputBuffer(outIndex)
                            if (outBuffer != null && bufferInfo.size > 0) {
                                if (scratch.size < bufferInfo.size) scratch = ByteArray(bufferInfo.size)
                                outBuffer.position(bufferInfo.offset)
                                outBuffer.limit(bufferInfo.offset + bufferInfo.size)
                                outBuffer.get(scratch, 0, bufferInfo.size)
                                out.write(scratch, 0, bufferInfo.size)
                            }
                            if (durationUs > 0L && bufferInfo.presentationTimeUs > 0L) {
                                val fraction = (bufferInfo.presentationTimeUs.toFloat() / durationUs.toFloat()).coerceIn(0f, 1f)
                                val pct = (fraction * 100f).toInt()
                                if (pct != lastReportedPercent) {
                                    lastReportedPercent = pct
                                    onProgress(fraction)
                                }
                            }
                            decoder.releaseOutputBuffer(outIndex, false)
                            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                outputDone = true
                            }
                        }
                        outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            val format = decoder.outputFormat
                            if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                                sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                            }
                            if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                                channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                            }
                        }
                    }
                }
            }
            if (outputPcmFile.length() <= 0L) throw IOException("Decodificación PCM vacía")
            onProgress(1f)
            return DecodedPcmInfo(outputPcmFile, sampleRate, channels, durationUs / 1000L)
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    fun readDurationMs(context: Context, uriString: String): Long {
        val retriever = MediaMetadataRetriever()
        return runCatching {
            val uri = Uri.parse(uriString)
            if (uri.scheme == "content") {
                retriever.setDataSource(context, uri)
            } else {
                retriever.setDataSource(uri.path ?: uriString)
            }
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        }.onFailure { error ->
            Log.w(PlaybackConstants.LOG_TAG, "No se pudo leer duración de $uriString", error)
        }.getOrDefault(0L).also {
            runCatching { retriever.release() }
        }
    }
}
