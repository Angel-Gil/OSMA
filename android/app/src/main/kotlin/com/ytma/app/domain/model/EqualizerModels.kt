package com.ytma.app.domain.model

enum class EqualizerPreset(val labelEs: String, val gainsDb: List<Float>) {
    FLAT("Plano", listOf(0f, 0f, 0f, 0f, 0f)),
    BASS_BOOST("Bajos", listOf(6f, 4.5f, 0f, 1f, 2f)),
    LATIN("Latino", listOf(5f, 3f, -1f, 2.5f, 4f)),
    POP("Pop", listOf(-1f, 2.5f, 4.5f, 2f, -1f)),
    ROCK("Rock", listOf(4.5f, 2.5f, -1.5f, 3f, 5f)),
    VOCAL("Voces", listOf(-2f, 1f, 4.5f, 3.5f, 1f)),
    ACOUSTIC("Acústico", listOf(3f, 2f, 1f, 3f, 3.5f)),
    CUSTOM("Personalizado", listOf(0f, 0f, 0f, 0f, 0f));

    companion object {
        fun fromStorageKey(raw: String?): EqualizerPreset =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: FLAT
    }
}

data class EqualizerBandUi(
    val index: Int,
    val centerHz: Int,
    val levelMb: Int
) {
    val label: String
        get() = if (centerHz >= 1000) {
            val khz = centerHz / 1000f
            if (khz % 1f == 0f) "${khz.toInt()} kHz" else String.format("%.1f kHz", khz)
        } else {
            "$centerHz Hz"
        }

    val gainDbLabel: String
        get() {
            val db = levelMb / 100f
            return if (db > 0f) String.format("+%.1f dB", db) else String.format("%.1f dB", db)
        }
}

data class EqualizerUiState(
    val enabled: Boolean = false,
    val preset: EqualizerPreset = EqualizerPreset.FLAT,
    val minLevelMb: Int = -1500,
    val maxLevelMb: Int = 1500,
    val bands: List<EqualizerBandUi> = defaultBands(),
    val bassBoostPercent: Int = 0,
    val virtualizerPercent: Int = 0,
    val activeOutputRoute: AudioOutputRoute = AudioOutputRoute.SPEAKER,
    val volumeNormalizationEnabled: Boolean = true
)

private fun defaultBands(): List<EqualizerBandUi> = listOf(
    EqualizerBandUi(0, 60, 0),
    EqualizerBandUi(1, 230, 0),
    EqualizerBandUi(2, 910, 0),
    EqualizerBandUi(3, 3600, 0),
    EqualizerBandUi(4, 14000, 0)
)
