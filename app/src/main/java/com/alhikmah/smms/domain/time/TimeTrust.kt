package com.alhikmah.smms.domain.time

import java.time.Duration
import java.time.Instant

/**
 * How much SMMS trusts the wall clock it is currently using. The app-level clock is corrected by
 * network time sources; the Android system clock cannot be changed by a normal application.
 */
enum class TimeTrust {
    /** No sync attempt has finished yet. The display uses the system clock without alarming. */
    SYNCING,

    /** An NTP/HTTP/manual sync succeeded in this process and the anchor is authoritative. */
    TRUSTED,

    /** Sync failed but there is no evidence the system clock is wrong. The system clock is used. */
    UNVERIFIED,

    /** The system clock is provably wrong. The display must not show time-dependent data. */
    INVALID,
}

enum class TimeSourceKind {
    SYSTEM,
    NTP,
    HTTP,
    ESP32_RTC,
    MANUAL,
}

data class TimeInfo(
    val trust: TimeTrust = TimeTrust.TRUSTED,
    val source: TimeSourceKind = TimeSourceKind.SYSTEM,
    val sourceDetail: String? = null,
    val lastSyncEpochMillis: Long? = null,
    val offsetMillis: Long? = null,
    val lastError: String? = null,
) {
    /** True when the display must fall back to the explicit clock warning / safe mode. */
    val isWarning: Boolean get() = trust == TimeTrust.INVALID
}

/**
 * Pure rules shared by the startup bootstrap, the network sync coordinator, and unit tests.
 * A clock that is earlier than the first plausible release date, or earlier than the last trusted
 * sync by more than the tolerance, is definitely wrong.
 */
object TimeTrustPolicy {
    val MIN_SANE_INSTANT: Instant = Instant.parse("2026-01-01T00:00:00Z")
    val MAX_SANE_INSTANT: Instant = Instant.parse("2100-01-01T00:00:00Z")
    val BACKWARD_TOLERANCE: Duration = Duration.ofHours(1)

    fun isSane(instant: Instant): Boolean =
        !instant.isBefore(MIN_SANE_INSTANT) && !instant.isAfter(MAX_SANE_INSTANT)

    fun evaluate(systemNow: Instant, lastTrusted: Instant?): TimeTrust {
        if (!isSane(systemNow)) return TimeTrust.INVALID
        if (lastTrusted != null &&
            systemNow.isBefore(lastTrusted.minus(BACKWARD_TOLERANCE))
        ) {
            return TimeTrust.INVALID
        }
        return TimeTrust.UNVERIFIED
    }
}
