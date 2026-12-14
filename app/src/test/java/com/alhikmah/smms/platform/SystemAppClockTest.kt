package com.alhikmah.smms.platform

import com.alhikmah.smms.domain.time.TimeSourceKind
import com.alhikmah.smms.domain.time.TimeTrust
import java.time.Instant
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals

class SystemAppClockTest {
    private var wallMillis: Long = 0L
    private var monotonicMillis: Long = 1_000L
    private val clock = SystemAppClock(
        zoneId = ZoneId.of("Asia/Makassar"),
        wallMillis = { wallMillis },
        monotonicMillis = { monotonicMillis },
    )

    @Test
    fun `follows the system wall clock before the first sync`() {
        wallMillis = 1_765_000_000_000L

        assertEquals(Instant.ofEpochMilli(wallMillis), clock.now())
        assertEquals(ZoneId.of("Asia/Makassar"), clock.zone())
    }

    @Test
    fun `advances from the monotonic anchor and ignores later wall clock jumps`() {
        clock.applyTrustedTime(
            epochMillis = Instant.parse("2026-12-13T12:00:00Z").toEpochMilli(),
            monotonicMillis = monotonicMillis,
            source = TimeSourceKind.NTP,
            sourceDetail = "NTP:id.pool.ntp.org",
            offsetMillis = -1_000L,
        )

        wallMillis = 0L
        monotonicMillis += 6_000L

        assertEquals(Instant.parse("2026-12-13T12:00:06Z"), clock.now())
        assertEquals(TimeTrust.TRUSTED, clock.timeInfo.trust)
        assertEquals("NTP:id.pool.ntp.org", clock.timeInfo.sourceDetail)
        assertEquals(-1_000L, clock.timeInfo.offsetMillis ?: 0L)
    }

    @Test
    fun `keeps the anchor when a later automatic sync fails`() {
        clock.applyTrustedTime(
            epochMillis = Instant.parse("2026-12-13T12:00:00Z").toEpochMilli(),
            monotonicMillis = monotonicMillis,
            source = TimeSourceKind.HTTP,
            sourceDetail = "HTTP:connectivitycheck.gstatic.com",
            offsetMillis = 0L,
        )

        clock.markTrust(TimeTrust.INVALID, "jaringan terputus")

        assertEquals(TimeTrust.TRUSTED, clock.timeInfo.trust)
        assertEquals("jaringan terputus", clock.timeInfo.lastError)
    }

    @Test
    fun `seeds persisted metadata without trusting it`() {
        clock.seedLastSync(1_700_000_000_000L, "NTP:id.pool.ntp.org")

        assertEquals(TimeTrust.SYNCING, clock.timeInfo.trust)
        assertEquals(1_700_000_000_000L, clock.timeInfo.lastSyncEpochMillis ?: -1L)
        assertEquals("NTP:id.pool.ntp.org", clock.timeInfo.sourceDetail)
    }

    @Test
    fun `reports invalid trust before an anchor and recovers after a manual sync`() {
        wallMillis = Instant.parse("2025-01-01T00:00:00Z").toEpochMilli()
        clock.markTrust(TimeTrust.INVALID, "jam perangkat terlalu mundur")
        assertEquals(TimeTrust.INVALID, clock.timeInfo.trust)
        assertEquals(Instant.parse("2025-01-01T00:00:00Z"), clock.now())

        clock.applyTrustedTime(
            epochMillis = Instant.parse("2026-12-13T12:00:00Z").toEpochMilli(),
            monotonicMillis = monotonicMillis,
            source = TimeSourceKind.MANUAL,
            sourceDetail = "Dashboard",
            offsetMillis = 1L,
        )

        assertEquals(TimeTrust.TRUSTED, clock.timeInfo.trust)
        assertEquals(Instant.parse("2026-12-13T12:00:00Z"), clock.now())
    }

    @Test
    fun `exposes the raw system clock separately from the trusted clock`() {
        wallMillis = Instant.parse("2026-12-13T10:00:00Z").toEpochMilli()
        clock.applyTrustedTime(
            epochMillis = Instant.parse("2026-12-13T12:00:00Z").toEpochMilli(),
            monotonicMillis = monotonicMillis,
            source = TimeSourceKind.NTP,
            sourceDetail = "NTP:time.google.com",
            offsetMillis = 2 * 60 * 60 * 1_000L,
        )

        assertEquals(Instant.parse("2026-12-13T10:00:00Z"), clock.systemNow())
        assertEquals(Instant.parse("2026-12-13T12:00:00Z"), clock.now())
    }
}
