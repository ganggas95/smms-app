package com.alhikmah.smms.domain.time

import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TimeTrustPolicyTest {
    private val lastTrusted = Instant.parse("2026-12-13T12:00:00Z")

    @Test
    fun `clock before the first plausible release date is invalid`() {
        assertEquals(
            TimeTrust.INVALID,
            TimeTrustPolicy.evaluate(Instant.parse("2025-06-01T00:00:00Z"), null),
        )
    }

    @Test
    fun `clock far behind the last trusted sync is invalid`() {
        assertEquals(
            TimeTrust.INVALID,
            TimeTrustPolicy.evaluate(Instant.parse("2026-12-13T10:00:00Z"), lastTrusted),
        )
    }

    @Test
    fun `small backward drift is only unverified`() {
        assertEquals(
            TimeTrust.UNVERIFIED,
            TimeTrustPolicy.evaluate(Instant.parse("2026-12-13T11:30:00Z"), lastTrusted),
        )
    }

    @Test
    fun `clock after the last trusted sync without evidence is unverified`() {
        assertEquals(
            TimeTrust.UNVERIFIED,
            TimeTrustPolicy.evaluate(Instant.parse("2026-12-14T12:00:00Z"), lastTrusted),
        )
    }

    @Test
    fun `sane range guards absurd network and manual times`() {
        assertTrue(TimeTrustPolicy.isSane(Instant.parse("2026-12-13T12:00:00Z")))
        assertFalse(TimeTrustPolicy.isSane(Instant.parse("1970-01-01T00:00:00Z")))
        assertFalse(TimeTrustPolicy.isSane(Instant.parse("2200-01-01T00:00:00Z")))
    }

    @Test
    fun `time info reports warning only for invalid trust`() {
        assertFalse(TimeInfo(trust = TimeTrust.TRUSTED).isWarning)
        assertFalse(TimeInfo(trust = TimeTrust.UNVERIFIED).isWarning)
        assertFalse(TimeInfo(trust = TimeTrust.SYNCING).isWarning)
        assertTrue(TimeInfo(trust = TimeTrust.INVALID).isWarning)
    }
}
