package com.alhikmah.smms.feature.display

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ClockMonitorTest {
    @Test
    fun `stable clock does not warn`() {
        val monitor = ClockMonitor(thresholdMillis = 5_000)

        monitor.sample(1_000_000, 10_000)
        monitor.sample(1_001_000, 11_000)

        assertFalse(monitor.warning)
    }

    @Test
    fun `wall clock jump warns`() {
        val monitor = ClockMonitor(thresholdMillis = 5_000)

        monitor.sample(1_000_000, 10_000)
        monitor.sample(1_020_000, 11_000)

        assertTrue(monitor.warning)
    }

    @Test
    fun `small drift is tolerated`() {
        val monitor = ClockMonitor(thresholdMillis = 5_000)

        monitor.sample(1_000_000, 10_000)
        monitor.sample(1_004_000, 11_000)

        assertFalse(monitor.warning)
    }
}
