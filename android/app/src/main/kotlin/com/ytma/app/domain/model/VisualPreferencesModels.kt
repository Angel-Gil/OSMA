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

enum class AppVisualStyle(val key: String, val labelEs: String) {
    YTMA_AMOLED("ytma", "YTMA"),
    MATERIAL_YOU("material_you", "Material You"),
    LIQUID_GLASS("liquid_glass", "Liquid Glass");

    companion object {
        fun fromKey(raw: String?): AppVisualStyle =
            entries.firstOrNull { it.key.equals(raw, ignoreCase = true) } ?: YTMA_AMOLED
    }
}

enum class ThemeSurfaceMode(val key: String, val labelEs: String) {
    DARK("dark", "Oscuro"),
    AMOLED("amoled", "Negro AMOLED"),
    LIGHT("light", "Claro");

    companion object {
        fun fromKey(raw: String?): ThemeSurfaceMode =
            entries.firstOrNull { it.key.equals(raw, ignoreCase = true) } ?: DARK
    }
}

enum class PlayerColorSource(val key: String, val labelEs: String) {
    ALBUM_ART("album_art", "Colores de la portada"),
    STATIC_THEME("static_theme", "Color fijo del tema");

    companion object {
        fun fromKey(raw: String?): PlayerColorSource =
            entries.firstOrNull { it.key.equals(raw, ignoreCase = true) } ?: ALBUM_ART
    }
}

enum class AccentColorPreset(
    val key: String,
    val labelEs: String,
    val primaryArgb: Long,
    val secondaryArgb: Long,
    val deepAmbientArgb: Long,
    val surfaceTintArgb: Long,
    val isMonochrome: Boolean = false
) {
    RED("red", "Rojo YTMA", 0xFFFF4E45L, 0xFFB81D24L, 0xFF1D0E10L, 0xFF281518L),
    EMERALD("emerald", "Esmeralda", 0xFF26C69AL, 0xFF0F766EL, 0xFF0B1C19L, 0xFF122824L),
    COBALT("cobalt", "Océano", 0xFF42A5F5L, 0xFF1E40AFL, 0xFF0C1524L, 0xFF142136L),
    INDIGO("indigo", "Índigo", 0xFF7C83FFL, 0xFF4338CAL, 0xFF111226L, 0xFF1A1C38L),
    VIOLET("violet", "Violeta", 0xFFB366FFL, 0xFF6D28D9L, 0xFF180F24L, 0xFF241736L),
    ROSE("rose", "Rosa", 0xFFF06292L, 0xFFBE185DL, 0xFF210F18L, 0xFF2E1622L),
    AMBER("amber", "Ámbar", 0xFFE8B85AL, 0xFFB45309L, 0xFF1E170BL, 0xFF2A2111L),
    MONOCHROME("monochrome", "Blanco y negro", 0xFFEAECEFL, 0xFF9EA3AEL, 0xFF101114L, 0xFF1C1E22L, isMonochrome = true);

    val colorArgb: Long
        get() = primaryArgb

    companion object {
        fun fromKey(raw: String?): AccentColorPreset =
            if (raw.isNullOrBlank() || raw.equals("dynamic", ignoreCase = true)) {
                RED
            } else {
                entries.firstOrNull { it.key.equals(raw, ignoreCase = true) } ?: RED
            }
    }
}

enum class CornerStyle(
    val key: String,
    val labelEs: String,
    val smallDp: Int,
    val mediumDp: Int,
    val largeDp: Int
) {
    COMPACT("compact", "Compacto", 6, 10, 14),
    NORMAL("normal", "Normal", 10, 14, 20),
    ROUNDED("rounded", "Suave", 14, 20, 28);

    companion object {
        fun fromKey(raw: String?): CornerStyle =
            entries.firstOrNull { it.key.equals(raw, ignoreCase = true) } ?: NORMAL
    }
}

enum class TextScalePreference(val key: String, val labelEs: String, val scale: Float) {
    COMPACT("compact", "Compacto", 0.92f),
    NORMAL("normal", "Normal", 1.0f),
    LARGE("large", "Grande", 1.12f);

    companion object {
        fun fromKey(raw: String?): TextScalePreference =
            entries.firstOrNull { it.key.equals(raw, ignoreCase = true) } ?: NORMAL
    }
}

enum class LyricsFontSizePref(val key: String, val labelEs: String, val activeSp: Float, val inactiveSp: Float) {
    SMALL("small", "Pequeña", 19f, 15.5f),
    NORMAL("normal", "Normal", 22f, 18f),
    LARGE("large", "Grande", 26f, 20.5f);

    companion object {
        fun fromKey(raw: String?): LyricsFontSizePref =
            entries.firstOrNull { it.key.equals(raw, ignoreCase = true) } ?: NORMAL
    }
}

enum class LyricsFontWeightPref(val key: String, val labelEs: String) {
    NORMAL("normal", "Normal"),
    SEMIBOLD("semibold", "Semi"),
    BOLD("bold", "Negrita");

    companion object {
        fun fromKey(raw: String?): LyricsFontWeightPref =
            entries.firstOrNull { it.key.equals(raw, ignoreCase = true) } ?: BOLD
    }
}

enum class LyricsAlignmentPref(val key: String, val labelEs: String) {
    START("start", "Izquierda"),
    CENTER("center", "Centro");

    companion object {
        fun fromKey(raw: String?): LyricsAlignmentPref =
            entries.firstOrNull { it.key.equals(raw, ignoreCase = true) } ?: CENTER
    }
}

data class LyricsAppearanceConfig(
    val fontSize: LyricsFontSizePref = LyricsFontSizePref.NORMAL,
    val fontWeight: LyricsFontWeightPref = LyricsFontWeightPref.BOLD,
    val alignment: LyricsAlignmentPref = LyricsAlignmentPref.CENTER,
    val showRomanization: Boolean = false,
    val showTranslation: Boolean = false,
    val translationTargetLang: String = "es"
)
