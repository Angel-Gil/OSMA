package com.ytma.app.media

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import com.ytma.app.domain.model.DspAudioConfig
import com.ytma.app.domain.model.ISO_TEN_BAND_HZ
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tanh

/**
 * Motor DSP PCM16 de 10 bandas biquad (RBJ peaking EQ) + Mono + Crossfeed + Balance L/R.
 * Funciona en cualquier telefono Android sin depender de las 5 bandas de `AudioEffect`.
 */
class TenBandPcmDsp {

    private var cachedSampleRate = -1
    private val cachedGains = FloatArray(BAND_COUNT) { Float.NaN }
    private val activeBands = BooleanArray(BAND_COUNT)

    private val b0 = FloatArray(BAND_COUNT)
    private val b1 = FloatArray(BAND_COUNT)
    private val b2 = FloatArray(BAND_COUNT)
    private val a1 = FloatArray(BAND_COUNT)
    private val a2 = FloatArray(BAND_COUNT)

    // Estado Direct Form II Transposed por banda y canal (estereo hasta 2 canales).
    private val z1 = Array(BAND_COUNT) { FloatArray(MAX_CHANNELS) }
    private val z2 = Array(BAND_COUNT) { FloatArray(MAX_CHANNELS) }

    // Filtro pasa-bajos de un polo (~700 Hz) para el crossfeed de audifonos.
    private var lpLeft = 0f
    private var lpRight = 0f
    private var cachedCrossfeedAlpha = 0f

    fun processPcm16(
        samples: ShortArray,
        sampleCount: Int,
        channels: Int,
        sampleRateHz: Int,
        config: DspAudioConfig
    ) {
        if (sampleCount <= 0 || channels <= 0 || sampleRateHz <= 0) return
        val hasEq = config.eqEnabled && hasAnyNonZeroGain(config.bandGainsDb)
        val hasBalance = abs(config.balance) >= 0.01f
        val hasCrossfeed = config.crossfeedPercent > 0 && channels == 2
        val hasMono = config.monoEnabled && channels == 2
        if (!hasEq && !hasBalance && !hasCrossfeed && !hasMono) return

        if (hasEq) {
            ensureCoefficients(sampleRateHz, config.bandGainsDb)
        }
        if (hasCrossfeed && sampleRateHz != cachedSampleRate) {
            cachedCrossfeedAlpha = computeLowPassAlpha(sampleRateHz, CROSSFEED_CUTOFF_HZ)
        } else if (hasCrossfeed && cachedCrossfeedAlpha == 0f) {
            cachedCrossfeedAlpha = computeLowPassAlpha(sampleRateHz, CROSSFEED_CUTOFF_HZ)
        }

        val leftGain = if (config.balance > 0f) (1f - config.balance).coerceIn(0f, 1f) else 1f
        val rightGain = if (config.balance < 0f) (1f + config.balance).coerceIn(0f, 1f) else 1f
        val crossfeedMix = (config.crossfeedPercent.coerceIn(0, 100) / 100f) * MAX_CROSSFEED_MIX
        val safeChannels = channels.coerceAtMost(MAX_CHANNELS)

        if (channels == 2) {
            var i = 0
            while (i + 1 < sampleCount) {
                var left = samples[i].toFloat() * INV_PCM16_MAX
                var right = samples[i + 1].toFloat() * INV_PCM16_MAX

                if (hasEq) {
                    left = applyEq(left, 0)
                    right = applyEq(right, 1)
                }
                if (hasMono) {
                    val mid = (left + right) * 0.5f
                    left = mid
                    right = mid
                } else if (hasCrossfeed) {
                    lpLeft += cachedCrossfeedAlpha * (left - lpLeft)
                    lpRight += cachedCrossfeedAlpha * (right - lpRight)
                    val dry = 1f - crossfeedMix * 0.35f
                    val nextL = left * dry + lpRight * crossfeedMix
                    val nextR = right * dry + lpLeft * crossfeedMix
                    left = nextL
                    right = nextR
                }
                if (hasBalance) {
                    left *= leftGain
                    right *= rightGain
                }

                samples[i] = toPcm16(left)
                samples[i + 1] = toPcm16(right)
                i += 2
            }
        } else {
            for (i in 0 until sampleCount) {
                val ch = i % safeChannels
                var s = samples[i].toFloat() * INV_PCM16_MAX
                if (hasEq) {
                    s = applyEq(s, ch)
                }
                samples[i] = toPcm16(s)
            }
        }
    }

    fun reset() {
        for (band in 0 until BAND_COUNT) {
            z1[band].fill(0f)
            z2[band].fill(0f)
        }
        lpLeft = 0f
        lpRight = 0f
    }

