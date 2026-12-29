package com.osma.app.media

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.audiofx.BassBoost
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.Virtualizer
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.osma.app.constants.PlaybackConstants
import com.osma.app.data.auth.SecureSessionStore
import com.osma.app.domain.model.AudioOutputProfile
import com.osma.app.domain.model.DspAudioConfig
import com.osma.app.domain.model.EqualizerPreset
import com.osma.app.domain.model.EqualizerUiState
import com.osma.app.domain.model.defaultTenBands
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.math.roundToInt

/**
 * Orquesta el DSP PCM16 de 10 bandas (`TenBandDspAudioProcessor`), `BassBoost`,
 * `Virtualizer` 3D y `LoudnessEnhancer` con perfiles independientes por dispositivo Bluetooth.
 */
class AudioEqualizerController(
    context: Context,
    private val sessionStore: SecureSessionStore
) {
    private val audioManager = context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var bassBoost: BassBoost? = null
    private var virtualizer: Virtualizer? = null
    private var loudnessEnhancer: LoudnessEnhancer? = null
    private var attachedSessionId: Int = 0
    private var currentTrackLoudnessDb: Float? = null
    private var callbackRegistered = false
    private var trackOverrideActive = false

    private val _state = MutableStateFlow(loadStateForProfile(detectCurrentProfile()))
    val state: StateFlow<EqualizerUiState> = _state.asStateFlow()

    @Volatile
    var activeDspConfig: DspAudioConfig = buildDspConfig(_state.value)
        private set

    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) {
            refreshOutputProfile()
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) {
            refreshOutputProfile()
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

    fun applyTrackAudioOverride(balance: Float, monoEnabled: Boolean, crossfeedPercent: Int) {
        trackOverrideActive = true
        _state.update {
            it.copy(
                balance = balance.coerceIn(-1f, 1f),
                monoEnabled = monoEnabled,
                crossfeedPercent = crossfeedPercent.coerceIn(0, 100)
            )
        }
        publishDspConfig()
    }

    fun clearTrackAudioOverride() {
        if (!trackOverrideActive) return
        trackOverrideActive = false
        val profile = _state.value.activeProfile
        _state.update {
            it.copy(
                balance = sessionStore.getBalance(profile),
                monoEnabled = sessionStore.isMonoEnabled(profile),
                crossfeedPercent = sessionStore.getCrossfeedPercent(profile)
            )
        }
        publishDspConfig()
    }

    fun setEnabled(enabled: Boolean) {
        val profile = _state.value.activeProfile
        sessionStore.setEqEnabled(enabled, profile)
        _state.update { it.copy(enabled = enabled) }
        publishDspConfig()
        applyBassBoostToHardware()
        applyVirtualizerToHardware()
    }

    fun selectPreset(preset: EqualizerPreset) {
        val current = _state.value
        val profile = current.activeProfile
        val updatedBands = current.bands.mapIndexed { idx, band ->
            val gainDb = preset.gainsDb.getOrElse(idx) { 0f }
            val levelMb = (gainDb * 100f).roundToInt().coerceIn(current.minLevelMb, current.maxLevelMb)
            band.copy(levelMb = levelMb)
        }
        sessionStore.setEqPreset(preset, profile)
        sessionStore.setEqBandLevelsMb(updatedBands.map { it.levelMb }, profile)
        _state.update { it.copy(preset = preset, bands = updatedBands) }
        publishDspConfig()
    }

    fun setBandLevel(bandIndex: Int, levelMb: Int) {
        val current = _state.value
        val profile = current.activeProfile
        val clamped = levelMb.coerceIn(current.minLevelMb, current.maxLevelMb)
        val updatedBands = current.bands.map { band ->
            if (band.index == bandIndex) band.copy(levelMb = clamped) else band
        }
        sessionStore.setEqPreset(EqualizerPreset.CUSTOM, profile)
        sessionStore.setEqBandLevelsMb(updatedBands.map { it.levelMb }, profile)
        _state.update { it.copy(preset = EqualizerPreset.CUSTOM, bands = updatedBands) }
        publishDspConfig()
    }

    fun setBassBoostPercent(percent: Int) {
        val safe = percent.coerceIn(0, 100)
        sessionStore.setBassBoostPercent(safe, _state.value.activeProfile)
        _state.update { it.copy(bassBoostPercent = safe) }
        applyBassBoostToHardware()
    }

    fun setVirtualizerPercent(percent: Int) {
        val safe = percent.coerceIn(0, 100)
        sessionStore.setVirtualizerPercent(safe, _state.value.activeProfile)
        _state.update { it.copy(virtualizerPercent = safe) }
        applyVirtualizerToHardware()
    }

    fun setBalance(balance: Float) {
        val safe = balance.coerceIn(-1f, 1f)
        if (!trackOverrideActive) {
            sessionStore.setBalance(safe, _state.value.activeProfile)
        }
        _state.update { it.copy(balance = safe) }
        publishDspConfig()
    }

    fun setMonoEnabled(enabled: Boolean) {
        if (!trackOverrideActive) {
            sessionStore.setMonoEnabled(enabled, _state.value.activeProfile)
        }
        _state.update { it.copy(monoEnabled = enabled) }
        publishDspConfig()
    }

    fun setCrossfeedPercent(percent: Int) {
        val safe = percent.coerceIn(0, 100)
        if (!trackOverrideActive) {
            sessionStore.setCrossfeedPercent(safe, _state.value.activeProfile)
        }
        _state.update { it.copy(crossfeedPercent = safe) }
        publishDspConfig()
    }

    fun resetFlat() {
        selectPreset(EqualizerPreset.FLAT)
        setBassBoostPercent(0)
        setVirtualizerPercent(0)
        setBalance(0f)
        setMonoEnabled(false)
        setCrossfeedPercent(0)
    }

    fun releaseEffects() {
        attachedSessionId = 0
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

    private fun refreshOutputProfile() {
        val newProfile = detectCurrentProfile()
        if (newProfile.key == _state.value.activeProfile.key) return
        val next = loadStateForProfile(newProfile)
        _state.update {
            if (trackOverrideActive) {
                next.copy(
                    balance = it.balance,
                    monoEnabled = it.monoEnabled,
                    crossfeedPercent = it.crossfeedPercent
                )
            } else {
                next
            }
        }
        publishDspConfig()
        applyBassBoostToHardware()
        applyVirtualizerToHardware()
    }

    private fun detectCurrentProfile(): AudioOutputProfile {
        val outputs = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        val btDevice = outputs.firstOrNull { device -> device.type in BLUETOOTH_DEVICE_TYPES }
        if (btDevice != null) {
            return AudioOutputProfile.bluetooth(btDevice.productName?.toString())
        }
        val wiredDevice = outputs.firstOrNull { device -> device.type in WIRED_DEVICE_TYPES }
        if (wiredDevice != null) {
            return AudioOutputProfile.WIRED_HEADPHONES
        }
        return AudioOutputProfile.SPEAKER
    }

    private fun publishDspConfig() {
        activeDspConfig = buildDspConfig(_state.value)
    }

    private fun buildDspConfig(ui: EqualizerUiState): DspAudioConfig = DspAudioConfig(
        eqEnabled = ui.enabled,
        bandGainsDb = FloatArray(ui.bands.size) { idx -> ui.bands[idx].levelMb / 100f },
        balance = ui.balance,
        monoEnabled = ui.monoEnabled,
        crossfeedPercent = ui.crossfeedPercent
    )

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

    private fun loadStateForProfile(profile: AudioOutputProfile): EqualizerUiState {
        val baseBands = defaultTenBands()
        val savedLevels = sessionStore.getEqBandLevelsMb(profile)
        val preset = sessionStore.getEqPreset(profile)
        val bands = baseBands.mapIndexed { idx, band ->
            val fallbackMb = (preset.gainsDb.getOrElse(idx) { 0f } * 100f).roundToInt()
            band.copy(levelMb = (savedLevels.getOrNull(idx) ?: fallbackMb).coerceIn(-1200, 1200))
        }
        return EqualizerUiState(
            enabled = sessionStore.isEqEnabled(profile),
            preset = preset,
            bands = bands,
            bassBoostPercent = sessionStore.getBassBoostPercent(profile),
            virtualizerPercent = sessionStore.getVirtualizerPercent(profile),
            balance = sessionStore.getBalance(profile),
            monoEnabled = sessionStore.isMonoEnabled(profile),
            crossfeedPercent = sessionStore.getCrossfeedPercent(profile),
            activeProfile = profile,
            volumeNormalizationEnabled = sessionStore.isVolumeNormalizationEnabled()
        )
    }

    companion object {
        private const val TARGET_LUFS_DB = -14.0f
        private const val MAX_LOUDNESS_GAIN_MB = 900
        private val BLUETOOTH_DEVICE_TYPES = setOf(
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            AudioDeviceInfo.TYPE_BLE_HEADSET,
            AudioDeviceInfo.TYPE_BLE_SPEAKER,
            AudioDeviceInfo.TYPE_HEARING_AID
        )
        private val WIRED_DEVICE_TYPES = setOf(
            AudioDeviceInfo.TYPE_WIRED_HEADSET,
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
            AudioDeviceInfo.TYPE_USB_HEADSET
        )
    }
}
