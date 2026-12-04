package com.alhikmah.smms.domain.time

import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals

class CountdownCalculatorTest {
    private val now = Instant.parse("2026-12-05T05:30:00Z")

    @Test
    fun `formats remaining time from absolute instants`() {
        val target = now.plusSeconds(2 * 3600 + 3 * 60 + 4)

        val countdown = CountdownCalculator.between(now, target)

        assertEquals(2L * 3600 + 3 * 60 + 4, countdown.totalSeconds)
        assertEquals(2, countdown.hours)
        assertEquals(3, countdown.minutes)
        assertEquals(4, countdown.seconds)
        assertEquals("02:03:04", countdown.formatted())
    }

    @Test
    fun `past target clamps to zero`() {
        val target = now.minusSeconds(1)

        assertEquals(Countdown.ZERO, CountdownCalculator.between(now, target))
        assertEquals("00:00:00", CountdownCalculator.format(now, target))
    }

    @Test
    fun `counts down across midnight`() {
        val lateEvening = Instant.parse("2026-12-05T15:59:59Z")
        val earlyMorning = Instant.parse("2026-12-05T16:00:00Z")

        assertEquals("00:00:01", CountdownCalculator.format(lateEvening, earlyMorning))
    }

    @Test
    fun `handles durations longer than a day`() {
        val target = now.plusSeconds(50 * 3600L)

        val countdown = CountdownCalculator.between(now, target)

        assertEquals(50, countdown.hours)
        assertEquals(0, countdown.minutes)
        assertEquals("50:00:00", countdown.formatted())
    }
}
