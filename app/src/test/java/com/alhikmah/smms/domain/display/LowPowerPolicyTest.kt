package com.alhikmah.smms.domain.display

import com.alhikmah.smms.domain.model.LowPowerConfig
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LowPowerPolicyTest {
    private val zone = ZoneId.of("Asia/Makassar")

    private fun at(date: String, time: String): Instant =
        java.time.LocalDate.parse(date).atTime(LocalTime.parse(time)).atZone(zone).toInstant()

    @Test
    fun `disabled config is never active`() {
        val state = LowPowerPolicy.evaluate(
            at("2026-12-06", "00:30"),
            zone,
            LowPowerConfig(enabled = false, start = LocalTime.MIDNIGHT, durationMinutes = 360),
        )

        assertFalse(state.active)
    }

    @Test
    fun `window starts exactly at start and ends exactly at end`() {
        val config = LowPowerConfig(
            enabled = true,
            start = LocalTime.MIDNIGHT,
            durationMinutes = 360,
            dimPercent = 30,
        )

        assertTrue(LowPowerPolicy.evaluate(at("2026-12-06", "00:00"), zone, config).active)
        assertTrue(LowPowerPolicy.evaluate(at("2026-12-06", "05:59"), zone, config).active)
        assertFalse(LowPowerPolicy.evaluate(at("2026-12-06", "06:00"), zone, config).active)
        assertFalse(LowPowerPolicy.evaluate(at("2026-12-06", "23:59"), zone, config).active)
    }

    @Test
    fun `overnight window is active after midnight`() {
        val config = LowPowerConfig(
            enabled = true,
            start = LocalTime.parse("23:00"),
            durationMinutes = 480,
            dimPercent = 45,
        )

        val afterMidnight = LowPowerPolicy.evaluate(at("2026-12-07", "00:30"), zone, config)
        assertTrue(afterMidnight.active)
        assertEquals(45, afterMidnight.dimPercent)
        assertEquals(at("2026-12-06", "23:00"), afterMidnight.windowStart)
        assertEquals(at("2026-12-07", "07:00"), afterMidnight.windowEnd)

        assertFalse(LowPowerPolicy.evaluate(at("2026-12-07", "07:00"), zone, config).active)
    }

    @Test
    fun `short window does not extend past its duration`() {
        val config = LowPowerConfig(
            enabled = true,
            start = LocalTime.parse("22:00"),
            durationMinutes = 60,
        )

        assertTrue(LowPowerPolicy.evaluate(at("2026-12-06", "22:30"), zone, config).active)
        assertFalse(LowPowerPolicy.evaluate(at("2026-12-06", "23:00"), zone, config).active)
    }

    @Test
    fun `invalid duration is ignored`() {
        val config = LowPowerConfig(enabled = true, durationMinutes = 0)
        assertFalse(LowPowerPolicy.evaluate(at("2026-12-06", "00:30"), zone, config).active)
    }
}
