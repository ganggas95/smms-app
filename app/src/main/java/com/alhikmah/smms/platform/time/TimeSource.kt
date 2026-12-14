package com.alhikmah.smms.platform.time

import com.alhikmah.smms.domain.time.TimeSourceKind
import java.time.Instant

/**
 * One verified wall-clock sample. [instant] is the trusted server time at [monotonicMillis], which
 * lets the app clock anchor itself without depending on the Device wall clock afterwards.
 */
data class TimeSample(
    val instant: Instant,
    val monotonicMillis: Long,
    val source: TimeSourceKind,
    val sourceDetail: String,
    val offsetMillis: Long,
)

interface TimeSource {
    /** Returns null when this source is unreachable, malformed, or gives an implausible time. */
    suspend fun fetch(): TimeSample?
}
