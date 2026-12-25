package com.ytma.app.media

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Publica energia de bajos/beat (0..1) y 16 bandas visuales extraidas del PCM decodificado
 * sin necesitar permiso de microfono.
 */
class AudioBeatMonitor {
    @Volatile
    var analysisEnabled: Boolean = true

    private val _bassEnergy = MutableStateFlow(0f)
    val bassEnergy: StateFlow<Float> = _bassEnergy.asStateFlow()

    private val _waveBands = MutableStateFlow(List(WAVE_BAND_COUNT) { 0f })
    val waveBands: StateFlow<List<Float>> = _waveBands.asStateFlow()

    fun publish(bass: Float, bands: List<Float>) {
        _bassEnergy.value = bass.coerceIn(0f, 1f)
        _waveBands.value = bands
    }

    fun reset() {
        _bassEnergy.value = 0f
        _waveBands.value = List(WAVE_BAND_COUNT) { 0f }
    }

    companion object {
        const val WAVE_BAND_COUNT = 16
    }
}

/**
 * Motor matematico puro (testeable en JVM) para aislar energia de sub-bass/beat
 * con filtro pasa-bajos 1-polo, AGC adaptativo y ataque rapido / caida suave.
 */
class BeatEnergyEstimator(private val bandCount: Int = AudioBeatMonitor.WAVE_BAND_COUNT) {
    private var lowPassState = 0f
    private var peakBass = 0.08f
    private var smoothedBass = 0f
    private val smoothedBands = FloatArray(bandCount)

    fun processPcm16(samples: ShortArray, sampleCount: Int, channels: Int, sampleRateHz: Int): Pair<Float, List<Float>> {
        val safeChannels = channels.coerceAtLeast(1)
        val frames = sampleCount / safeChannels
        if (frames <= 0) return smoothedBass to smoothedBands.toList()

        // Coeficiente pasa-bajos 1-polo (~150 Hz) para aislar bombo/bajo.
        val alpha = (2.0 * Math.PI * 150.0 / sampleRateHz.coerceAtLeast(8000)).toFloat().coerceIn(0.01f, 0.45f)
        var bassSqSum = 0.0
        val bandSums = DoubleArray(bandCount)
        val bandCounts = IntArray(bandCount)
        val framesPerBand = (frames / bandCount).coerceAtLeast(1)

        var frame = 0
        while (frame < frames) {
            val idx = frame * safeChannels
            var mono = samples[idx].toFloat() / 32768f
            if (safeChannels > 1 && idx + 1 < sampleCount) {
                mono = (mono + (samples[idx + 1].toFloat() / 32768f)) * 0.5f
            }
            lowPassState += alpha * (mono - lowPassState)
            bassSqSum += (lowPassState * lowPassState).toDouble()

            val bandIdx = (frame / framesPerBand).coerceIn(0, bandCount - 1)
            bandSums[bandIdx] += abs(mono).toDouble()
            bandCounts[bandIdx] += 1
            frame++
        }

        val bassRms = sqrt(bassSqSum / frames).toFloat()
        peakBass = maxOf(bassRms, peakBass * 0.992f, 0.06f)
        val normalizedBass = ((bassRms / peakBass) - 0.12f).coerceIn(0f, 1f)
        val shapedBass = normalizedBass * normalizedBass
        smoothedBass = if (shapedBass > smoothedBass) {
            smoothedBass * 0.35f + shapedBass * 0.65f
        } else {
            smoothedBass * 0.80f + shapedBass * 0.20f
        }

        val outputBands = ArrayList<Float>(bandCount)
        for (i in 0 until bandCount) {
            val avg = if (bandCounts[i] > 0) (bandSums[i] / bandCounts[i]).toFloat() else 0f
            val norm = (avg / (peakBass * 1.15f)).coerceIn(0f, 1f)
            val prev = smoothedBands[i]
            val next = if (norm > prev) prev * 0.4f + norm * 0.6f else prev * 0.78f + norm * 0.22f
            smoothedBands[i] = next
            outputBands.add(next)
        }
        return smoothedBass to outputBands
    }

    fun reset() {
        lowPassState = 0f
        peakBass = 0.08f
        smoothedBass = 0f
        smoothedBands.fill(0f)
    }
}
