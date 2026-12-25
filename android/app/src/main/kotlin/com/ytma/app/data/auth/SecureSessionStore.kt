package com.ytma.app.data.auth

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import com.ytma.app.constants.PlaybackConstants
import com.ytma.app.domain.model.AmbientIntensity
import com.ytma.app.domain.model.AudioOutputRoute
import com.ytma.app.domain.model.AudioQuality
import com.ytma.app.domain.model.DownloadFormat
import com.ytma.app.domain.model.EqualizerPreset
import com.ytma.app.domain.model.PlayerBackdropStyle
import com.ytma.app.domain.model.RefreshRatePreference
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Cifra cookies de sesion con AES-256-GCM usando Android Keystore (sin texto plano en disco).
 */
class SecureSessionStore(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun saveCookie(cookie: String) {
        if (cookie.isBlank()) {
            clearCookie()
            return
        }
        runCatching {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
            val encrypted = cipher.doFinal(cookie.toByteArray(Charsets.UTF_8))
            val ivBase64 = Base64.encodeToString(cipher.iv, Base64.NO_WRAP)
            val dataBase64 = Base64.encodeToString(encrypted, Base64.NO_WRAP)
            prefs.edit()
                .putString(KEY_COOKIE_IV, ivBase64)
                .putString(KEY_COOKIE_DATA, dataBase64)
                .apply()
        }.onFailure { error ->
            Log.e(PlaybackConstants.LOG_TAG, "No se pudo cifrar la sesion", error)
        }
    }

    fun loadCookie(): String? {
        val ivBase64 = prefs.getString(KEY_COOKIE_IV, null) ?: return null
        val dataBase64 = prefs.getString(KEY_COOKIE_DATA, null) ?: return null
        return runCatching {
            val iv = Base64.decode(ivBase64, Base64.NO_WRAP)
            val encrypted = Base64.decode(dataBase64, Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(encrypted), Charsets.UTF_8)
        }.onFailure { error ->
            Log.w(PlaybackConstants.LOG_TAG, "Sesion cifrada invalida; limpiando", error)
            clearCookie()
        }.getOrNull()
    }

    fun clearCookie() {
        prefs.edit()
            .remove(KEY_COOKIE_IV)
            .remove(KEY_COOKIE_DATA)
            .apply()
    }

    fun isSponsorBlockEnabled(): Boolean = prefs.getBoolean(KEY_SPONSOR_BLOCK, true)

    fun setSponsorBlockEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SPONSOR_BLOCK, enabled).apply()
    }

    fun getPreferredQuality(): AudioQuality =
        AudioQuality.fromStorageKey(prefs.getString(KEY_PREFERRED_QUALITY, null))

    fun setPreferredQuality(quality: AudioQuality) {
        prefs.edit().putString(KEY_PREFERRED_QUALITY, quality.storageKey).apply()
    }

    fun getDownloadTreeUri(): String? = prefs.getString(KEY_DOWNLOAD_TREE_URI, null)?.takeIf { it.isNotBlank() }

    fun setDownloadTreeUri(uri: String?) {
        prefs.edit().putString(KEY_DOWNLOAD_TREE_URI, uri?.takeIf { it.isNotBlank() }).apply()
    }

    fun isAskDownloadFolderEnabled(): Boolean = prefs.getBoolean(KEY_ASK_DOWNLOAD_FOLDER, false)

    fun setAskDownloadFolderEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_ASK_DOWNLOAD_FOLDER, enabled).apply()
    }

    fun getPreferredDownloadFormat(): DownloadFormat =
        DownloadFormat.fromStorageKey(prefs.getString(KEY_DOWNLOAD_FORMAT, null))

    fun setPreferredDownloadFormat(format: DownloadFormat) {
        prefs.edit().putString(KEY_DOWNLOAD_FORMAT, format.storageKey).apply()
    }

    fun isAlwaysUseDownloadOptions(): Boolean = prefs.getBoolean(KEY_ALWAYS_USE_DOWNLOAD_OPTS, false)

    fun setAlwaysUseDownloadOptions(always: Boolean) {
        prefs.edit().putBoolean(KEY_ALWAYS_USE_DOWNLOAD_OPTS, always).apply()
    }

    fun isEqEnabled(route: AudioOutputRoute = AudioOutputRoute.SPEAKER): Boolean =
        prefs.getBoolean("${KEY_EQ_ENABLED}_${route.key}", if (route == AudioOutputRoute.SPEAKER) prefs.getBoolean(KEY_EQ_ENABLED, false) else false)

    fun setEqEnabled(enabled: Boolean, route: AudioOutputRoute = AudioOutputRoute.SPEAKER) {
        prefs.edit().putBoolean("${KEY_EQ_ENABLED}_${route.key}", enabled).apply()
    }

    fun getEqPreset(route: AudioOutputRoute = AudioOutputRoute.SPEAKER): EqualizerPreset {
        val raw = prefs.getString("${KEY_EQ_PRESET}_${route.key}", null)
            ?: if (route == AudioOutputRoute.SPEAKER) prefs.getString(KEY_EQ_PRESET, null) else null
        return EqualizerPreset.fromStorageKey(raw)
    }

    fun setEqPreset(preset: EqualizerPreset, route: AudioOutputRoute = AudioOutputRoute.SPEAKER) {
        prefs.edit().putString("${KEY_EQ_PRESET}_${route.key}", preset.name).apply()
    }

    fun getEqBandLevelsMb(route: AudioOutputRoute = AudioOutputRoute.SPEAKER): List<Int> {
        val raw = prefs.getString("${KEY_EQ_BANDS}_${route.key}", null)
            ?: (if (route == AudioOutputRoute.SPEAKER) prefs.getString(KEY_EQ_BANDS, null) else null)
            ?: return emptyList()
        return raw.split(',').mapNotNull { it.trim().toIntOrNull() }
    }

    fun setEqBandLevelsMb(levels: List<Int>, route: AudioOutputRoute = AudioOutputRoute.SPEAKER) {
        prefs.edit().putString("${KEY_EQ_BANDS}_${route.key}", levels.joinToString(",")).apply()
    }

    fun getBassBoostPercent(route: AudioOutputRoute = AudioOutputRoute.SPEAKER): Int {
        val key = "${KEY_BASS_BOOST_PERCENT}_${route.key}"
        val fallback = if (route == AudioOutputRoute.SPEAKER) prefs.getInt(KEY_BASS_BOOST_PERCENT, 0) else 0
        return prefs.getInt(key, fallback).coerceIn(0, 100)
    }

    fun setBassBoostPercent(percent: Int, route: AudioOutputRoute = AudioOutputRoute.SPEAKER) {
        prefs.edit().putInt("${KEY_BASS_BOOST_PERCENT}_${route.key}", percent.coerceIn(0, 100)).apply()
    }

    fun getVirtualizerPercent(route: AudioOutputRoute = AudioOutputRoute.SPEAKER): Int =
        prefs.getInt("${KEY_VIRTUALIZER_PERCENT}_${route.key}", 0).coerceIn(0, 100)

    fun setVirtualizerPercent(percent: Int, route: AudioOutputRoute = AudioOutputRoute.SPEAKER) {
        prefs.edit().putInt("${KEY_VIRTUALIZER_PERCENT}_${route.key}", percent.coerceIn(0, 100)).apply()
    }

    fun getRefreshRatePreference(): RefreshRatePreference =
        RefreshRatePreference.fromKey(prefs.getString(KEY_REFRESH_RATE_PREF, null))

    fun setRefreshRatePreference(pref: RefreshRatePreference) {
        prefs.edit().putString(KEY_REFRESH_RATE_PREF, pref.key).apply()
    }

    fun getBackdropStyle(): PlayerBackdropStyle =
        PlayerBackdropStyle.fromKey(prefs.getString(KEY_BACKDROP_STYLE, null))

    fun setBackdropStyle(style: PlayerBackdropStyle) {
        prefs.edit().putString(KEY_BACKDROP_STYLE, style.key).apply()
    }

    fun isBeatPulseEnabled(): Boolean = prefs.getBoolean(KEY_BEAT_PULSE_ENABLED, true)

    fun setBeatPulseEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_BEAT_PULSE_ENABLED, enabled).apply()
    }

    fun isVisualizerEnabled(): Boolean = prefs.getBoolean(KEY_VISUALIZER_ENABLED, false)

    fun setVisualizerEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_VISUALIZER_ENABLED, enabled).apply()
    }

    fun isAutoplayEnabled(): Boolean = prefs.getBoolean(KEY_AUTOPLAY_ENABLED, true)

    fun setAutoplayEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTOPLAY_ENABLED, enabled).apply()
    }

    fun isAmoledThemeEnabled(): Boolean = prefs.getBoolean(KEY_AMOLED_THEME_ENABLED, false)

    fun setAmoledThemeEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AMOLED_THEME_ENABLED, enabled).apply()
    }

    fun getAmbientIntensity(): AmbientIntensity =
        AmbientIntensity.fromKey(prefs.getString(KEY_AMBIENT_INTENSITY, null))

    fun setAmbientIntensity(intensity: AmbientIntensity) {
        prefs.edit().putString(KEY_AMBIENT_INTENSITY, intensity.key).apply()
    }

    fun isOledModeEnabled(): Boolean = prefs.getBoolean(KEY_OLED_MODE, false)

    fun setOledModeEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_OLED_MODE, enabled).apply()
    }

    fun getOledTimeoutSeconds(): Int = prefs.getInt(KEY_OLED_TIMEOUT_SECS, DEFAULT_OLED_TIMEOUT_SECS)

    fun setOledTimeoutSeconds(seconds: Int) {
        prefs.edit().putInt(KEY_OLED_TIMEOUT_SECS, seconds.coerceIn(10, 300)).apply()
    }

    fun getCrossfadeSeconds(): Int = prefs.getInt(KEY_CROSSFADE_SECS, 0).coerceIn(0, 8)

    fun setCrossfadeSeconds(seconds: Int) {
        prefs.edit().putInt(KEY_CROSSFADE_SECS, seconds.coerceIn(0, 8)).apply()
    }

    fun isVolumeNormalizationEnabled(): Boolean = prefs.getBoolean(KEY_VOLUME_NORM_ENABLED, true)

    fun setVolumeNormalizationEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_VOLUME_NORM_ENABLED, enabled).apply()
    }

    fun getPlaybackSpeed(): Float = prefs.getFloat(KEY_PLAYBACK_SPEED, 1f).coerceIn(0.5f, 2f)

    fun setPlaybackSpeed(speed: Float) {
        prefs.edit().putFloat(KEY_PLAYBACK_SPEED, speed.coerceIn(0.5f, 2f)).apply()
    }

    fun getPlaybackPitch(): Float = prefs.getFloat(KEY_PLAYBACK_PITCH, 1f).coerceIn(0.5f, 2f)

    fun setPlaybackPitch(pitch: Float) {
        prefs.edit().putFloat(KEY_PLAYBACK_PITCH, pitch.coerceIn(0.5f, 2f)).apply()
    }

    fun isSkipSilenceEnabled(): Boolean = prefs.getBoolean(KEY_SKIP_SILENCE, false)

    fun setSkipSilenceEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SKIP_SILENCE, enabled).apply()
    }

    fun isWifiOnlyDownloadsEnabled(): Boolean = prefs.getBoolean(KEY_WIFI_ONLY_DOWNLOADS, false)

    fun setWifiOnlyDownloadsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_WIFI_ONLY_DOWNLOADS, enabled).apply()
    }

    fun isBluetoothAutoResumeEnabled(): Boolean = prefs.getBoolean(KEY_BT_AUTO_RESUME, false)

    fun setBluetoothAutoResumeEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_BT_AUTO_RESUME, enabled).apply()
    }

    fun getLyricsOffsetMs(): Long = prefs.getLong(KEY_LYRICS_OFFSET_MS, 0L).coerceIn(-5000L, 5000L)

    fun setLyricsOffsetMs(offsetMs: Long) {
        prefs.edit().putLong(KEY_LYRICS_OFFSET_MS, offsetMs.coerceIn(-5000L, 5000L)).apply()
    }

    fun getRecentSearches(): List<String> {
        val raw = prefs.getString(KEY_RECENT_SEARCHES, null) ?: return emptyList()
        return raw.split(RECENT_SEARCH_SEP).map { it.trim() }.filter { it.isNotEmpty() }.take(MAX_RECENT_SEARCHES)
    }

    fun addRecentSearch(query: String) {
        val clean = query.trim()
        if (clean.isEmpty()) return
        val updated = listOf(clean) + getRecentSearches().filterNot { it.equals(clean, ignoreCase = true) }
        prefs.edit().putString(KEY_RECENT_SEARCHES, updated.take(MAX_RECENT_SEARCHES).joinToString(RECENT_SEARCH_SEP)).apply()
    }

    fun removeRecentSearch(query: String) {
        val updated = getRecentSearches().filterNot { it.equals(query.trim(), ignoreCase = true) }
        prefs.edit().putString(KEY_RECENT_SEARCHES, updated.joinToString(RECENT_SEARCH_SEP)).apply()
    }

    fun clearRecentSearches() {
        prefs.edit().remove(KEY_RECENT_SEARCHES).apply()
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    companion object {
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        private const val KEY_ALIAS = "ytma_session_aes_key"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_BITS = 128
        private const val PREFS_NAME = "ytma_secure_prefs"
        private const val KEY_COOKIE_IV = "cookie_iv"
        private const val KEY_COOKIE_DATA = "cookie_data"
        private const val KEY_SPONSOR_BLOCK = "sponsor_block_enabled"
        private const val KEY_PREFERRED_QUALITY = "preferred_audio_quality"
        private const val KEY_DOWNLOAD_TREE_URI = "download_tree_uri"
        private const val KEY_ASK_DOWNLOAD_FOLDER = "ask_download_folder"
        private const val KEY_DOWNLOAD_FORMAT = "preferred_download_format"
        private const val KEY_ALWAYS_USE_DOWNLOAD_OPTS = "always_use_download_options"
        private const val KEY_EQ_ENABLED = "eq_enabled"
        private const val KEY_EQ_PRESET = "eq_preset"
        private const val KEY_EQ_BANDS = "eq_band_levels_mb"
        private const val KEY_BASS_BOOST_PERCENT = "eq_bass_boost_percent"
        private const val KEY_VIRTUALIZER_PERCENT = "eq_virtualizer_percent"
        private const val KEY_REFRESH_RATE_PREF = "refresh_rate_preference"
        private const val KEY_BACKDROP_STYLE = "player_backdrop_style"
        private const val KEY_BEAT_PULSE_ENABLED = "beat_pulse_enabled"
        private const val KEY_VISUALIZER_ENABLED = "visualizer_enabled"
        private const val KEY_AUTOPLAY_ENABLED = "autoplay_enabled"
        private const val KEY_AMOLED_THEME_ENABLED = "amoled_theme_enabled"
        private const val KEY_AMBIENT_INTENSITY = "ambient_intensity"
        private const val KEY_OLED_MODE = "oled_mode_enabled"
        private const val KEY_OLED_TIMEOUT_SECS = "oled_timeout_seconds"
        private const val KEY_CROSSFADE_SECS = "crossfade_seconds"
        private const val KEY_VOLUME_NORM_ENABLED = "volume_normalization_enabled"
        private const val KEY_PLAYBACK_SPEED = "playback_speed"
        private const val KEY_PLAYBACK_PITCH = "playback_pitch"
        private const val KEY_SKIP_SILENCE = "skip_silence_enabled"
        private const val KEY_WIFI_ONLY_DOWNLOADS = "wifi_only_downloads"
        private const val KEY_BT_AUTO_RESUME = "bluetooth_auto_resume"
        private const val KEY_LYRICS_OFFSET_MS = "lyrics_offset_ms"
        private const val KEY_RECENT_SEARCHES = "recent_searches"
        private const val RECENT_SEARCH_SEP = "\u001F"
        private const val MAX_RECENT_SEARCHES = 12
        private const val DEFAULT_OLED_TIMEOUT_SECS = 45
    }
}
