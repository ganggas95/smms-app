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
    fun `defaults contain copy for every focus state`() {
        val config = CountdownWordingConfig.DEFAULT
        assertEquals(DEFAULT_PRE_AZAN_TITLE, config.preAzan.title)
        assertEquals(DEFAULT_PRE_AZAN_BODY, config.preAzan.body)
        assertEquals(DEFAULT_PRE_AZAN_SOURCE, config.preAzan.source)
        assertFalse(config.preAzan.silentIcons)
        assertEquals(DEFAULT_AZAN_TITLE, config.azan.title)
        assertEquals(DEFAULT_AZAN_BODY, config.azan.body)
        assertFalse(config.azan.silentIcons)
        assertEquals(DEFAULT_PRE_IQAMAH_TITLE, config.preIqamah.title)
        assertEquals(DEFAULT_PRE_IQAMAH_BODY, config.preIqamah.body)
        assertTrue(config.preIqamah.silentIcons)
        assertEquals(DEFAULT_IQAMAH_TITLE, config.iqamah.title)
        assertEquals(DEFAULT_IQAMAH_BODY, config.iqamah.body)
        assertTrue(config.iqamah.silentIcons)
        assertEquals(DEFAULT_RECOVERY_TITLE, config.recovery.title)
        assertEquals(DEFAULT_RECOVERY_BODY, config.recovery.body)
        assertTrue(config.recovery.silentIcons)
        assertEquals(DEFAULT_FRIDAY_KHUTBAH_TITLE, config.fridayKhutbah.title)
        assertEquals(DEFAULT_FRIDAY_KHUTBAH_BODY, config.fridayKhutbah.body)
        assertTrue(config.fridayKhutbah.silentIcons)
        assertEquals(DEFAULT_FRIDAY_SHALAT_TITLE, config.fridayShalat.title)
        assertEquals(DEFAULT_FRIDAY_SHALAT_BODY, config.fridayShalat.body)
        assertTrue(config.fridayShalat.silentIcons)
    }

    @Test
    fun `encode and decode round-trip a custom config`() {
        val config = CountdownWordingConfig(
            preAzan = CountdownCopy(title = "A", body = "B", source = "C", silentIcons = true),
            azan = CountdownCopy(title = "D", body = "E", source = "F", silentIcons = false),
            preIqamah = CountdownCopy(title = "G", body = "H", source = "I", silentIcons = true),
            iqamah = CountdownCopy(title = "J", body = "K", source = "L", silentIcons = false),
            recovery = CountdownCopy(title = "M", body = "N", source = "O", silentIcons = true),
            fridayKhutbah = CountdownCopy(title = "P", body = "Q", source = "R", silentIcons = false),
            fridayShalat = CountdownCopy(title = "S", body = "T", source = "U", silentIcons = true),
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
        assertEquals(CountdownWordingConfig.DEFAULT.azan, config.azan)
        assertEquals(CountdownWordingConfig.DEFAULT.fridayKhutbah, config.fridayKhutbah)
    }

    @Test
    fun `1_3_1 json with only pre states still gets new defaults`() {
        val legacy = """
            {"preAzan":{"title":"Lama azan","body":"Isi","source":"","silentIcons":false},
             "preIqamah":{"title":"Lama iqamah","body":"Isi","source":"","silentIcons":true}}
        """.trimIndent()

        val config = CountdownWordingConfig.decode(legacy)

        assertEquals("Lama azan", config.preAzan.title)
        assertEquals("Lama iqamah", config.preIqamah.title)
        assertEquals(DEFAULT_AZAN, config.azan)
        assertEquals(DEFAULT_IQAMAH, config.iqamah)
        assertEquals(DEFAULT_RECOVERY, config.recovery)
        assertEquals(DEFAULT_FRIDAY_KHUTBAH, config.fridayKhutbah)
        assertEquals(DEFAULT_FRIDAY_SHALAT, config.fridayShalat)
    }

    @Test
    fun `normalization trims fields and converts windows line endings`() {
        val config = CountdownWordingConfig(
            recovery = CountdownCopy(
                title = "  A\r\nB  ",
                body = " x\ry ",
                source = "  z  ",
            ),
        )

        val normalized = config.normalized()

        assertEquals("A\nB", normalized.recovery.title)
        assertEquals("x\ny", normalized.recovery.body)
        assertEquals("z", normalized.recovery.source)
    }
}
