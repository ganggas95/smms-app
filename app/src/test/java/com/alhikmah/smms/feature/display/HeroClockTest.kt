package com.alhikmah.smms.feature.display

import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class HeroClockTest {
    private val zone = ZoneId.of("Asia/Makassar")

    @Test
    fun `parts are two digits and colon blinks on even seconds`() {
        val odd = heroClockParts(ZonedDateTime.of(2026, 12, 11, 5, 7, 9, 0, zone))

        assertEquals("05", odd.hour)
        assertEquals("07", odd.minute)
        assertEquals("09", odd.second)
        assertFalse(odd.colonVisible)
    }

    @Test
    fun `even second makes the colon visible`() {
        val even = heroClockParts(ZonedDateTime.of(2026, 12, 11, 5, 7, 10, 0, zone))

        assertEquals("10", even.second)
        assertTrue(even.colonVisible)
    }

    @Test
    fun `midnight pads every part with two digits`() {
        val midnight = heroClockParts(ZonedDateTime.of(2026, 12, 11, 0, 0, 0, 0, zone))

        assertEquals("00", midnight.hour)
        assertEquals("00", midnight.minute)
        assertEquals("00", midnight.second)
        assertTrue(midnight.colonVisible)
    }
}
