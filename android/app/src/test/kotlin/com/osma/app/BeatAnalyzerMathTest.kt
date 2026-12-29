package com.osma.app

import com.osma.app.media.BeatEnergyEstimator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

class BeatAnalyzerMathTest {

    @Test
    fun silenceProducesZeroEnergy() {
        val estimator = BeatEnergyEstimator()
        val silence = ShortArray(1024)
        val (bass, bands) = estimator.processPcm16(silence, silence.size, channels = 2, sampleRateHz = 44_100)
        assertEquals(0f, bass, 0.001f)
        assertEquals(16, bands.size)
        assertTrue(bands.all { it == 0f })
    }

    @Test
    fun lowFrequencyKickProducesHigherBassThanSilence() {
        val estimator = BeatEnergyEstimator()
        val kick = ShortArray(2048) { idx ->
            val sampleIdx = idx / 2
            val wave = sin(2.0 * PI * 75.0 * sampleIdx / 44_100.0)
            (wave * 24_000.0).toInt().toShort()
        }
        val (bass, bands) = estimator.processPcm16(kick, kick.size, channels = 2, sampleRateHz = 44_100)
        assertTrue("Expected positive bass energy, got $bass", bass > 0.25f)
        assertTrue("Expected active wave bands", bands.any { it > 0.25f })
    }
}
