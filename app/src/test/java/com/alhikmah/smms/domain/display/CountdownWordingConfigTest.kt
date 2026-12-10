package com.alhikmah.smms.domain.display

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CountdownWordingConfigTest {
    @Test
    fun `missing or invalid setting falls back to defaults`() {
        assertEquals(CountdownWordingConfig.DEFAULT, CountdownWordingConfig.decode(null))
        assertEquals(CountdownWordingConfig.DEFAULT, CountdownWordingConfig.decode("  "))
        assertEquals(CountdownWordingConfig.DEFAULT, CountdownWordingConfig.decode("{\"preAzan\":"))
    }

    @Test
    fun `defaults contain the documented azan and iqamah copy`() {
        val config = CountdownWordingConfig.DEFAULT
        assertEquals(DEFAULT_PRE_AZAN_TITLE, config.preAzan.title)
        assertEquals(DEFAULT_PRE_AZAN_BODY, config.preAzan.body)
        assertEquals(DEFAULT_PRE_AZAN_SOURCE, config.preAzan.source)
        assertFalse(config.preAzan.silentIcons)
        assertEquals(DEFAULT_PRE_IQAMAH_TITLE, config.preIqamah.title)
        assertEquals(DEFAULT_PRE_IQAMAH_BODY, config.preIqamah.body)
        assertTrue(config.preIqamah.silentIcons)
    }

    @Test
    fun `encode and decode round-trip a custom config`() {
        val config = CountdownWordingConfig(
            preAzan = CountdownCopy(title = "A", body = "B", source = "C", silentIcons = true),
            preIqamah = CountdownCopy(title = "D", body = "E", source = "F", silentIcons = false),
        )

        assertEquals(config, CountdownWordingConfig.decode(config.encode()))
    }

    @Test
    fun `partial json keeps defaults for missing fields`() {
        val config = CountdownWordingConfig.decode("""{"preAzan":{"title":"Judul saja"}}""")

        assertEquals("Judul saja", config.preAzan.title)
        assertEquals("", config.preAzan.body)
        assertEquals("", config.preAzan.source)
        assertFalse(config.preAzan.silentIcons)
        assertEquals(CountdownWordingConfig.DEFAULT.preIqamah, config.preIqamah)
    }

    @Test
    fun `normalization trims fields and converts windows line endings`() {
        val copy = CountdownCopy(title = "  A\r\nB  ", body = " x\ry ")

        val normalized = copy.normalized()

        assertEquals("A\nB", normalized.title)
        assertEquals("x\ny", normalized.body)
    }
}
