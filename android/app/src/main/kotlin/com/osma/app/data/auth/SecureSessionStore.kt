package com.osma.app.data.auth

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import com.osma.app.constants.PlaybackConstants
import com.osma.app.domain.model.AccentColorPreset
import com.osma.app.domain.model.AmbientIntensity
import com.osma.app.domain.model.AppVisualStyle
import com.osma.app.domain.model.AudioOutputProfile
import com.osma.app.domain.model.AudioOutputRoute
import com.osma.app.domain.model.AudioQuality
import com.osma.app.domain.model.CollectionSummary
import com.osma.app.domain.model.CollectionType
import com.osma.app.domain.model.CornerStyle
import com.osma.app.domain.model.DownloadFormat
import com.osma.app.domain.model.EntityReference
import com.osma.app.domain.model.EqualizerPreset
import com.osma.app.domain.model.FolderFilterMode
import com.osma.app.domain.model.FollowedYoutubeChannel
import com.osma.app.domain.model.HomeLayoutPreferences
import com.osma.app.domain.model.LocalFolderFilterConfig
import com.osma.app.domain.model.LocalLibraryFilter
import com.osma.app.domain.model.LyricsAlignmentPref
import com.osma.app.domain.model.LyricsAppearanceConfig
import com.osma.app.domain.model.LyricsFontSizePref
import com.osma.app.domain.model.LyricsFontWeightPref
import com.osma.app.domain.model.PlayerBackdropStyle
import com.osma.app.domain.model.PlayerColorSource
import com.osma.app.domain.model.RefreshRatePreference
import com.osma.app.domain.model.SpeedDialItem
import com.osma.app.domain.model.SpeedDialItemType
import com.osma.app.domain.model.TextScalePreference
import com.osma.app.domain.model.ThemeSurfaceMode
import com.osma.app.domain.model.ThumbnailImage
import com.osma.app.domain.model.Track
import com.osma.app.domain.model.TrackAudioMemory
import com.osma.app.domain.model.VideoCodecPreference
import com.osma.app.domain.model.VideoQuality
import com.osma.app.domain.model.YoutubeVideo
import com.osma.app.domain.model.YoutubeWatchRecord
import org.json.JSONArray
import org.json.JSONObject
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
        saveEncryptedSecret(KEY_COOKIE_IV, KEY_COOKIE_DATA, cookie)
    }

    fun loadCookie(): String? = loadEncryptedSecret(KEY_COOKIE_IV, KEY_COOKIE_DATA)

    fun clearCookie() {
        clearEncryptedSecret(KEY_COOKIE_IV, KEY_COOKIE_DATA)
    }

    fun saveListenBrainzToken(token: String) {
        saveEncryptedSecret(KEY_LB_TOKEN_IV, KEY_LB_TOKEN_DATA, token.trim())
    }

    fun loadListenBrainzToken(): String? = loadEncryptedSecret(KEY_LB_TOKEN_IV, KEY_LB_TOKEN_DATA)

    fun clearListenBrainzToken() {
        clearEncryptedSecret(KEY_LB_TOKEN_IV, KEY_LB_TOKEN_DATA)
        prefs.edit().remove(KEY_LB_USERNAME).putBoolean(KEY_LB_ENABLED, false).apply()
    }

    fun isListenBrainzEnabled(): Boolean = prefs.getBoolean(KEY_LB_ENABLED, false)

    fun setListenBrainzEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_LB_ENABLED, enabled).apply()
    }

    fun getListenBrainzUsername(): String? =
        prefs.getString(KEY_LB_USERNAME, null)?.takeIf { it.isNotBlank() }

    fun setListenBrainzUsername(username: String?) {
        prefs.edit().putString(KEY_LB_USERNAME, username?.takeIf { it.isNotBlank() }).apply()
    }

    private fun saveEncryptedSecret(ivKey: String, dataKey: String, value: String) {
        if (value.isBlank()) {
            clearEncryptedSecret(ivKey, dataKey)
            return
        }
        runCatching {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
            val encrypted = cipher.doFinal(value.toByteArray(Charsets.UTF_8))
            val ivBase64 = Base64.encodeToString(cipher.iv, Base64.NO_WRAP)
            val dataBase64 = Base64.encodeToString(encrypted, Base64.NO_WRAP)
            prefs.edit()
                .putString(ivKey, ivBase64)
                .putString(dataKey, dataBase64)
                .apply()
        }.onFailure { error ->
            Log.e(PlaybackConstants.LOG_TAG, "No se pudo cifrar secreto local", error)
        }
    }

    private fun loadEncryptedSecret(ivKey: String, dataKey: String): String? {
        val ivBase64 = prefs.getString(ivKey, null) ?: return null
        val dataBase64 = prefs.getString(dataKey, null) ?: return null
        return runCatching {
            val iv = Base64.decode(ivBase64, Base64.NO_WRAP)
            val encrypted = Base64.decode(dataBase64, Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(encrypted), Charsets.UTF_8)
        }.onFailure { error ->
            Log.w(PlaybackConstants.LOG_TAG, "Secreto cifrado invalido; limpiando", error)
            clearEncryptedSecret(ivKey, dataKey)
        }.getOrNull()
    }

    private fun clearEncryptedSecret(ivKey: String, dataKey: String) {
        prefs.edit().remove(ivKey).remove(dataKey).apply()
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

    fun getDownloadQuality(): AudioQuality {
        val raw = prefs.getString(KEY_DOWNLOAD_QUALITY, null)
        return if (raw != null) AudioQuality.fromStorageKey(raw) else getPreferredQuality()
    }

    fun setDownloadQuality(quality: AudioQuality) {
        prefs.edit().putString(KEY_DOWNLOAD_QUALITY, quality.storageKey).apply()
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

    // Perfiles independientes por dispositivo de salida (altavoz, audifonos cableados o Bluetooth especifico).
    fun isEqEnabled(profile: AudioOutputProfile): Boolean {
        val profileKey = "${KEY_EQ_ENABLED}_${profile.key}"
        return if (prefs.contains(profileKey)) {
            prefs.getBoolean(profileKey, false)
        } else {
            isEqEnabled(profile.legacyRoute)
        }
    }

    fun setEqEnabled(enabled: Boolean, profile: AudioOutputProfile) {
        prefs.edit().putBoolean("${KEY_EQ_ENABLED}_${profile.key}", enabled).apply()
    }

    fun getEqPreset(profile: AudioOutputProfile): EqualizerPreset {
        val raw = prefs.getString("${KEY_EQ_PRESET}_${profile.key}", null)
        return if (raw != null) EqualizerPreset.fromStorageKey(raw) else getEqPreset(profile.legacyRoute)
    }

    fun setEqPreset(preset: EqualizerPreset, profile: AudioOutputProfile) {
        prefs.edit().putString("${KEY_EQ_PRESET}_${profile.key}", preset.name).apply()
    }

    fun getEqBandLevelsMb(profile: AudioOutputProfile): List<Int> {
        val raw = prefs.getString("${KEY_EQ_BANDS}_${profile.key}", null)
            ?: return emptyList()
        val parsed = raw.split(',').mapNotNull { it.trim().toIntOrNull() }
        return if (parsed.size == 10) parsed else emptyList()
    }

    fun setEqBandLevelsMb(levels: List<Int>, profile: AudioOutputProfile) {
        prefs.edit().putString("${KEY_EQ_BANDS}_${profile.key}", levels.joinToString(",")).apply()
    }

    fun getBassBoostPercent(profile: AudioOutputProfile): Int {
        val key = "${KEY_BASS_BOOST_PERCENT}_${profile.key}"
        return if (prefs.contains(key)) {
            prefs.getInt(key, 0).coerceIn(0, 100)
        } else {
            getBassBoostPercent(profile.legacyRoute)
        }
    }

    fun setBassBoostPercent(percent: Int, profile: AudioOutputProfile) {
        prefs.edit().putInt("${KEY_BASS_BOOST_PERCENT}_${profile.key}", percent.coerceIn(0, 100)).apply()
    }

    fun getVirtualizerPercent(profile: AudioOutputProfile): Int {
        val key = "${KEY_VIRTUALIZER_PERCENT}_${profile.key}"
        return if (prefs.contains(key)) {
            prefs.getInt(key, 0).coerceIn(0, 100)
        } else {
            getVirtualizerPercent(profile.legacyRoute)
        }
    }

    fun setVirtualizerPercent(percent: Int, profile: AudioOutputProfile) {
        prefs.edit().putInt("${KEY_VIRTUALIZER_PERCENT}_${profile.key}", percent.coerceIn(0, 100)).apply()
    }

    fun getBalance(profile: AudioOutputProfile): Float =
        prefs.getFloat("${KEY_BALANCE}_${profile.key}", 0f).coerceIn(-1f, 1f)

    fun setBalance(balance: Float, profile: AudioOutputProfile) {
        prefs.edit().putFloat("${KEY_BALANCE}_${profile.key}", balance.coerceIn(-1f, 1f)).apply()
    }

    fun isMonoEnabled(profile: AudioOutputProfile): Boolean =
        prefs.getBoolean("${KEY_MONO}_${profile.key}", false)

    fun setMonoEnabled(enabled: Boolean, profile: AudioOutputProfile) {
        prefs.edit().putBoolean("${KEY_MONO}_${profile.key}", enabled).apply()
    }

    fun getCrossfeedPercent(profile: AudioOutputProfile): Int =
        prefs.getInt("${KEY_CROSSFEED}_${profile.key}", 0).coerceIn(0, 100)

    fun setCrossfeedPercent(percent: Int, profile: AudioOutputProfile) {
        prefs.edit().putInt("${KEY_CROSSFEED}_${profile.key}", percent.coerceIn(0, 100)).apply()
    }

    fun isSmartShuffleEnabled(): Boolean = prefs.getBoolean(KEY_SMART_SHUFFLE_ENABLED, false)

    fun setSmartShuffleEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SMART_SHUFFLE_ENABLED, enabled).apply()
    }

    fun getTrackAudioMemory(videoId: String): TrackAudioMemory? {
        val root = readTrackMemoryJson()
        val obj = root.optJSONObject(videoId) ?: return null
        return TrackAudioMemory(
            speed = obj.optDouble("speed", 1.0).toFloat().coerceIn(0.5f, 2f),
            pitch = obj.optDouble("pitch", 1.0).toFloat().coerceIn(0.5f, 2f),
            skipSilence = obj.optBoolean("skipSilence", false),
            balance = obj.optDouble("balance", 0.0).toFloat().coerceIn(-1f, 1f),
            monoEnabled = obj.optBoolean("mono", false),
            crossfeedPercent = obj.optInt("crossfeed", 0).coerceIn(0, 100)
        )
    }

    fun saveTrackAudioMemory(videoId: String, memory: TrackAudioMemory) {
        val root = readTrackMemoryJson()
        if (root.length() >= MAX_TRACK_MEMORY_ENTRIES && !root.has(videoId)) {
            val oldest = root.keys().asSequence().firstOrNull()
            if (oldest != null) root.remove(oldest)
        }
        val obj = JSONObject()
            .put("speed", memory.speed.toDouble())
            .put("pitch", memory.pitch.toDouble())
            .put("skipSilence", memory.skipSilence)
            .put("balance", memory.balance.toDouble())
            .put("mono", memory.monoEnabled)
            .put("crossfeed", memory.crossfeedPercent)
        root.put(videoId, obj)
        prefs.edit().putString(KEY_TRACK_AUDIO_MEMORY, root.toString()).apply()
    }

    fun removeTrackAudioMemory(videoId: String) {
        val root = readTrackMemoryJson()
        if (root.remove(videoId) != null) {
            prefs.edit().putString(KEY_TRACK_AUDIO_MEMORY, root.toString()).apply()
        }
    }

    private fun readTrackMemoryJson(): JSONObject = runCatching {
        val raw = prefs.getString(KEY_TRACK_AUDIO_MEMORY, null) ?: return JSONObject()
        JSONObject(raw)
    }.getOrDefault(JSONObject())

    fun getSpeedDialItems(): List<SpeedDialItem> = runCatching {
        val raw = prefs.getString(KEY_SPEED_DIAL, null) ?: return emptyList()
        val array = JSONArray(raw)
        buildList {
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val type = runCatching { SpeedDialItemType.valueOf(obj.optString("type")) }.getOrNull() ?: continue
                val id = obj.optString("id").takeIf { it.isNotBlank() } ?: continue
                val title = obj.optString("title")
                val subtitle = obj.optString("subtitle")
                val art = obj.optString("artworkUrl").takeIf { it.isNotBlank() }
                val track = obj.optJSONObject("track")?.let { t ->
                    val artistName = t.optString("artist")
                    val artistId = t.optString("artistId").takeIf { it.isNotBlank() }
                    val thumbs = art?.let { listOf(ThumbnailImage(it, 480, 480)) }.orEmpty()
                    Track(
                        id = t.optString("id"),
                        title = t.optString("title"),
                        artists = listOf(EntityReference(artistName, artistId)),
                        album = t.optString("album").takeIf { it.isNotBlank() }?.let { EntityReference(it, t.optString("albumId").takeIf(String::isNotBlank)) },
                        durationSeconds = t.optInt("duration", -1).takeIf { it >= 0 },
                        thumbnails = thumbs,
                        isExplicit = t.optBoolean("explicit", false)
                    )
                }
                val collection = obj.optJSONObject("collection")?.let { c ->
                    val cType = runCatching { CollectionType.valueOf(c.optString("type")) }.getOrDefault(CollectionType.PLAYLIST)
                    val thumbs = art?.let { listOf(ThumbnailImage(it, 480, 480)) }.orEmpty()
                    CollectionSummary(
                        browseId = c.optString("browseId"),
                        playlistId = c.optString("playlistId").takeIf { it.isNotBlank() },
                        title = c.optString("title"),
                        subtitle = c.optString("subtitle"),
                        type = cType,
                        thumbnails = thumbs
                    )
                }
                add(
                    SpeedDialItem(
                        id = id,
                        type = type,
                        title = title,
                        subtitle = subtitle,
                        artworkUrl = art,
                        track = track,
                        collection = collection,
                        artistBrowseId = obj.optString("artistBrowseId").takeIf { it.isNotBlank() }
                    )
                )
            }
        }
    }.getOrDefault(emptyList())

    fun saveSpeedDialItems(items: List<SpeedDialItem>) {
        val array = JSONArray()
        items.take(MAX_SPEED_DIAL_ITEMS).forEach { item ->
            val obj = JSONObject()
                .put("id", item.id)
                .put("type", item.type.name)
                .put("title", item.title)
                .put("subtitle", item.subtitle)
                .put("artworkUrl", item.artworkUrl.orEmpty())
                .put("artistBrowseId", item.artistBrowseId.orEmpty())
            item.track?.let { t ->
                val tObj = JSONObject()
                    .put("id", t.id)
                    .put("title", t.title)
                    .put("artist", t.artistDisplay)
                    .put("artistId", t.artists.firstOrNull()?.browseId.orEmpty())
                    .put("album", t.album?.name.orEmpty())
                    .put("albumId", t.album?.browseId.orEmpty())
                    .put("duration", t.durationSeconds ?: -1)
                    .put("explicit", t.isExplicit)
                obj.put("track", tObj)
            }
            item.collection?.let { c ->
                val cObj = JSONObject()
                    .put("browseId", c.browseId)
                    .put("playlistId", c.playlistId.orEmpty())
                    .put("title", c.title)
                    .put("subtitle", c.subtitle)
                    .put("type", c.type.name)
                obj.put("collection", cObj)
            }
            array.put(obj)
        }
        prefs.edit().putString(KEY_SPEED_DIAL, array.toString()).apply()
    }

    fun getHomeLayoutPreferences(): HomeLayoutPreferences = runCatching {
        val raw = prefs.getString(KEY_HOME_LAYOUT, null) ?: return HomeLayoutPreferences()
        val obj = JSONObject(raw)
        val hiddenArr = obj.optJSONArray("hidden") ?: JSONArray()
        val orderArr = obj.optJSONArray("order") ?: JSONArray()
        val hidden = (0 until hiddenArr.length()).mapNotNull { hiddenArr.optString(it).takeIf(String::isNotBlank) }.toSet()
        val order = (0 until orderArr.length()).mapNotNull { orderArr.optString(it).takeIf(String::isNotBlank) }
        HomeLayoutPreferences(hiddenShelfTitles = hidden, shelfOrder = order)
    }.getOrDefault(HomeLayoutPreferences())

    fun saveHomeLayoutPreferences(layout: HomeLayoutPreferences) {
        val obj = JSONObject()
            .put("hidden", JSONArray(layout.hiddenShelfTitles.toList()))
            .put("order", JSONArray(layout.shelfOrder))
        prefs.edit().putString(KEY_HOME_LAYOUT, obj.toString()).apply()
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

    fun isPreferTopicAudioEnabled(): Boolean = prefs.getBoolean(KEY_PREFER_TOPIC_AUDIO, true)

    fun setPreferTopicAudioEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_PREFER_TOPIC_AUDIO, enabled).apply()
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

    fun isYtmaMigrationDismissed(): Boolean = prefs.getBoolean(KEY_YTMA_MIGRATION_DISMISSED, false)

    fun setYtmaMigrationDismissed(dismissed: Boolean) {
        prefs.edit().putBoolean(KEY_YTMA_MIGRATION_DISMISSED, dismissed).apply()
    }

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

    fun getTrackLyricsOffsetMs(videoId: String): Long? {
        val root = readJsonObject(KEY_PER_TRACK_LYRICS_OFFSETS)
        return if (root.has(videoId)) root.optLong(videoId, 0L).coerceIn(-5000L, 5000L) else null
    }

    fun setTrackLyricsOffsetMs(videoId: String, offsetMs: Long) {
        val root = readJsonObject(KEY_PER_TRACK_LYRICS_OFFSETS)
        if (root.length() >= MAX_TRACK_MEMORY_ENTRIES && !root.has(videoId)) {
            val oldest = root.keys().asSequence().firstOrNull()
            if (oldest != null) root.remove(oldest)
        }
        root.put(videoId, offsetMs.coerceIn(-5000L, 5000L))
        prefs.edit().putString(KEY_PER_TRACK_LYRICS_OFFSETS, root.toString()).apply()
    }

    fun removeTrackLyricsOffsetMs(videoId: String) {
        val root = readJsonObject(KEY_PER_TRACK_LYRICS_OFFSETS)
        if (root.remove(videoId) != null) {
            prefs.edit().putString(KEY_PER_TRACK_LYRICS_OFFSETS, root.toString()).apply()
        }
    }

    private fun readJsonObject(key: String): JSONObject = runCatching {
        val raw = prefs.getString(key, null) ?: return JSONObject()
        JSONObject(raw)
    }.getOrDefault(JSONObject())

    fun getAppVisualStyle(): AppVisualStyle =
        AppVisualStyle.fromKey(prefs.getString(KEY_VISUAL_STYLE, null))

    fun setAppVisualStyle(style: AppVisualStyle) {
        prefs.edit().putString(KEY_VISUAL_STYLE, style.key).apply()
    }

    fun getThemeSurfaceMode(): ThemeSurfaceMode {
        val raw = prefs.getString(KEY_SURFACE_MODE, null)
        return if (raw != null) {
            ThemeSurfaceMode.fromKey(raw)
        } else if (prefs.getBoolean(KEY_AMOLED_THEME_ENABLED, false)) {
            ThemeSurfaceMode.AMOLED
        } else {
            ThemeSurfaceMode.DARK
        }
    }

    fun setThemeSurfaceMode(mode: ThemeSurfaceMode) {
        prefs.edit()
            .putString(KEY_SURFACE_MODE, mode.key)
            .putBoolean(KEY_AMOLED_THEME_ENABLED, mode == ThemeSurfaceMode.AMOLED)
            .apply()
    }

    fun getAccentColorPreset(): AccentColorPreset =
        AccentColorPreset.fromKey(prefs.getString(KEY_ACCENT_PRESET, null))

    fun setAccentColorPreset(preset: AccentColorPreset) {
        prefs.edit().putString(KEY_ACCENT_PRESET, preset.key).apply()
    }

    fun getPlayerColorSource(): PlayerColorSource {
        val raw = prefs.getString(KEY_PLAYER_COLOR_SOURCE, null)
        if (raw != null) return PlayerColorSource.fromKey(raw)
        val legacyAccent = prefs.getString(KEY_ACCENT_PRESET, null)
        return if (legacyAccent.isNullOrBlank() || legacyAccent.equals("dynamic", ignoreCase = true)) {
            PlayerColorSource.ALBUM_ART
        } else {
            PlayerColorSource.STATIC_THEME
        }
    }

    fun setPlayerColorSource(source: PlayerColorSource) {
        prefs.edit().putString(KEY_PLAYER_COLOR_SOURCE, source.key).apply()
    }

    fun getCornerStyle(): CornerStyle =
        CornerStyle.fromKey(prefs.getString(KEY_CORNER_STYLE, null))

    fun setCornerStyle(style: CornerStyle) {
        prefs.edit().putString(KEY_CORNER_STYLE, style.key).apply()
    }

    fun getTextScalePreference(): TextScalePreference =
        TextScalePreference.fromKey(prefs.getString(KEY_TEXT_SCALE, null))

    fun setTextScalePreference(pref: TextScalePreference) {
        prefs.edit().putString(KEY_TEXT_SCALE, pref.key).apply()
    }

    fun getLyricsAppearanceConfig(): LyricsAppearanceConfig = LyricsAppearanceConfig(
        fontSize = LyricsFontSizePref.fromKey(prefs.getString(KEY_LYRICS_FONT_SIZE, null)),
        fontWeight = LyricsFontWeightPref.fromKey(prefs.getString(KEY_LYRICS_FONT_WEIGHT, null)),
        alignment = LyricsAlignmentPref.fromKey(prefs.getString(KEY_LYRICS_ALIGNMENT, null)),
        showRomanization = prefs.getBoolean(KEY_LYRICS_ROMANIZATION, false),
        showTranslation = prefs.getBoolean(KEY_LYRICS_TRANSLATION, false),
        translationTargetLang = prefs.getString(KEY_LYRICS_TRANSLATION_LANG, "es") ?: "es"
    )

    fun saveLyricsAppearanceConfig(config: LyricsAppearanceConfig) {
        prefs.edit()
            .putString(KEY_LYRICS_FONT_SIZE, config.fontSize.key)
            .putString(KEY_LYRICS_FONT_WEIGHT, config.fontWeight.key)
            .putString(KEY_LYRICS_ALIGNMENT, config.alignment.key)
            .putBoolean(KEY_LYRICS_ROMANIZATION, config.showRomanization)
            .putBoolean(KEY_LYRICS_TRANSLATION, config.showTranslation)
            .putString(KEY_LYRICS_TRANSLATION_LANG, config.translationTargetLang)
            .apply()
    }

    fun getLocalFolderFilterConfig(): LocalFolderFilterConfig = runCatching {
        val raw = prefs.getString(KEY_LOCAL_FOLDER_FILTER, null) ?: return LocalFolderFilterConfig()
        val obj = JSONObject(raw)
        val mode = FolderFilterMode.fromKey(obj.optString("mode"))
        val whitelistArr = obj.optJSONArray("whitelist") ?: JSONArray()
        val blacklistArr = obj.optJSONArray("blacklist")
        val whitelist = (0 until whitelistArr.length())
            .mapNotNull { whitelistArr.optString(it).takeIf(String::isNotBlank) }
            .map(LocalLibraryFilter::normalizeFolderPath)
            .toSet()
        val blacklist = if (blacklistArr != null) {
            (0 until blacklistArr.length())
                .mapNotNull { blacklistArr.optString(it).takeIf(String::isNotBlank) }
                .map(LocalLibraryFilter::normalizeFolderPath)
                .toSet()
        } else {
            LocalFolderFilterConfig.DEFAULT_BLACKLIST_FOLDERS
        }
        LocalFolderFilterConfig(
            mode = mode,
            whitelistFolders = whitelist,
            blacklistFolders = blacklist,
            hideShortClips = obj.optBoolean("hideShortClips", true),
            minDurationSeconds = obj.optInt("minDurationSeconds", 15).coerceIn(3, 120)
        )
    }.getOrDefault(LocalFolderFilterConfig())

    fun saveLocalFolderFilterConfig(config: LocalFolderFilterConfig) {
        val obj = JSONObject()
            .put("mode", config.mode.key)
            .put("whitelist", JSONArray(config.whitelistFolders.toList()))
            .put("blacklist", JSONArray(config.blacklistFolders.toList()))
            .put("hideShortClips", config.hideShortClips)
            .put("minDurationSeconds", config.minDurationSeconds)
        prefs.edit().putString(KEY_LOCAL_FOLDER_FILTER, obj.toString()).apply()
    }

    fun isWeeklyBackupEnabled(): Boolean = prefs.getBoolean(KEY_WEEKLY_BACKUP_ENABLED, false)

    fun setWeeklyBackupEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_WEEKLY_BACKUP_ENABLED, enabled).apply()
    }

    fun getWeeklyBackupTreeUri(): String? = prefs.getString(KEY_WEEKLY_BACKUP_TREE_URI, null)?.takeIf { it.isNotBlank() }

    fun setWeeklyBackupTreeUri(uri: String?) {
        prefs.edit().putString(KEY_WEEKLY_BACKUP_TREE_URI, uri).apply()
    }

    fun getLastWeeklyBackupMs(): Long = prefs.getLong(KEY_LAST_WEEKLY_BACKUP_MS, 0L)

    fun setLastWeeklyBackupMs(timestampMs: Long) {
        prefs.edit().putLong(KEY_LAST_WEEKLY_BACKUP_MS, timestampMs).apply()
    }

    fun isSecretYoutubeUnlocked(): Boolean = prefs.getBoolean(KEY_SECRET_YT_UNLOCKED, false)

    fun setSecretYoutubeUnlocked(unlocked: Boolean) {
        prefs.edit().putBoolean(KEY_SECRET_YT_UNLOCKED, unlocked).apply()
    }

    fun isYoutubeModeEnabled(): Boolean =
        isSecretYoutubeUnlocked() && prefs.getBoolean(KEY_YT_MODE_ENABLED, false)

    fun setYoutubeModeEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_YT_MODE_ENABLED, enabled).apply()
    }

    fun getVideoQuality(): VideoQuality =
        VideoQuality.fromKey(prefs.getString(KEY_VIDEO_QUALITY, null))

    fun setVideoQuality(quality: VideoQuality) {
        prefs.edit().putString(KEY_VIDEO_QUALITY, quality.key).apply()
    }

    fun getVideoCodecPreference(): VideoCodecPreference =
        VideoCodecPreference.fromKey(prefs.getString(KEY_VIDEO_CODEC_PREF, null))

    fun setVideoCodecPreference(codec: VideoCodecPreference) {
        prefs.edit().putString(KEY_VIDEO_CODEC_PREF, codec.key).apply()
    }

    fun isVideoAmbientModeEnabled(): Boolean =
        prefs.getBoolean(KEY_VIDEO_AMBIENT_MODE, true)

    fun setVideoAmbientModeEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_VIDEO_AMBIENT_MODE, enabled).apply()
    }

    fun getYoutubeWatchHistory(): List<YoutubeWatchRecord> = runCatching {
        val raw = prefs.getString(KEY_YT_WATCH_HISTORY, null) ?: return emptyList()
        val array = JSONArray(raw)
        buildList {
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val id = obj.optString("id").takeIf { it.isNotBlank() } ?: continue
                val thumbUrl = obj.optString("thumb").takeIf { it.isNotBlank() }
                val video = YoutubeVideo(
                    id = id,
                    title = obj.optString("title"),
                    channelName = obj.optString("channel"),
                    channelId = obj.optString("channelId").takeIf { it.isNotBlank() },
                    viewsText = obj.optString("views"),
                    publishedText = obj.optString("published"),
                    durationSeconds = obj.optInt("durationSec", -1).takeIf { it >= 0 },
                    durationText = obj.optString("durationText"),
                    thumbnails = thumbUrl?.let { listOf(ThumbnailImage(it, 480, 270)) }.orEmpty()
                )
                add(
                    YoutubeWatchRecord(
                        video = video,
                        positionMs = obj.optLong("positionMs", 0L).coerceAtLeast(0L),
                        durationMs = obj.optLong("durationMs", 0L).coerceAtLeast(0L),
                        watchedAtMs = obj.optLong("watchedAtMs", 0L)
                    )
                )
            }
        }
    }.getOrDefault(emptyList())

    fun upsertYoutubeWatchProgress(video: YoutubeVideo, positionMs: Long, durationMs: Long) {
        if (video.id.isBlank()) return
        val existing = getYoutubeWatchHistory().filterNot { it.video.id == video.id }
        val updated = (listOf(
            YoutubeWatchRecord(
                video = video,
                positionMs = positionMs.coerceAtLeast(0L),
                durationMs = durationMs.coerceAtLeast(0L),
                watchedAtMs = System.currentTimeMillis()
            )
        ) + existing).take(MAX_YT_WATCH_HISTORY)
        val array = JSONArray()
        updated.forEach { rec ->
            array.put(
                JSONObject()
                    .put("id", rec.video.id)
                    .put("title", rec.video.title)
                    .put("channel", rec.video.channelName)
                    .put("channelId", rec.video.channelId.orEmpty())
                    .put("views", rec.video.viewsText)
                    .put("published", rec.video.publishedText)
                    .put("durationSec", rec.video.durationSeconds ?: -1)
                    .put("durationText", rec.video.durationText)
                    .put("thumb", rec.video.bestThumbnailUrl.orEmpty())
                    .put("positionMs", rec.positionMs)
                    .put("durationMs", rec.durationMs)
                    .put("watchedAtMs", rec.watchedAtMs)
            )
        }
        prefs.edit().putString(KEY_YT_WATCH_HISTORY, array.toString()).apply()
    }

    fun getYoutubeResumePositionMs(videoId: String): Long =
        getYoutubeWatchHistory().firstOrNull { it.video.id == videoId && it.canResume }?.positionMs ?: 0L

    fun clearYoutubeWatchHistory() {
        prefs.edit().remove(KEY_YT_WATCH_HISTORY).apply()
    }

    fun getYoutubeRecentSearches(): List<String> {
        val raw = prefs.getString(KEY_YT_RECENT_SEARCHES, null) ?: return emptyList()
        return raw.split(RECENT_SEARCH_SEP).map { it.trim() }.filter { it.isNotEmpty() }.take(MAX_YT_RECENT_SEARCHES)
    }

    fun addYoutubeRecentSearch(query: String) {
        val clean = query.trim()
        if (clean.isEmpty()) return
        val updated = listOf(clean) + getYoutubeRecentSearches().filterNot { it.equals(clean, ignoreCase = true) }
        prefs.edit().putString(KEY_YT_RECENT_SEARCHES, updated.take(MAX_YT_RECENT_SEARCHES).joinToString(RECENT_SEARCH_SEP)).apply()
    }

    fun clearYoutubeRecentSearches() {
        prefs.edit().remove(KEY_YT_RECENT_SEARCHES).apply()
    }

    fun getFollowedYoutubeChannels(): List<FollowedYoutubeChannel> = runCatching {
        val raw = prefs.getString(KEY_YT_FOLLOWED_CHANNELS, null) ?: return emptyList()
        val array = JSONArray(raw)
        buildList {
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val name = obj.optString("name").takeIf { it.isNotBlank() } ?: continue
                add(
                    FollowedYoutubeChannel(
                        name = name,
                        channelId = obj.optString("channelId").takeIf { it.isNotBlank() },
                        avatarUrl = obj.optString("avatarUrl").takeIf { it.isNotBlank() }
                    )
                )
            }
        }
    }.getOrDefault(emptyList())

    fun toggleFollowYoutubeChannel(channel: FollowedYoutubeChannel): Boolean {
        val current = getFollowedYoutubeChannels()
        val exists = current.any { it.name.equals(channel.name, ignoreCase = true) }
        val next = if (exists) {
            current.filterNot { it.name.equals(channel.name, ignoreCase = true) }
        } else {
            (listOf(channel) + current).take(MAX_YT_FOLLOWED_CHANNELS)
        }
        val array = JSONArray()
        next.forEach { item ->
            array.put(
                JSONObject()
                    .put("name", item.name)
                    .put("channelId", item.channelId.orEmpty())
                    .put("avatarUrl", item.avatarUrl.orEmpty())
            )
        }
        prefs.edit().putString(KEY_YT_FOLLOWED_CHANNELS, array.toString()).apply()
        return !exists
    }

    fun clearFollowedYoutubeChannels() {
        prefs.edit().remove(KEY_YT_FOLLOWED_CHANNELS).apply()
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
        private const val KEY_ALIAS = "osma_session_aes_key"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_BITS = 128
        private const val PREFS_NAME = "osma_secure_prefs"
        private const val KEY_COOKIE_IV = "cookie_iv"
        private const val KEY_COOKIE_DATA = "cookie_data"
        private const val KEY_LB_TOKEN_IV = "lb_token_iv"
        private const val KEY_LB_TOKEN_DATA = "lb_token_data"
        private const val KEY_LB_ENABLED = "lb_scrobble_enabled"
        private const val KEY_LB_USERNAME = "lb_username"
        private const val KEY_SPONSOR_BLOCK = "sponsor_block_enabled"
        private const val KEY_PREFERRED_QUALITY = "preferred_audio_quality"
        private const val KEY_DOWNLOAD_QUALITY = "preferred_download_quality"
        private const val KEY_DOWNLOAD_TREE_URI = "download_tree_uri"
        private const val KEY_ASK_DOWNLOAD_FOLDER = "ask_download_folder"
        private const val KEY_DOWNLOAD_FORMAT = "preferred_download_format"
        private const val KEY_ALWAYS_USE_DOWNLOAD_OPTS = "always_use_download_options"
        private const val KEY_EQ_ENABLED = "eq_enabled"
        private const val KEY_EQ_PRESET = "eq_preset"
        private const val KEY_EQ_BANDS = "eq_band_levels_mb"
        private const val KEY_BASS_BOOST_PERCENT = "eq_bass_boost_percent"
        private const val KEY_VIRTUALIZER_PERCENT = "eq_virtualizer_percent"
        private const val KEY_BALANCE = "eq_balance"
        private const val KEY_MONO = "eq_mono_enabled"
        private const val KEY_CROSSFEED = "eq_crossfeed_percent"
        private const val KEY_SMART_SHUFFLE_ENABLED = "smart_shuffle_enabled"
        private const val KEY_TRACK_AUDIO_MEMORY = "track_audio_memory_json"
        private const val KEY_SPEED_DIAL = "home_speed_dial_json"
        private const val KEY_HOME_LAYOUT = "home_layout_prefs_json"
        private const val MAX_TRACK_MEMORY_ENTRIES = 200
        private const val MAX_SPEED_DIAL_ITEMS = 18
        private const val KEY_REFRESH_RATE_PREF = "refresh_rate_preference"
        private const val KEY_BACKDROP_STYLE = "player_backdrop_style"
        private const val KEY_BEAT_PULSE_ENABLED = "beat_pulse_enabled"
        private const val KEY_VISUALIZER_ENABLED = "visualizer_enabled"
        private const val KEY_AUTOPLAY_ENABLED = "autoplay_enabled"
        private const val KEY_PREFER_TOPIC_AUDIO = "prefer_topic_audio"
        private const val KEY_AMOLED_THEME_ENABLED = "amoled_theme_enabled"
        private const val KEY_AMBIENT_INTENSITY = "ambient_intensity"
        private const val KEY_OLED_MODE = "oled_mode_enabled"
        private const val KEY_YTMA_MIGRATION_DISMISSED = "ytma_migration_dismissed"
        private const val KEY_OLED_TIMEOUT_SECS = "oled_timeout_seconds"
        private const val KEY_CROSSFADE_SECS = "crossfade_seconds"
        private const val KEY_VOLUME_NORM_ENABLED = "volume_normalization_enabled"
        private const val KEY_PLAYBACK_SPEED = "playback_speed"
        private const val KEY_PLAYBACK_PITCH = "playback_pitch"
        private const val KEY_SKIP_SILENCE = "skip_silence_enabled"
        private const val KEY_WIFI_ONLY_DOWNLOADS = "wifi_only_downloads"
        private const val KEY_BT_AUTO_RESUME = "bluetooth_auto_resume"
        private const val KEY_LYRICS_OFFSET_MS = "lyrics_offset_ms"
        private const val KEY_PER_TRACK_LYRICS_OFFSETS = "per_track_lyrics_offsets_json"
        private const val KEY_VISUAL_STYLE = "app_visual_style"
        private const val KEY_SURFACE_MODE = "theme_surface_mode"
        private const val KEY_ACCENT_PRESET = "accent_color_preset"
        private const val KEY_PLAYER_COLOR_SOURCE = "player_color_source"
        private const val KEY_CORNER_STYLE = "corner_style_pref"
        private const val KEY_TEXT_SCALE = "text_scale_pref"
        private const val KEY_LYRICS_FONT_SIZE = "lyrics_font_size"
        private const val KEY_LYRICS_FONT_WEIGHT = "lyrics_font_weight"
        private const val KEY_LYRICS_ALIGNMENT = "lyrics_alignment"
        private const val KEY_LYRICS_ROMANIZATION = "lyrics_romanization_enabled"
        private const val KEY_LYRICS_TRANSLATION = "lyrics_translation_enabled"
        private const val KEY_LYRICS_TRANSLATION_LANG = "lyrics_translation_lang"
        private const val KEY_LOCAL_FOLDER_FILTER = "local_folder_filter_json"
        private const val KEY_WEEKLY_BACKUP_ENABLED = "weekly_backup_enabled"
        private const val KEY_WEEKLY_BACKUP_TREE_URI = "weekly_backup_tree_uri"
        private const val KEY_LAST_WEEKLY_BACKUP_MS = "last_weekly_backup_ms"
        private const val KEY_SECRET_YT_UNLOCKED = "secret_yt_mode_unlocked"
        private const val KEY_YT_MODE_ENABLED = "secret_yt_mode_enabled"
        private const val KEY_VIDEO_QUALITY = "secret_yt_video_quality"
        private const val KEY_VIDEO_CODEC_PREF = "secret_yt_video_codec_pref"
        private const val KEY_VIDEO_AMBIENT_MODE = "secret_yt_video_ambient_mode"
        private const val KEY_YT_WATCH_HISTORY = "secret_yt_watch_history_json"
        private const val KEY_YT_RECENT_SEARCHES = "secret_yt_recent_searches"
        private const val KEY_YT_FOLLOWED_CHANNELS = "secret_yt_followed_channels_json"
        private const val MAX_YT_WATCH_HISTORY = 40
        private const val MAX_YT_RECENT_SEARCHES = 12
        private const val MAX_YT_FOLLOWED_CHANNELS = 60
        private const val KEY_RECENT_SEARCHES = "recent_searches"
        private const val RECENT_SEARCH_SEP = "\u001F"
        private const val MAX_RECENT_SEARCHES = 12
        private const val DEFAULT_OLED_TIMEOUT_SECS = 45
    }
}
