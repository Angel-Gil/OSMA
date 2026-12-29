package com.osma.app

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.osma.app.domain.model.AccentColorPreset
import com.osma.app.domain.model.PlayerColorSource
import com.osma.app.ui.theme.ensureContrastFor
import com.osma.app.ui.theme.extractPaletteFromArgbPixels
import com.osma.app.ui.theme.rgbToHsvPure
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeAndPaletteTest {

    @Test
    fun grayscaleArtworkProducesMonochromePalette() {
        val pixels = IntArray(400) { idx ->
            val shade = (idx * 37) % 256
            (0xFF shl 24) or (shade shl 16) or (shade shl 8) or shade
        }
        val palette = extractPaletteFromArgbPixels(pixels)
        assertTrue(palette.isMonochrome)
        val hsv = FloatArray(3)
        rgbToHsvPure(0xFFEAECEF.toInt(), hsv)
        assertTrue(hsv[1] < 0.08f)
    }

    @Test
    fun grayscaleWithTinyColorArtifactRemainsMonochrome() {
        val pixels = IntArray(400) { idx ->
            if (idx < 4) {
                0xFFFF0000.toInt() // 1% ruido cromático
            } else {
                val shade = (idx * 19) % 256
                (0xFF shl 24) or (shade shl 16) or (shade shl 8) or shade
            }
        }
        val palette = extractPaletteFromArgbPixels(pixels)
        assertTrue(palette.isMonochrome)
    }

    @Test
    fun vibrantBlueArtworkProducesBlueChromaticPalette() {
        val pixels = IntArray(400) { 0xFF1E88E5.toInt() }
        val palette = extractPaletteFromArgbPixels(pixels)
        assertFalse(palette.isMonochrome)
        assertTrue(palette.accent.blue > palette.accent.red)
    }

    @Test
    fun ensureContrastAdaptsLightAndDarkSurfaces() {
        val lightAdapted = Color(0xFFFFF59D).ensureContrastFor(isLightSurface = true)
        assertTrue(lightAdapted.luminance() <= 0.45f)

        val neutralLight = Color(0xFFEAECEF).ensureContrastFor(isLightSurface = true)
        assertTrue(neutralLight.luminance() <= 0.25f)

        val darkAdapted = Color(0xFF151820).ensureContrastFor(isLightSurface = false)
        assertTrue(darkAdapted.luminance() >= 0.22f)
    }

    @Test
    fun legacyDynamicKeyAndPlayerColorSourceFallback() {
        assertEquals(AccentColorPreset.RED, AccentColorPreset.fromKey("dynamic"))
        assertEquals(AccentColorPreset.MONOCHROME, AccentColorPreset.fromKey("monochrome"))
        assertEquals(PlayerColorSource.ALBUM_ART, PlayerColorSource.fromKey(null))
        assertEquals(PlayerColorSource.STATIC_THEME, PlayerColorSource.fromKey("static_theme"))
    }
}
