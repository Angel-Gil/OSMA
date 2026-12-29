package com.osma.app.media

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import com.osma.app.data.repository.MusicRepository
import com.osma.app.domain.model.ActiveDownloadProgress
import com.osma.app.domain.model.StreamInfo
import com.osma.app.domain.model.StreamSourceType
import com.osma.app.domain.model.YoutubeVideo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer

/**
 * Descarga videos de YouTube en formato `.mp4` (H.264 adaptativo + AAC muxado sin recodificar
 * mediante `MediaMuxer`, o MP4 progresivo directo) exclusivamente para el Modo YouTube oculto.
 */
class VideoMp4Downloader(
    private val context: Context,
    private val repository: MusicRepository
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _activeProgress = MutableStateFlow<ActiveDownloadProgress?>(null)
    val activeProgress: StateFlow<ActiveDownloadProgress?> = _activeProgress.asStateFlow()

    private val _completionNotice = MutableStateFlow<String?>(null)
    val completionNotice: StateFlow<String?> = _completionNotice.asStateFlow()

    fun consumeCompletionNotice() {
        _completionNotice.value = null
    }

    fun enqueueMp4Download(video: YoutubeVideo, maxHeight: Int, treeUriString: String?) {
        if (_activeProgress.value != null) {
            _completionNotice.value = "Ya hay un video descargándose…"
            return
        }
        scope.launch {
            val stagingDir = File(context.cacheDir, "yt_video_dl_${video.id}").apply {
                deleteRecursively()
                mkdirs()
            }
            try {
                emitProgress(video, 2, "Resolviendo video…")
                val vStream = repository.resolveVideoDownloadStream(video.id, maxHeight)
                if (vStream.isHls) {
                    throw IOException("Este video solo está disponible en HLS; prueba descargarlo como MP3.")
                }

                val safeStem = sanitizeFileStem("${video.title} - ${video.channelName}")
                val videoStreamInfo = StreamInfo(
                    videoId = video.id,
                    url = vStream.url,
                    userAgent = vStream.userAgent,
                    isHls = false,
                    sourceType = StreamSourceType.VISION_OS_PROGRESSIVE,
                    mimeType = vStream.mimeType,
                    itag = 0,
                    bitrateBps = null,
                    contentLength = vStream.contentLength,
                    durationMs = vStream.durationMs,
                    loudnessDb = vStream.loudnessDb
                )

                val finalFile: File
                val audioUrl = vStream.audioUrl
                if (audioUrl != null) {
                    val videoRes = StreamFileDownloader.download(
                        stream = videoStreamInfo,
                        targetDir = File(stagingDir, "v"),
                        videoId = "${video.id}_v"
                    ) { frac -> emitProgress(video, (5 + frac * 60).toInt(), "Descargando video…") }

                    val audioStreamInfo = videoStreamInfo.copy(
                        url = audioUrl,
                        mimeType = "audio/mp4",
                        contentLength = vStream.audioContentLength
                    )
                    val audioRes = StreamFileDownloader.download(
                        stream = audioStreamInfo,
                        targetDir = File(stagingDir, "a"),
                        videoId = "${video.id}_a"
                    ) { frac -> emitProgress(video, (65 + frac * 25).toInt(), "Descargando audio…") }

                    emitProgress(video, 92, "Combinando video y audio…")
                    val muxedOut = File(stagingDir, "$safeStem.mp4")
                    muxVideoAndAudio(videoRes.file, audioRes.file, muxedOut)
                    finalFile = muxedOut
                } else {
                    val muxedRes = StreamFileDownloader.download(
                        stream = videoStreamInfo,
                        targetDir = File(stagingDir, "m"),
                        videoId = video.id
                    ) { frac -> emitProgress(video, (5 + frac * 88).toInt(), "Descargando MP4…") }
                    finalFile = muxedRes.file
                }

                emitProgress(video, 96, "Guardando en galería…")
                val exported = DownloadStorageTarget.exportVideoFile(
                    context = context,
                    sourceFile = finalFile,
                    fileStem = safeStem,
                    treeUriString = treeUriString
                )
                _completionNotice.value = "Video guardado: ${exported.fileName} (${exported.displayFolder})"
            } catch (error: Exception) {
                _completionNotice.value = error.message ?: "No se pudo descargar el video MP4"
            } finally {
                _activeProgress.value = null
                stagingDir.deleteRecursively()
            }
        }
    }

    private fun emitProgress(video: YoutubeVideo, percent: Int, stageLabel: String) {
        _activeProgress.value = ActiveDownloadProgress(
            currentTitle = video.title,
            completedCount = 0,
            totalCount = 1,
            currentTrackFraction = (percent.coerceIn(0, 100) / 100f),
            stageLabel = stageLabel,
            currentTrackId = video.id
        )
    }

    private fun muxVideoAndAudio(videoFile: File, audioFile: File, outputFile: File) {
        val muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        val videoExtractor = MediaExtractor()
        val audioExtractor = MediaExtractor()
        try {
            videoExtractor.setDataSource(videoFile.absolutePath)
            val vTrackIndex = findTrackByPrefix(videoExtractor, "video/")
                ?: throw IOException("Sin pista de video en archivo temporal")
            videoExtractor.selectTrack(vTrackIndex)
            val vFormat = videoExtractor.getTrackFormat(vTrackIndex)
            val outVideoTrack = muxer.addTrack(vFormat)

            audioExtractor.setDataSource(audioFile.absolutePath)
            val aTrackIndex = findTrackByPrefix(audioExtractor, "audio/")
                ?: throw IOException("Sin pista de audio en archivo temporal")
            audioExtractor.selectTrack(aTrackIndex)
            val aFormat = audioExtractor.getTrackFormat(aTrackIndex)
            val outAudioTrack = muxer.addTrack(aFormat)

            muxer.start()
            copyTrackSamples(videoExtractor, muxer, outVideoTrack)
            copyTrackSamples(audioExtractor, muxer, outAudioTrack)
            muxer.stop()
        } finally {
            runCatching { videoExtractor.release() }
            runCatching { audioExtractor.release() }
            runCatching { muxer.release() }
        }
    }

    private fun findTrackByPrefix(extractor: MediaExtractor, prefix: String): Int? {
        for (i in 0 until extractor.trackCount) {
            val mime = extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME).orEmpty()
            if (mime.startsWith(prefix)) return i
        }
        return null
    }

    private fun copyTrackSamples(extractor: MediaExtractor, muxer: MediaMuxer, outputTrack: Int) {
        val buffer = ByteBuffer.allocate(512 * 1024)
        val info = MediaCodec.BufferInfo()
        while (true) {
            buffer.clear()
            val sampleSize = extractor.readSampleData(buffer, 0)
            if (sampleSize < 0) break
            info.offset = 0
            info.size = sampleSize
            info.presentationTimeUs = extractor.sampleTime
            info.flags = if ((extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
                MediaCodec.BUFFER_FLAG_KEY_FRAME
            } else {
                0
            }
            muxer.writeSampleData(outputTrack, buffer, info)
            extractor.advance()
        }
    }

    private fun sanitizeFileStem(raw: String): String =
        raw.replace(Regex("""[\\/:*?"<>|]"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .take(100)
            .ifBlank { "youtube_video" }
}
