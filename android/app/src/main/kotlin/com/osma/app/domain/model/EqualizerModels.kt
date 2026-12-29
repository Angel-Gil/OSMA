package com.osma.app.domain.model

import java.util.Locale

val ISO_TEN_BAND_HZ = intArrayOf(31, 62, 125, 250, 500, 1000, 2000, 4000, 8000, 16000)

enum class EqualizerPreset(val labelEs: String, val gainsDb: List<Float>) {
    FLAT("Plano", listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f)),
    BASS_BOOST("Bajos", listOf(6.5f, 5.5f, 4.0f, 2.0f, 0.5f, 0f, 0.5f, 1.0f, 1.5f, 2.0f)),
    LATIN("Latino", listOf(5.0f, 4.0f, 2.5f, 0.5f, -1.0f, 0f, 1.5f, 2.5f, 3.5f, 4.0f)),
    POP("Pop", listOf(-1.5f, -0.5f, 1.5f, 3.0f, 4.0f, 3.5f, 2.0f, 0.5f, -0.5f, -1.0f)),
    ROCK("Rock", listOf(4.5f, 3.5f, 2.0f, 0f, -1.5f, -1.0f, 1.5f, 3.0f, 4.5f, 5.0f)),
    VOCAL("Voces", listOf(-2.5f, -2.0f, -0.5f, 1.5f, 3.5f, 4.5f, 4.0f, 2.5f, 1.0f, 0f)),
    ACOUSTIC("Acústico", listOf(3.0f, 2.5f, 1.5f, 1.0f, 0.5f, 1.5f, 2.5f, 3.0f, 3.5f, 2.5f)),
    CUSTOM("Personalizado", listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f));

    companion object {
        fun fromStorageKey(raw: String?): EqualizerPreset =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: FLAT
    }
}

data class AudioOutputProfile(
    val key: String,
    val labelEs: String,
    val isHeadphones: Boolean
) {
    val legacyRoute: AudioOutputRoute
        get() = if (isHeadphones) AudioOutputRoute.HEADPHONES else AudioOutputRoute.SPEAKER

    companion object {
        val SPEAKER = AudioOutputProfile(key = "speaker", labelEs = "Altavoz", isHeadphones = false)
        val WIRED_HEADPHONES = AudioOutputProfile(key = "wired", labelEs = "Audífonos", isHeadphones = true)

        fun bluetooth(deviceName: String?): AudioOutputProfile {
            val cleanedName = deviceName?.trim().orEmpty()
            if (cleanedName.isEmpty()) {
                return AudioOutputProfile(key = "bt_generic", labelEs = "Bluetooth", isHeadphones = true)
            }
            val slug = cleanedName.lowercase(Locale.ROOT)
                .replace(Regex("[^a-z0-9]+"), "_")
                .trim('_')
                .take(32)
                .ifEmpty { "generic" }
            val shortLabel = if (cleanedName.length > 18) cleanedName.take(18).trimEnd() + "…" else cleanedName
            return AudioOutputProfile(key = "bt_$slug", labelEs = "BT · $shortLabel", isHeadphones = true)
        }
    }
}

data class DspAudioConfig(
    val eqEnabled: Boolean = false,
    val bandGainsDb: FloatArray = FloatArray(ISO_TEN_BAND_HZ.size),
    val balance: Float = 0f,
    val monoEnabled: Boolean = false,
    val crossfeedPercent: Int = 0
)

data class TrackAudioMemory(
    val speed: Float = 1f,
    val pitch: Float = 1f,
    val skipSilence: Boolean = false,
    val balance: Float = 0f,
    val monoEnabled: Boolean = false,
    val crossfeedPercent: Int = 0
)

data class EqualizerBandUi(
    val index: Int,
    val centerHz: Int,
    val levelMb: Int
) {
    val label: String
        get() = if (centerHz >= 1000) {
            val khz = centerHz / 1000f
            if (khz % 1f == 0f) "${khz.toInt()} kHz" else String.format(Locale.US, "%.1f kHz", khz)
        } else {
            "$centerHz Hz"
        }

    val gainDbLabel: String
        get() {
            val db = levelMb / 100f
            return if (db > 0f) String.format(Locale.US, "+%.1f dB", db) else String.format(Locale.US, "%.1f dB", db)
        }
}

data class EqualizerUiState(
    val enabled: Boolean = false,
    val preset: EqualizerPreset = EqualizerPreset.FLAT,
    val minLevelMb: Int = -1200,
    val maxLevelMb: Int = 1200,
    val bands: List<EqualizerBandUi> = defaultTenBands(),
    val bassBoostPercent: Int = 0,
    val virtualizerPercent: Int = 0,
    val balance: Float = 0f,
    val monoEnabled: Boolean = false,
    val crossfeedPercent: Int = 0,
    val activeProfile: AudioOutputProfile = AudioOutputProfile.SPEAKER,
    val volumeNormalizationEnabled: Boolean = true
) {
    val activeOutputRoute: AudioOutputRoute
        get() = activeProfile.legacyRoute
}

fun defaultTenBands(): List<EqualizerBandUi> =
    ISO_TEN_BAND_HZ.mapIndexed { idx, hz -> EqualizerBandUi(index = idx, centerHz = hz, levelMb = 0) }
