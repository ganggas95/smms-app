package com.alhikmah.smms.feature.display

import androidx.compose.ui.text.font.FontFamily
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ArabicTextSupportTest {
    @Test
    fun `detects arabic and non-arabic text accurately`() {
        assertFalse(ArabicTextSupport.containsArabic("Masjid Al-Hikmah · Zuhur 11:56"))
        assertTrue(ArabicTextSupport.containsArabic("بِسْمِ اللَّهِ الرَّحْمَٰنِ الرَّحِيمِ"))
        assertTrue(ArabicTextSupport.containsArabic("QS Al-Ikhlas: قُلْ هُوَ اللَّهُ أَحَدٌ"))
    }

    @Test
    fun `formats mixed text with separate font spans`() {
        val googleSans = FontFamily.SansSerif
        val amiri = FontFamily.Serif
        val mixed = ArabicTextSupport.formatMixedText(
            text = "Doa: رَبَّنَا آتِنَا",
            nonArabicFont = googleSans,
            arabicFont = amiri,
        )
        assertEquals("Doa: رَبَّنَا آتِنَا", mixed.text)
        assertTrue(mixed.spanStyles.any { it.item.fontFamily == googleSans })
        assertTrue(mixed.spanStyles.any { it.item.fontFamily == amiri })
    }
}
