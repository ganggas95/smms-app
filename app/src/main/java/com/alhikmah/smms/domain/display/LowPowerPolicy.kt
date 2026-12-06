package com.alhikmah.smms.domain.display

import com.alhikmah.smms.domain.model.LowPowerConfig
import com.alhikmah.smms.domain.model.LowPowerState
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Pure time-window resolver. A window may start on any day and cross midnight.
 */
object LowPowerPolicy {
    fun evaluate(now: Instant, zone: ZoneId, config: LowPowerConfig): LowPowerState {
        if (!config.enabled) return LowPowerState()
        if (config.durationMinutes !in
            LowPowerConfig.MIN_DURATION_MINUTES..LowPowerConfig.MAX_DURATION_MINUTES
        ) {
            return LowPowerState()
        }
        val dim = config.dimPercent.coerceIn(0, LowPowerConfig.MAX_DIM_PERCENT)
        val today = now.atZone(zone).toLocalDate()
        // Check today's window and the previous day's window so an overnight window such as
        // 23:00 + 8 hours is still active at 00:30.
        return listOf(today, today.minusDays(1)).firstNotNullOfOrNull { date ->
            window(date, zone, config, now, dim)
        } ?: LowPowerState()
    }

    private fun window(
        date: LocalDate,
        zone: ZoneId,
        config: LowPowerConfig,
        now: Instant,
        dim: Int,
    ): LowPowerState? {
        val start = date.atTime(config.start).atZone(zone).toInstant()
        val end = start.plusSeconds(config.durationMinutes * 60L)
        if (now.isBefore(start) || !now.isBefore(end)) return null
        return LowPowerState(
            active = true,
            windowStart = start,
            windowEnd = end,
            dimPercent = dim,
        )
    }
}
