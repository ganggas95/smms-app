package com.alhikmah.smms.platform

import java.time.Clock
import java.time.Instant
import java.time.ZoneId

/**
 * Abstraction over wall clock and timezone so domain logic can be tested with a fixed clock.
 */
interface AppClock {
    fun now(): Instant

    fun zone(): ZoneId

    fun nowMillis(): Long = now().toEpochMilli()
}

class SystemAppClock(private val zoneId: ZoneId) : AppClock {
    private val clock: Clock = Clock.system(zoneId)

    override fun now(): Instant = clock.instant()

    override fun zone(): ZoneId = zoneId
}
