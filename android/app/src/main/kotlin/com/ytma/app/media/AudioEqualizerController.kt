package com.ytma.app.media

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.Virtualizer
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.ytma.app.constants.PlaybackConstants
import com.ytma.app.data.auth.SecureSessionStore
import com.ytma.app.domain.model.AudioOutputRoute
import com.ytma.app.domain.model.EqualizerBandUi
import com.ytma.app.domain.model.EqualizerPreset
import com.ytma.app.domain.model.EqualizerUiState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.math.roundToInt

/**
 * Controla `Equalizer`, `BassBoost`, `Virtualizer` 3D y `LoudnessEnhancer` con perfiles
 * automaticos independientes para Altavoz vs Audifonos / Bluetooth.
 */
class AudioEqualizerController(
    context: Context,
    private val sessionStore: SecureSessionStore
) {
    private val audioManager = context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var virtualizer: Virtualizer? = null
    private var loudnessEnhancer: LoudnessEnhancer? = null
    private var attachedSessionId: Int = 0
    private var currentTrackLoudnessDb: Float? = null
    private var callbackRegistered = false

    private val _state = MutableStateFlow(loadStateForRoute(detectCurrentRoute()))
    val state: StateFlow<EqualizerUiState> = _state.asStateFlow()

    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) {
            refreshOutputRouteProfile()
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) {
            refreshOutputRouteProfile()
        }
    }

    init {
        runCatching {
            audioManager.registerAudioDeviceCallback(deviceCallback, Handler(Looper.getMainLooper()))
            callbackRegistered = true
        }
    }

    fun attachAudioSession(audioSessionId: Int) {
        if (audioSessionId <= 0 || audioSessionId == attachedSessionId) return
        releaseEffects()
        attachedSessionId = audioSessionId

        runCatching {
            val eq = Equalizer(0, audioSessionId)
            val range = eq.bandLevelRange
            val minMb = range.getOrNull(0)?.toInt() ?: -1500
            val maxMb = range.getOrNull(1)?.toInt() ?: 1500
            val route = _state.value.activeOutputRoute
            val savedLevels = sessionStore.getEqBandLevelsMb(route)
            val count = eq.numberOfBands.toInt()

            val bands = (0 until count).map { idx ->
                val centerHz = eq.getCenterFreq(idx.toShort()) / 1000
                val level = (savedLevels.getOrNull(idx) ?: 0).coerceIn(minMb, maxMb)
                EqualizerBandUi(index = idx, centerHz = centerHz, levelMb = level)
            }
            _state.update { it.copy(minLevelMb = minMb, maxLevelMb = maxMb, bands = bands) }
            equalizer = eq
            applyStateToHardware()
        }.onFailure { error ->
            Log.w(PlaybackConstants.LOG_TAG, "Equalizer DSP no disponible", error)
        }

        runCatching {
            bassBoost = BassBoost(0, audioSessionId)
            applyBassBoostToHardware()
        }.onFailure { error ->
            Log.w(PlaybackConstants.LOG_TAG, "BassBoost DSP no disponible", error)
        }

        runCatching {
            @Suppress("DEPRECATION")
            virtualizer = Virtualizer(0, audioSessionId)
            applyVirtualizerToHardware()
        }.onFailure { error ->
            Log.w(PlaybackConstants.LOG_TAG, "Virtualizer DSP no disponible", error)
        }

        runCatching {
            loudnessEnhancer = LoudnessEnhancer(audioSessionId)
            applyLoudnessToHardware()
        }.onFailure { error ->
            Log.w(PlaybackConstants.LOG_TAG, "LoudnessEnhancer no disponible", error)
        }
    }

    fun setVolumeNormalizationEnabled(enabled: Boolean) {
        sessionStore.setVolumeNormalizationEnabled(enabled)
        _state.update { it.copy(volumeNormalizationEnabled = enabled) }
        applyLoudnessToHardware()
    }

    fun applyTrackLoudness(loudnessDb: Float?) {
        currentTrackLoudnessDb = loudnessDb
        applyLoudnessToHardware()
    }

    fun setEnabled(enabled: Boolean) {
        val route = _state.value.activeOutputRoute
        sessionStore.setEqEnabled(enabled, route)
        _state.update { it.copy(enabled = enabled) }
        applyStateToHardware()
        applyBassBoostToHardware()
        applyVirtualizerToHardware()
    }

    fun selectPreset(preset: EqualizerPreset) {
        val current = _state.value
        val route = current.activeOutputRoute
        val updatedBands = current.bands.mapIndexed { idx, band ->
            val gainDb = preset.gainsDb.getOrElse(idx) { 0f }
            val levelMb = (gainDb * 100f).roundToInt().coerceIn(current.minLevelMb, current.maxLevelMb)
            band.copy(levelMb = levelMb)
        }
        sessionStore.setEqPreset(preset, route)
        sessionStore.setEqBandLevelsMb(updatedBands.map { it.levelMb }, route)
        _state.update { it.copy(preset = preset, bands = updatedBands) }
        applyStateToHardware()
    }

    fun setBandLevel(bandIndex: Int, levelMb: Int) {
        val current = _state.value
        val route = current.activeOutputRoute
        val clamped = levelMb.coerceIn(current.minLevelMb, current.maxLevelMb)
        val updatedBands = current.bands.map { band ->
            if (band.index == bandIndex) band.copy(levelMb = clamped) else band
        }
        sessionStore.setEqPreset(EqualizerPreset.CUSTOM, route)
        sessionStore.setEqBandLevelsMb(updatedBands.map { it.levelMb }, route)
        _state.update { it.copy(preset = EqualizerPreset.CUSTOM, bands = updatedBands) }
        runCatching {
            if (current.enabled) equalizer?.setBandLevel(bandIndex.toShort(), clamped.toShort())
        }
    }

    fun setBassBoostPercent(percent: Int) {
        val safe = percent.coerceIn(0, 100)
        sessionStore.setBassBoostPercent(safe, _state.value.activeOutputRoute)
        _state.update { it.copy(bassBoostPercent = safe) }
        applyBassBoostToHardware()
    }

    fun setVirtualizerPercent(percent: Int) {
        val safe = percent.coerceIn(0, 100)
        sessionStore.setVirtualizerPercent(safe, _state.value.activeOutputRoute)
        _state.update { it.copy(virtualizerPercent = safe) }
        applyVirtualizerToHardware()
    }

    fun resetFlat() {
        selectPreset(EqualizerPreset.FLAT)
        setBassBoostPercent(0)
        setVirtualizerPercent(0)
    }

    fun releaseEffects() {
        attachedSessionId = 0
        runCatching { equalizer?.release() }
        equalizer = null
        runCatching { bassBoost?.release() }
        bassBoost = null
        runCatching { virtualizer?.release() }
        virtualizer = null
        runCatching { loudnessEnhancer?.release() }
        loudnessEnhancer = null
    }

    fun releaseAll() {
        releaseEffects()
        if (callbackRegistered) {
            runCatching { audioManager.unregisterAudioDeviceCallback(deviceCallback) }
            callbackRegistered = false
        }
    }

    private fun refreshOutputRouteProfile() {
        val newRoute = detectCurrentRoute()
        if (newRoute == _state.value.activeOutputRoute) return
        val currentBands = _state.value.bands
        val savedLevels = sessionStore.getEqBandLevelsMb(newRoute)
        val mergedBands = currentBands.mapIndexed { idx, band ->
            band.copy(levelMb = (savedLevels.getOrNull(idx) ?: 0).coerceIn(_state.value.minLevelMb, _state.value.maxLevelMb))
        }
        _state.update {
            it.copy(
                activeOutputRoute = newRoute,
                enabled = sessionStore.isEqEnabled(newRoute),
                preset = sessionStore.getEqPreset(newRoute),
                bands = mergedBands,
                bassBoostPercent = sessionStore.getBassBoostPercent(newRoute),
                virtualizerPercent = sessionStore.getVirtualizerPercent(newRoute)
            )
        }
        applyStateToHardware()
        applyBassBoostToHardware()
        applyVirtualizerToHardware()
    }

    private fun detectCurrentRoute(): AudioOutputRoute {
        val outputs = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        val hasHeadphones = outputs.any { device ->
            device.type in HEADPHONE_DEVICE_TYPES
        }
        return if (hasHeadphones) AudioOutputRoute.HEADPHONES else AudioOutputRoute.SPEAKER
    }

    private fun applyStateToHardware() {
        val current = _state.value
        runCatching {
            val eq = equalizer ?: return
            eq.enabled = current.enabled
            current.bands.forEach { band ->
                eq.setBandLevel(band.index.toShort(), band.levelMb.toShort())
            }
        }.onFailure { error ->
            Log.w(PlaybackConstants.LOG_TAG, "No se pudo aplicar Equalizer", error)
        }
    }

    private fun applyBassBoostToHardware() {
        val current = _state.value
        runCatching {
            val boost = bassBoost ?: return
            boost.enabled = current.enabled && current.bassBoostPercent > 0
            if (boost.strengthSupported) {
                boost.setStrength((current.bassBoostPercent * 10).coerceIn(0, 1000).toShort())
            }
        }.onFailure { error ->
            Log.w(PlaybackConstants.LOG_TAG, "No se pudo aplicar BassBoost", error)
        }
    }

    @Suppress("DEPRECATION")
    private fun applyVirtualizerToHardware() {
        val current = _state.value
        runCatching {
            val virt = virtualizer ?: return
            virt.enabled = current.enabled && current.virtualizerPercent > 0
            if (virt.strengthSupported) {
                virt.setStrength((current.virtualizerPercent * 10).coerceIn(0, 1000).toShort())
            }
        }.onFailure { error ->
            Log.w(PlaybackConstants.LOG_TAG, "No se pudo aplicar Virtualizer", error)
        }
    }

    private fun applyLoudnessToHardware() {
        val enabled = _state.value.volumeNormalizationEnabled
        runCatching {
            val enhancer = loudnessEnhancer ?: return
            if (!enabled) {
                enhancer.enabled = false
                enhancer.setTargetGain(0)
                return
            }
            val measured = currentTrackLoudnessDb ?: TARGET_LUFS_DB
            val gainMb = ((TARGET_LUFS_DB - measured) * 100f).roundToInt().coerceIn(0, MAX_LOUDNESS_GAIN_MB)
            enhancer.setTargetGain(gainMb)
            enhancer.enabled = gainMb > 0
        }.onFailure { error ->
            Log.w(PlaybackConstants.LOG_TAG, "No se pudo aplicar LoudnessEnhancer", error)
        }
    }

    private fun loadStateForRoute(route: AudioOutputRoute): EqualizerUiState {
        val base = EqualizerUiState(activeOutputRoute = route)
        val savedLevels = sessionStore.getEqBandLevelsMb(route)
        val bands = base.bands.mapIndexed { idx, band ->
            band.copy(levelMb = savedLevels.getOrNull(idx) ?: 0)
        }
        return base.copy(
            enabled = sessionStore.isEqEnabled(route),
            preset = sessionStore.getEqPreset(route),
            bands = bands,
            bassBoostPercent = sessionStore.getBassBoostPercent(route),
            virtualizerPercent = sessionStore.getVirtualizerPercent(route),
            volumeNormalizationEnabled = sessionStore.isVolumeNormalizationEnabled()
        )
    }

    companion object {
        private const val TARGET_LUFS_DB = -14.0f
        private const val MAX_LOUDNESS_GAIN_MB = 900
        private val HEADPHONE_DEVICE_TYPES = setOf(
            AudioDeviceInfo.TYPE_WIRED_HEADSET,
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            AudioDeviceInfo.TYPE_USB_HEADSET,
            AudioDeviceInfo.TYPE_BLE_HEADSET,
            AudioDeviceInfo.TYPE_HEARING_AID
        )
    }
}
