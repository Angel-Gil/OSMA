package com.ytma.app

import com.ytma.app.domain.model.AccentColorPreset
import com.ytma.app.domain.model.AppVisualStyle
import com.ytma.app.domain.model.CornerStyle
import com.ytma.app.domain.model.LyricsAlignmentPref
import com.ytma.app.domain.model.LyricsFontSizePref
import com.ytma.app.domain.model.LyricsFontWeightPref
import com.ytma.app.domain.model.LyricsTextProcessor
import com.ytma.app.domain.model.TextScalePreference
import com.ytma.app.domain.model.ThemeSurfaceMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsTextProcessorTest {

    @Test
    fun romanizesKoreanJapaneseAndCyrillic() {
        val korean = LyricsTextProcessor.romanize("사랑해요")
        assertNotNull(korean)
        assertEquals("saranghaeyo", korean)

        val japanese = LyricsTextProcessor.romanize("ありがとう")
        assertEquals("arigatou", japanese)

        val katakana = LyricsTextProcessor.romanize("ロック")
        assertEquals("rokku", katakana)

        val digraph = LyricsTextProcessor.romanize("しゃしん")
        assertEquals("shashin", digraph)

        val cyrillic = LyricsTextProcessor.romanize("Привет")
        assertEquals("Privet", cyrillic)
    }

    @Test
    fun skipsPlainLatinLyrics() {
        assertFalse(LyricsTextProcessor.needsRomanization("Hola mundo 123"))
        assertNull(LyricsTextProcessor.romanize("Hola mundo 123"))
        assertTrue(LyricsTextProcessor.needsRomanization("안녕"))
    }

    @Test
    fun visualPreferenceEnumsFallbackSafely() {
        assertEquals(AppVisualStyle.LIQUID_GLASS, AppVisualStyle.fromKey("liquid_glass"))
        assertEquals(AppVisualStyle.YTMA_AMOLED, AppVisualStyle.fromKey("unknown"))
        assertEquals(ThemeSurfaceMode.LIGHT, ThemeSurfaceMode.fromKey("light"))
        assertEquals(AccentColorPreset.EMERALD, AccentColorPreset.fromKey("emerald"))
        assertEquals(CornerStyle.ROUNDED, CornerStyle.fromKey("rounded"))
        assertEquals(TextScalePreference.LARGE, TextScalePreference.fromKey("large"))
        assertEquals(LyricsFontSizePref.SMALL, LyricsFontSizePref.fromKey("small"))
        assertEquals(LyricsFontWeightPref.SEMIBOLD, LyricsFontWeightPref.fromKey("semibold"))
        assertEquals(LyricsAlignmentPref.START, LyricsAlignmentPref.fromKey("start"))
    }
}
