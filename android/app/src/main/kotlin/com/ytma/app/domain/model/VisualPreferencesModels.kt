package com.ytma.app.domain.model

enum class RefreshRatePreference(val key: String, val labelEs: String) {
    AUTO("auto", "Automático"),
    MAX_HIGH("max_high", "Máx. Hz"),
    BATTERY_60("battery_60", "60 Hz");

    companion object {
        fun fromKey(raw: String?): RefreshRatePreference =
            entries.firstOrNull { it.key.equals(raw, ignoreCase = true) } ?: MAX_HIGH
    }
}

enum class PlayerBackdropStyle(val key: String, val labelEs: String) {
    FLUID_AURORA("fluid_aurora", "Fluido"),
    STATIC_GRADIENT("static_gradient", "Estático"),
    PURE_AMOLED("pure_amoled", "Negro AMOLED");

    companion object {
        fun fromKey(raw: String?): PlayerBackdropStyle =
            entries.firstOrNull { it.key.equals(raw, ignoreCase = true) } ?: FLUID_AURORA
    }
}

enum class AmbientIntensity(val key: String, val labelEs: String, val factor: Float) {
    VIBRANT("vibrant", "Vibrante", 1f),
    SUBTLE("subtle", "Sutil", 0.45f),
    OFF("off", "Apagado", 0f);

    companion object {
        fun fromKey(raw: String?): AmbientIntensity =
            entries.firstOrNull { it.key.equals(raw, ignoreCase = true) } ?: VIBRANT
    }
}

enum class AudioOutputRoute(val key: String, val labelEs: String) {
    SPEAKER("speaker", "Altavoz"),
    HEADPHONES("headphones", "Audífonos / Bluetooth")
}
