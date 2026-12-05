package com.alhikmah.smms.feature.display

import com.alhikmah.smms.domain.model.BackgroundMode
import com.alhikmah.smms.domain.model.DisplayBackground
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DisplayBackgroundTest {
    @Test
    fun `default is the existing dark theme`() {
        val background = DisplayBackground()

        assertEquals(BackgroundMode.THEME, background.mode)
        assertEquals("#06131A", background.colorHex)
        assertEquals(40, background.dimPercent)
        assertNull(background.imageVersion)
        assertNull(background.imagePath)
    }

    @Test
    fun `mode parsing is case insensitive and rejects unknown values`() {
        assertEquals(BackgroundMode.IMAGE, BackgroundMode.fromId("image"))
        assertEquals(BackgroundMode.COLOR, BackgroundMode.fromId("CoLoR"))
        assertNull(BackgroundMode.fromId("VIDEO"))
        assertNull(BackgroundMode.fromId(null))
    }

    @Test
    fun `color pattern accepts six digit hex only`() {
        assertTrue(DisplayBackground.COLOR_PATTERN.matches("#06131A"))
        assertTrue(DisplayBackground.COLOR_PATTERN.matches("#abcdef"))
        assertFalse(DisplayBackground.COLOR_PATTERN.matches("#FFF"))
        assertFalse(DisplayBackground.COLOR_PATTERN.matches("06131A"))
        assertFalse(DisplayBackground.COLOR_PATTERN.matches("#GGGGGG"))
    }

    @Test
    fun `image limit is eight mebibytes`() {
        assertEquals(8 * 1024 * 1024, DisplayBackground.MAX_IMAGE_BYTES)
        assertEquals(0, DisplayBackground.MIN_DIM)
        assertEquals(80, DisplayBackground.MAX_DIM)
    }
}
