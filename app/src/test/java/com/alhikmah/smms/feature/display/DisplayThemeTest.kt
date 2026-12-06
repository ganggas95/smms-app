package com.alhikmah.smms.feature.display

import com.alhikmah.smms.domain.model.DisplayThemeId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DisplayThemeTest {
    @Test
    fun `default theme is AL_HIKMAH and all six themes resolve`() {
        assertEquals(DisplayThemeId.AL_HIKMAH, DisplayThemeId.DEFAULT)
        assertEquals(6, DisplayThemeId.entries.size)
        DisplayThemeId.entries.forEach { theme ->
            assertEquals(theme, DisplayThemeId.fromId(theme.id))
            assertEquals(theme, DisplayThemeId.fromId(theme.id.lowercase()))
            assertEquals(theme, displayThemeSpec(theme).id)
        }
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
