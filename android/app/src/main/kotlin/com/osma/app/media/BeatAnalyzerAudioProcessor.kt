package com.osma.app.media

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Intercepta PCM 16-bit decodificado en paso transparente (sin alterar el audio) para
 * alimentar el pulso del cover al beat/bass y el visualizador de ondas.
 */
@OptIn(UnstableApi::class)
class BeatAnalyzerAudioProcessor(
    private val beatMonitor: AudioBeatMonitor,
    private val isActivePlayer: () -> Boolean
) : BaseAudioProcessor() {

    private val estimator = BeatEnergyEstimator()
    private var sampleBuffer = ShortArray(2048)
    private var lastPublishNs = 0L

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        return if (inputAudioFormat.encoding == C.ENCODING_PCM_16BIT) {
            inputAudioFormat
        } else {
            AudioFormat.NOT_SET
        }
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val shouldAnalyze = beatMonitor.analysisEnabled && isActivePlayer() && inputAudioFormat.encoding == C.ENCODING_PCM_16BIT
        if (shouldAnalyze) {
            val nowNs = System.nanoTime()
            if (nowNs - lastPublishNs >= MIN_PUBLISH_INTERVAL_NS) {
                lastPublishNs = nowNs
                val view = inputBuffer.slice().order(ByteOrder.LITTLE_ENDIAN)
                val shortCount = (view.remaining() / 2).coerceAtMost(MAX_ANALYSIS_SAMPLES)
                if (sampleBuffer.size < shortCount) {
                    sampleBuffer = ShortArray(shortCount)
                }
                for (i in 0 until shortCount) {
                    sampleBuffer[i] = view.getShort()
                }
                val (bass, bands) = estimator.processPcm16(
                    samples = sampleBuffer,
                    sampleCount = shortCount,
                    channels = inputAudioFormat.channelCount,
                    sampleRateHz = inputAudioFormat.sampleRate
                )
                beatMonitor.publish(bass, bands)
            }
        }

        val out = replaceOutputBuffer(remaining)
        out.put(inputBuffer)
        out.flip()
    }

    override fun onFlush() {
        estimator.reset()
    }

    override fun onReset() {
        estimator.reset()
    }

    companion object {
        private const val MIN_PUBLISH_INTERVAL_NS = 16_000_000L // ~60 Hz
        private const val MAX_ANALYSIS_SAMPLES = 4096
    }
}
