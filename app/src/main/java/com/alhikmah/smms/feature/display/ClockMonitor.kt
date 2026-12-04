package com.alhikmah.smms.feature.display

import kotlin.math.abs

/**
 * Detects wall-clock jumps that cannot be explained by monotonic elapsed time. It does not try to
 * correct the clock; it only lets the display show an honest warning.
 */
class ClockMonitor(
    private val thresholdMillis: Long = 5_000L,
) {
    private var lastWallMillis: Long? = null
    private var lastMonotonicMillis: Long? = null

    var warning: Boolean = false
        private set

    fun sample(wallMillis: Long, monotonicMillis: Long): Boolean {
        val previousWall = lastWallMillis
        val previousMonotonic = lastMonotonicMillis
        lastWallMillis = wallMillis
        lastMonotonicMillis = monotonicMillis
        if (previousWall == null || previousMonotonic == null) return warning

        val wallDelta = wallMillis - previousWall
        val monotonicDelta = monotonicMillis - previousMonotonic
        if (abs(wallDelta - monotonicDelta) > thresholdMillis) {
            warning = true
        }
        return warning
    }
}
