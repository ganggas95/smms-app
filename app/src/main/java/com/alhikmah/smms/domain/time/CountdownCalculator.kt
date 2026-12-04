package com.alhikmah.smms.domain.time

import java.time.Duration
import java.time.Instant
import java.util.Locale

/**
 * Absolute countdown value. Always derived from the difference between two instants, never from a
 * decrementing counter.
 */
data class Countdown(
    val totalSeconds: Long,
    val hours: Long,
    val minutes: Long,
    val seconds: Long,
) {
    fun formatted(): String = String.format(Locale.ROOT, "%02d:%02d:%02d", hours, minutes, seconds)

    companion object {
        val ZERO = Countdown(totalSeconds = 0, hours = 0, minutes = 0, seconds = 0)
    }
}

object CountdownCalculator {
    fun between(now: Instant, target: Instant): Countdown {
        val seconds = Duration.between(now, target).seconds.coerceAtLeast(0)
        return Countdown(
            totalSeconds = seconds,
            hours = seconds / 3600,
            minutes = (seconds % 3600) / 60,
            seconds = seconds % 60,
        )
    }

    fun format(now: Instant, target: Instant): String = between(now, target).formatted()
}
