package com.osma.app.media

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.os.Build
import android.util.Log
import com.osma.app.constants.PlaybackConstants
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer

data class RemuxedAudioResult(
    val file: File,
    val extension: String,
    val mimeType: String,
    val isHlsFallback: Boolean
)

/**
 * Convierte streams DASH/HLS descargados en archivos estandar `.m4a` u `.opus`.
 * Filtra estrictamente el PID de audio y tramas ADTS en MPEG-TS para evitar cortes a ~7 s.
 */
object AudioContainerRemuxer {

    private const val COPY_BUFFER_BYTES = 256 * 1024
    private const val TS_PACKET_SIZE = 188
    private const val TS_SYNC_BYTE: Byte = 0x47

    fun remuxToStandardContainer(
        downloaded: DownloadedFileResult,
        streamMimeType: String,
        stagingDir: File,
        videoId: String
    ): RemuxedAudioResult {
        if (!stagingDir.exists()) stagingDir.mkdirs()
        return if (downloaded.isHls) {
            remuxHlsDirectory(downloaded.file, stagingDir, videoId)
        } else {
            remuxProgressiveFile(downloaded.file, streamMimeType, stagingDir, videoId)
        }
    }

    private fun remuxProgressiveFile(
        inputFile: File,
        streamMimeType: String,
        stagingDir: File,
        videoId: String
    ): RemuxedAudioResult {
        val lowerMime = streamMimeType.lowercase()
        val isWebmOpus = lowerMime.contains("webm") || lowerMime.contains("opus")
        return if (isWebmOpus && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val output = File(stagingDir, "${videoId}_tagged.opus")
            if (runMuxer(inputFile, output, MediaMuxer.OutputFormat.MUXER_OUTPUT_OGG)) {
                RemuxedAudioResult(output, "opus", "audio/ogg", isHlsFallback = false)
            } else {
                RemuxedAudioResult(inputFile, "webm", "audio/webm", isHlsFallback = false)
            }
        } else if (!isWebmOpus) {
            val output = File(stagingDir, "${videoId}_tagged.m4a")
            if (runMuxer(inputFile, output, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)) {
                RemuxedAudioResult(output, "m4a", "audio/mp4", isHlsFallback = false)
            } else {
                RemuxedAudioResult(inputFile, "m4a", "audio/mp4", isHlsFallback = false)
            }
        } else {
            RemuxedAudioResult(inputFile, "webm", "audio/webm", isHlsFallback = false)
        }
    }

