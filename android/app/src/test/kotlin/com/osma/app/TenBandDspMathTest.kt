package com.osma.app

import com.osma.app.domain.model.DspAudioConfig
import com.osma.app.media.TenBandPcmDsp
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt

class TenBandDspMathTest {

    @Test
    fun flatConfigLeavesSamplesUnchanged() {
        val dsp = TenBandPcmDsp()
        val input = ShortArray(200) { idx -> ((idx * 173) % 10000 - 5000).toShort() }
        val expected = input.copyOf()
        dsp.processPcm16(input, input.size, 2, 48000, DspAudioConfig(eqEnabled = true))
        assertArrayEquals(expected, input)
    }

    @Test
    fun peakingBoostAtOneKhzIncreasesSineRms() {
        val sampleRate = 48000
        val frames = 1024
        val flat = generateStereoSine(frames, sampleRate, 1000.0, 8000.0)
        val boosted = flat.copyOf()
        val gains = FloatArray(10).also { it[5] = 6f } // 1 kHz

        TenBandPcmDsp().processPcm16(
            samples = boosted,
            sampleCount = boosted.size,
            channels = 2,
            sampleRateHz = sampleRate,
            config = DspAudioConfig(eqEnabled = true, bandGainsDb = gains)
        )

        val flatRms = rmsOfSecondHalf(flat)
        val boostedRms = rmsOfSecondHalf(boosted)
        assertTrue("Expected boosted RMS ($boostedRms) > flat RMS ($flatRms)", boostedRms > flatRms * 1.4)
    }

    @Test
    fun monoAndFullLeftBalanceWorkAsExpected() {
        val monoInput = ShortArray(8) { idx -> if (idx % 2 == 0) 10000 else 0 }
        TenBandPcmDsp().processPcm16(
            monoInput, monoInput.size, 2, 48000,
            DspAudioConfig(monoEnabled = true)
        )
        assertEquals(monoInput[0], monoInput[1])
        assertTrue(abs(monoInput[0].toInt() - 5000) <= 5)

        val balInput = ShortArray(8) { 10000 }
        TenBandPcmDsp().processPcm16(
            balInput, balInput.size, 2, 48000,
            DspAudioConfig(balance = -1f)
        )
        assertTrue(balInput[0] > 9900)
        assertEquals(0, balInput[1].toInt())
    }

    @Test
    fun crossfeedBlendsLeftSignalIntoSilentRightChannel() {
        val input = ShortArray(200) { idx -> if (idx % 2 == 0) 12000 else 0 }
        TenBandPcmDsp().processPcm16(
            input, input.size, 2, 48000,
            DspAudioConfig(crossfeedPercent = 100)
        )
        val rightEnergy = input.filterIndexed { idx, _ -> idx % 2 == 1 }.maxOf { abs(it.toInt()) }
        assertTrue("Expected crossfeed bleed into right channel, got $rightEnergy", rightEnergy > 300)
    }

    private fun generateStereoSine(frames: Int, sampleRate: Int, freqHz: Double, amp: Double): ShortArray {
        val out = ShortArray(frames * 2)
        for (i in 0 until frames) {
            val s = (sin(2.0 * PI * freqHz * i / sampleRate) * amp).toInt().toShort()
            out[i * 2] = s
            out[i * 2 + 1] = s
        }
        return out
    }

    private fun rmsOfSecondHalf(samples: ShortArray): Double {
        val start = samples.size / 2
        var sumSq = 0.0
        for (i in start until samples.size) {
            val v = samples[i].toDouble()
            sumSq += v * v
        }
        return sqrt(sumSq / (samples.size - start))
    }
}