    private fun applyEq(input: Float, channel: Int): Float {
        var x = input
        for (band in 0 until BAND_COUNT) {
            if (!activeBands[band]) continue
            val s1 = z1[band][channel]
            val s2 = z2[band][channel]
            val y = b0[band] * x + s1
            z1[band][channel] = b1[band] * x - a1[band] * y + s2
            z2[band][channel] = b2[band] * x - a2[band] * y
            x = y
        }
        return x
    }

    private fun ensureCoefficients(sampleRateHz: Int, gainsDb: FloatArray) {
        val sampleRateChanged = sampleRateHz != cachedSampleRate
        if (sampleRateChanged) {
            cachedSampleRate = sampleRateHz
            cachedCrossfeedAlpha = computeLowPassAlpha(sampleRateHz, CROSSFEED_CUTOFF_HZ)
        }
        for (band in 0 until BAND_COUNT) {
            val gainDb = gainsDb.getOrElse(band) { 0f }.coerceIn(-12f, 12f)
            if (!sampleRateChanged && abs(gainDb - cachedGains[band]) < 0.01f) continue
            cachedGains[band] = gainDb
            if (abs(gainDb) < 0.05f || ISO_TEN_BAND_HZ[band] >= sampleRateHz * 0.48f) {
                activeBands[band] = false
                continue
            }
            activeBands[band] = true
            val freq = ISO_TEN_BAND_HZ[band].toFloat()
            val amp = 10.0.pow(gainDb / 40.0)
            val w0 = 2.0 * PI * freq / sampleRateHz
            val cosW0 = cos(w0)
            val sinW0 = sin(w0)
            val alpha = sinW0 / (2.0 * PEAKING_Q)
            val norm = 1.0 + alpha / amp

            b0[band] = ((1.0 + alpha * amp) / norm).toFloat()
            b1[band] = ((-2.0 * cosW0) / norm).toFloat()
            b2[band] = ((1.0 - alpha * amp) / norm).toFloat()
            a1[band] = ((-2.0 * cosW0) / norm).toFloat()
            a2[band] = ((1.0 - alpha / amp) / norm).toFloat()
        }
    }

    private fun hasAnyNonZeroGain(gainsDb: FloatArray): Boolean {
        for (i in 0 until minOf(BAND_COUNT, gainsDb.size)) {
            if (abs(gainsDb[i]) >= 0.05f) return true
        }
        return false
    }

    private fun computeLowPassAlpha(sampleRateHz: Int, cutoffHz: Float): Float {
        val dt = 1f / sampleRateHz
        val rc = 1f / (2f * PI.toFloat() * cutoffHz)
        return (dt / (rc + dt)).coerceIn(0.01f, 0.99f)
    }

    private fun toPcm16(sample: Float): Short {
        val safe = if (abs(sample) > 0.9f) tanh(sample.toDouble()).toFloat() else sample
        val scaled = (safe * PCM16_MAX).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
        return scaled.toShort()
    }

    companion object {
        const val BAND_COUNT = 10
        private const val MAX_CHANNELS = 2
        private const val PEAKING_Q = 1.41421356
        private const val CROSSFEED_CUTOFF_HZ = 700f
        private const val MAX_CROSSFEED_MIX = 0.30f
        private const val PCM16_MAX = 32767f
        private const val INV_PCM16_MAX = 1f / 32768f
    }
}

@OptIn(UnstableApi::class)
class TenBandDspAudioProcessor(
    private val configProvider: () -> DspAudioConfig
) : BaseAudioProcessor() {

    private val dsp = TenBandPcmDsp()
    private var sampleBuffer = ShortArray(2048)

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat =
        if (inputAudioFormat.encoding == C.ENCODING_PCM_16BIT && inputAudioFormat.channelCount in 1..2) {
            inputAudioFormat
        } else {
            AudioFormat.NOT_SET
        }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val config = configProvider()
        val shouldProcess = inputAudioFormat.encoding == C.ENCODING_PCM_16BIT &&
            (config.eqEnabled || config.monoEnabled || config.crossfeedPercent > 0 || abs(config.balance) >= 0.01f)

        val out = replaceOutputBuffer(remaining)
        if (!shouldProcess) {
            out.put(inputBuffer)
            out.flip()
            return
        }

        val sampleCount = remaining / 2
        if (sampleBuffer.size < sampleCount) {
            sampleBuffer = ShortArray(sampleCount)
        }
        inputBuffer.order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until sampleCount) {
            sampleBuffer[i] = inputBuffer.getShort()
        }
        dsp.processPcm16(
            samples = sampleBuffer,
            sampleCount = sampleCount,
            channels = inputAudioFormat.channelCount,
            sampleRateHz = inputAudioFormat.sampleRate,
            config = config
        )
        out.order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until sampleCount) {
            out.putShort(sampleBuffer[i])
        }
        if (inputBuffer.hasRemaining()) {
            out.put(inputBuffer)
        }
        out.flip()
    }

    override fun onFlush() {
        dsp.reset()
    }

    override fun onReset() {
        dsp.reset()
    }
}
