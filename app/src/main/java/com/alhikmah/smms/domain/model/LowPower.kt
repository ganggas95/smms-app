package com.alhikmah.smms.domain.model

import java.time.Instant
import java.time.LocalTime

/**
 * Night-time presentation mode. This is intentionally a visual mode: it dims the rendered
 * content and shows a static, cheap-to-render slide. It does not change the TV panel brightness.
 */
data class LowPowerConfig(
    val enabled: Boolean = false,
    val start: LocalTime = LocalTime.MIDNIGHT,
    val durationMinutes: Int = DEFAULT_DURATION_MINUTES,
    val dimPercent: Int = DEFAULT_DIM_PERCENT,
) {
    companion object {
        const val DEFAULT_DURATION_MINUTES = 360
        const val MIN_DURATION_MINUTES = 1
        const val MAX_DURATION_MINUTES = 720
        const val DEFAULT_DIM_PERCENT = 30
        const val MAX_DIM_PERCENT = 60
    }
}

data class LowPowerState(
    val active: Boolean = false,
    val windowStart: Instant? = null,
    val windowEnd: Instant? = null,
    val dimPercent: Int = 0,
)