    private fun remuxHlsDirectory(
        playlistFile: File,
        stagingDir: File,
        videoId: String
    ): RemuxedAudioResult {
        val hlsDir = playlistFile.parentFile ?: return RemuxedAudioResult(
            playlistFile, "m3u8", "application/x-mpegURL", isHlsFallback = true
        )
        val initFiles = hlsDir.listFiles { f -> f.name.startsWith("init_") && f.name.endsWith(".bin") }
            ?.sortedBy { it.name }.orEmpty()
        val segFiles = hlsDir.listFiles { f -> f.name.startsWith("seg_") && f.name.endsWith(".bin") }
            ?.sortedBy { it.name }.orEmpty()

        if (segFiles.isEmpty()) {
            return RemuxedAudioResult(playlistFile, "m3u8", "application/x-mpegURL", isHlsFallback = true)
        }

        val combinedTemp = File(stagingDir, "${videoId}_combined.tmp")
        val outputM4a = File(stagingDir, "${videoId}_tagged.m4a")
        return try {
            val ok = if (initFiles.isNotEmpty()) {
                concatFiles(initFiles + segFiles, combinedTemp)
                runMuxer(combinedTemp, outputM4a, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            } else if (looksLikeMpegTs(segFiles.first())) {
                extractAudioAdtsFromMpegTs(segFiles, combinedTemp)
                runMuxer(combinedTemp, outputM4a, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            } else {
                concatFiles(segFiles, combinedTemp)
                runMuxer(combinedTemp, outputM4a, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            }
            if (ok) {
                RemuxedAudioResult(outputM4a, "m4a", "audio/mp4", isHlsFallback = false)
            } else {
                RemuxedAudioResult(playlistFile, "m3u8", "application/x-mpegURL", isHlsFallback = true)
            }
        } finally {
            if (combinedTemp.exists()) combinedTemp.delete()
        }
    }

    private fun runMuxer(inputFile: File, outputFile: File, format: Int): Boolean {
        if (outputFile.exists()) outputFile.delete()
        val extractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        return try {
            extractor.setDataSource(inputFile.absolutePath)
            val audioTrackIndex = (0 until extractor.trackCount).firstOrNull { index ->
                extractor.getTrackFormat(index).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: return false
            val trackFormat = extractor.getTrackFormat(audioTrackIndex)
            extractor.selectTrack(audioTrackIndex)

            muxer = MediaMuxer(outputFile.absolutePath, format)
            val targetTrack = muxer.addTrack(trackFormat)
            muxer.start()

            val buffer = ByteBuffer.allocate(COPY_BUFFER_BYTES)
            val info = MediaCodec.BufferInfo()
            var lastPtsUs = 0L
            while (true) {
                val sampleSize = extractor.readSampleData(buffer, 0)
                if (sampleSize < 0) break
                val rawPts = extractor.sampleTime.coerceAtLeast(0L)
                // MediaMuxer exige PTS monotonicamente crecientes entre segmentos concatenados.
                val safePts = if (rawPts >= lastPtsUs) rawPts else lastPtsUs + 1_000L
                lastPtsUs = safePts
                info.offset = 0
                info.size = sampleSize
                info.presentationTimeUs = safePts
                info.flags = extractor.sampleFlags
                muxer.writeSampleData(targetTrack, buffer, info)
                extractor.advance()
            }
            muxer.stop()
            outputFile.exists() && outputFile.length() > 0L
        } catch (error: Exception) {
            Log.w(PlaybackConstants.LOG_TAG, "No se pudo remuxear ${inputFile.name}", error)
            if (outputFile.exists()) outputFile.delete()
            false
        } finally {
            runCatching { muxer?.release() }
            runCatching { extractor.release() }
        }
    }

    private fun concatFiles(sources: List<File>, destination: File) {
        FileOutputStream(destination).use { out ->
            sources.forEach { src -> src.inputStream().use { it.copyTo(out) } }
        }
    }

    private fun looksLikeMpegTs(file: File): Boolean = runCatching {
        file.inputStream().use { input -> input.read() == TS_SYNC_BYTE.toInt() }
    }.getOrDefault(false)

    private fun extractAudioAdtsFromMpegTs(segments: List<File>, destination: File) {
        FileOutputStream(destination).use { output ->
            var lockedAudioPid: Int? = null
            val pesBuffer = ByteArrayOutputStream()

            for (segment in segments) {
                val data = segment.readBytes()
                var offset = 0
                while (offset + TS_PACKET_SIZE <= data.size) {
                    if (data[offset] != TS_SYNC_BYTE) {
                        offset += 1
                        continue
                    }
                    val pusi = (data[offset + 1].toInt() and 0x40) != 0
                    val pid = ((data[offset + 1].toInt() and 0x1F) shl 8) or (data[offset + 2].toInt() and 0xFF)
                    val afc = (data[offset + 3].toInt() and 0x30) shr 4
                    if (pid == 0x0000 || pid == 0x0001 || pid == 0x0011 || pid == 0x1FFF || afc == 2) {
                        offset += TS_PACKET_SIZE
                        continue
                    }
                    var pos = offset + 4
                    if (afc == 3 && pos < offset + TS_PACKET_SIZE) {
                        pos += 1 + (data[pos].toInt() and 0xFF)
                    }
                    if (pos >= offset + TS_PACKET_SIZE) {
                        offset += TS_PACKET_SIZE
                        continue
                    }

                    if (lockedAudioPid == null && pusi && isAudioPesStart(data, pos, offset + TS_PACKET_SIZE)) {
                        lockedAudioPid = pid
                    }
                    if (pid == lockedAudioPid) {
                        if (pusi && pesBuffer.size() > 0) {
                            writeValidAdtsFrames(pesBuffer.toByteArray(), output)
                            pesBuffer.reset()
                        }
                        pesBuffer.write(data, pos, (offset + TS_PACKET_SIZE) - pos)
                    }
                    offset += TS_PACKET_SIZE
                }
            }
            if (pesBuffer.size() > 0) {
                writeValidAdtsFrames(pesBuffer.toByteArray(), output)
            }
        }
    }

    private fun isAudioPesStart(data: ByteArray, start: Int, limit: Int): Boolean {
        if (start + 4 > limit) return false
        return data[start] == 0.toByte() &&
            data[start + 1] == 0.toByte() &&
            data[start + 2] == 1.toByte() &&
            (data[start + 3].toInt() and 0xFF) in 0xC0..0xDF
    }

    private fun writeValidAdtsFrames(pes: ByteArray, output: FileOutputStream) {
        if (pes.size < 9 || !isAudioPesStart(pes, 0, pes.size)) return
        val headerDataLen = pes[8].toInt() and 0xFF
        var pos = 9 + headerDataLen
        // Extrae solo tramas ADTS completas para evitar basura PSI que corta el muxer en 7 s.
        while (pos + 7 <= pes.size) {
            val b0 = pes[pos].toInt() and 0xFF
            val b1 = pes[pos + 1].toInt() and 0xFF
            if (b0 != 0xFF || (b1 and 0xF6) != 0xF0) {
                pos += 1
                continue
            }
            val b3 = pes[pos + 3].toInt() and 0xFF
            val b4 = pes[pos + 4].toInt() and 0xFF
            val b5 = pes[pos + 5].toInt() and 0xFF
            val frameLength = ((b3 and 0x03) shl 11) or (b4 shl 3) or ((b5 and 0xE0) shr 5)
            if (frameLength < 7 || pos + frameLength > pes.size) break
            output.write(pes, pos, frameLength)
            pos += frameLength
        }
    }
}
