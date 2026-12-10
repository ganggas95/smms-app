package com.alhikmah.smms.feature.display

import com.alhikmah.smms.domain.model.DisplayThemeId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DisplayThemeTest {
    @Test
    fun `default theme is AL_HIKMAH and all seven themes resolve`() {
        assertEquals(DisplayThemeId.AL_HIKMAH, DisplayThemeId.DEFAULT)
        assertEquals(7, DisplayThemeId.entries.size)
        DisplayThemeId.entries.forEach { theme ->
            assertEquals(theme, DisplayThemeId.fromId(theme.id))
            assertEquals(theme, DisplayThemeId.fromId(theme.id.lowercase()))
            assertEquals(theme, displayThemeSpec(theme).id)
        }
    }

    @Test
    fun `sinematik uses the hero template with all overlay components`() {
        val spec = displayThemeSpec(DisplayThemeId.SINEMATIK)
        assertEquals(DisplayTemplate.HERO_OVERLAY, spec.template)
        assertTrue(spec.lightPanels)
        assertTrue(spec.showModeChip)
        assertTrue(spec.showEventBanner)
        assertTrue(spec.showSettingsBadge)
    }

    @Test
    fun `only light panel themes request light priority foreground`() {
        assertTrue(displayThemeSpec(DisplayThemeId.MINIMALIS_SIANG).lightPanels)
        assertTrue(displayThemeSpec(DisplayThemeId.SINEMATIK).lightPanels)
        assertFalse(displayThemeSpec(DisplayThemeId.AL_HIKMAH).lightPanels)
        assertFalse(displayThemeSpec(DisplayThemeId.KUBAH_MALAM).lightPanels)
    }

    @Test
    fun `friday card text uses primary colours on light panels`() {
        val sinematik = displayThemeSpec(DisplayThemeId.SINEMATIK)
        assertEquals(sinematik.primaryText, fridayCardTextColors(sinematik).label)
        assertEquals(sinematik.primaryText, fridayCardTextColors(sinematik).date)

        val minimalis = displayThemeSpec(DisplayThemeId.MINIMALIS_SIANG)
        assertEquals(minimalis.primaryText, fridayCardTextColors(minimalis).label)
        assertEquals(minimalis.primaryText, fridayCardTextColors(minimalis).date)

        val dark = displayThemeSpec(DisplayThemeId.AL_HIKMAH)
        assertEquals(dark.accent, fridayCardTextColors(dark).label)
        assertEquals(dark.highlight, fridayCardTextColors(dark).date)
    }

    @Test
    fun `unknown or blank theme falls back to default`() {
        assertNull(DisplayThemeId.fromId(null))
        assertNull(DisplayThemeId.fromId("  "))
        assertNull(DisplayThemeId.fromId("UNKNOWN_THEME"))
        assertEquals(DisplayThemeId.AL_HIKMAH, DisplayThemeId.resolve(null))
        assertEquals(DisplayThemeId.AL_HIKMAH, DisplayThemeId.resolve("UNKNOWN_THEME"))
    }
}
