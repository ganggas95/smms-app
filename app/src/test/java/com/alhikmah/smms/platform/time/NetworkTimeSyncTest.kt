package com.alhikmah.smms.platform.time

import com.alhikmah.smms.domain.Outcome
import com.alhikmah.smms.domain.model.AuditEntry
import com.alhikmah.smms.domain.repository.AuditRepository
import com.alhikmah.smms.domain.repository.SettingsRepository
import com.alhikmah.smms.domain.settings.AppSettingKeys
import com.alhikmah.smms.domain.time.TimeSourceKind
import com.alhikmah.smms.domain.time.TimeTrust
import com.alhikmah.smms.platform.SystemAppClock
import java.time.Instant
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest

@OptIn(ExperimentalCoroutinesApi::class)
class NetworkTimeSyncTest {
    private val zone = ZoneId.of("Asia/Makassar")
    private val trusted = Instant.parse("2026-12-13T12:00:00Z")
    private var wallMillis = trusted.toEpochMilli()
    private var monotonicMillis = 1_000L
    private val clock = SystemAppClock(
        zoneId = zone,
        wallMillis = { wallMillis },
        monotonicMillis = { monotonicMillis },
    )
    private val settings = FakeSettingsRepository()
    private val audit = FakeAuditRepository()

    @Test
    fun `initialize marks a clock that is behind the persisted sync as invalid`() = runTest {
        wallMillis = Instant.parse("2025-01-01T00:00:00Z").toEpochMilli()
        settings.values[AppSettingKeys.TIME_SYNC_LAST_SUCCESS_AT] =
            trusted.toEpochMilli().toString()
        val sync = sync(scope = this, sources = emptyList())

        sync.initialize()

        assertEquals(TimeTrust.INVALID, clock.timeInfo.trust)
    }

    @Test
    fun `initialize keeps syncing for a plausible clock`() = runTest {
        val sync = sync(scope = this, sources = emptyList())

        sync.initialize()

        assertEquals(TimeTrust.SYNCING, clock.timeInfo.trust)
    }

    @Test
    fun `successful ntp sync anchors the clock and persists metadata`() = runTest {
        val sample = sample(trusted, monotonicMillis)
        val sync = sync(scope = this, sources = listOf(FakeTimeSource(sample)))

        val result = sync.syncNow(force = true)

        assertIs<Outcome.Success<*>>(result)
        assertEquals(TimeTrust.TRUSTED, clock.timeInfo.trust)
        assertEquals(trusted, clock.now())
        assertEquals(
            trusted.toEpochMilli().toString(),
            settings.values[AppSettingKeys.TIME_SYNC_LAST_SUCCESS_AT],
        )
        assertEquals("NTP:time.test", settings.values[AppSettingKeys.TIME_SYNC_LAST_SOURCE])
    }

    @Test
    fun `failed sync keeps an invalid clock invalid`() = runTest {
        wallMillis = Instant.parse("2025-01-01T00:00:00Z").toEpochMilli()
        settings.values[AppSettingKeys.TIME_SYNC_LAST_SUCCESS_AT] =
            trusted.toEpochMilli().toString()
        val sync = sync(scope = this, sources = listOf(FakeTimeSource(null)))
        sync.initialize()

        val result = sync.syncNow(force = true)

        assertIs<Outcome.Failure>(result)
        assertEquals(TimeTrust.INVALID, clock.timeInfo.trust)
    }

    @Test
    fun `failed sync without evidence keeps the clock unverified`() = runTest {
        val sync = sync(scope = this, sources = listOf(FakeTimeSource(null)))
        sync.initialize()

        sync.syncNow(force = true)

        assertEquals(TimeTrust.UNVERIFIED, clock.timeInfo.trust)
    }

    @Test
    fun `manual sync validates the value and records an audit entry`() = runTest {
        val sync = sync(scope = this, sources = emptyList())

        val tooOld = sync.applyManualTime(
            epochMillis = Instant.parse("1970-01-01T00:00:00Z").toEpochMilli(),
            adminId = "admin-1",
            ip = "192.168.1.10",
        )
        assertIs<Outcome.Failure>(tooOld)

        val applied = sync.applyManualTime(
            epochMillis = trusted.toEpochMilli(),
            adminId = "admin-1",
            ip = "192.168.1.10",
        )

        assertIs<Outcome.Success<*>>(applied)
        assertEquals(TimeTrust.TRUSTED, clock.timeInfo.trust)
        assertEquals(1, audit.entries.size)
        assertEquals("TIME_SYNC_MANUAL", audit.entries.first().action)
    }

    @Test
    fun `automatic sync is throttled unless forced`() = runTest {
        val source = CountingTimeSource(sample(trusted, monotonicMillis))
        val sync = sync(scope = this, sources = listOf(source))
        sync.initialize()

        sync.syncNow(force = false)
        sync.syncNow(force = false)
        assertEquals(1, source.calls)

        sync.syncNow(force = true)
        assertEquals(2, source.calls)
    }

    @Test
    fun `esp32 rtc is used when earlier sources fail and is not written back`() = runTest {
        val rtc = sample(
            trusted,
            monotonicMillis,
            source = TimeSourceKind.ESP32_RTC,
            detail = "ESP32 RTC (DS3231) @ 192.168.1.50",
        )
        val writes = mutableListOf<Long>()
        val sync = sync(
            scope = this,
            sources = listOf(FakeTimeSource(null), FakeTimeSource(rtc)),
            timeWriter = TrustedTimeWriter { writes += it },
        )
        sync.initialize()

        val result = sync.syncNow(force = true)
        advanceUntilIdle()

        assertIs<Outcome.Success<*>>(result)
        assertEquals(TimeTrust.TRUSTED, clock.timeInfo.trust)
        assertEquals(TimeSourceKind.ESP32_RTC, clock.timeInfo.source)
        assertEquals("ESP32 RTC (DS3231) @ 192.168.1.50", clock.timeInfo.sourceDetail)
        assertTrue(writes.isEmpty())
    }

    @Test
    fun `ntp wins over rtc and trusted time is written back`() = runTest {
        val ntp = sample(trusted, monotonicMillis)
        val rtc = sample(
            trusted.plusSeconds(60),
            monotonicMillis,
            source = TimeSourceKind.ESP32_RTC,
            detail = "ESP32 RTC (DS3231)",
        )
        val writes = mutableListOf<Long>()
        val sync = sync(
            scope = this,
            sources = listOf(FakeTimeSource(ntp), FakeTimeSource(rtc)),
            timeWriter = TrustedTimeWriter { writes += it },
        )
        sync.initialize()

        val result = sync.syncNow(force = true)
        advanceUntilIdle()

        assertIs<Outcome.Success<*>>(result)
        assertEquals(TimeSourceKind.NTP, clock.timeInfo.source)
        assertEquals(listOf(trusted.epochSecond), writes)
    }

    @Test
    fun `manual time is written back to the device`() = runTest {
        val writes = mutableListOf<Long>()
        val sync = sync(
            scope = this,
            sources = emptyList(),
            timeWriter = TrustedTimeWriter { writes += it },
        )

        val result = sync.applyManualTime(
            epochMillis = trusted.toEpochMilli(),
            adminId = "admin-1",
            ip = "192.168.1.10",
        )
        advanceUntilIdle()

        assertIs<Outcome.Success<*>>(result)
        assertEquals(listOf(trusted.epochSecond), writes)
    }

    @Test
    fun `write back failure does not fail the sync`() = runTest {
        val sync = sync(
            scope = this,
            sources = listOf(FakeTimeSource(sample(trusted, monotonicMillis))),
            timeWriter = TrustedTimeWriter { throw IllegalStateException("offline") },
        )
        sync.initialize()

        val result = sync.syncNow(force = true)
        advanceUntilIdle()

        assertIs<Outcome.Success<*>>(result)
        assertEquals(TimeTrust.TRUSTED, clock.timeInfo.trust)
    }

    private fun sync(
        scope: TestScope,
        sources: List<TimeSource>,
        timeWriter: TrustedTimeWriter? = null,
    ): NetworkTimeSync = NetworkTimeSync(
        clock = clock,
        settings = settings,
        audit = audit,
        scope = scope,
        sources = sources,
        timeWriter = timeWriter,
    )

    private fun sample(
        instant: Instant,
        monotonic: Long,
        source: TimeSourceKind = TimeSourceKind.NTP,
        detail: String = "NTP:time.test",
    ): TimeSample = TimeSample(
        instant = instant,
        monotonicMillis = monotonic,
        source = source,
        sourceDetail = detail,
        offsetMillis = instant.toEpochMilli() - wallMillis,
    )

    private class FakeTimeSource(private val sample: TimeSample?) : TimeSource {
        override suspend fun fetch(): TimeSample? = sample
    }

    private class CountingTimeSource(private val sample: TimeSample) : TimeSource {
        var calls: Int = 0
            private set

        override suspend fun fetch(): TimeSample {
            calls += 1
            return sample
        }
    }

    private class FakeSettingsRepository : SettingsRepository {
        val values = mutableMapOf<String, String>()

        override fun observe(key: String): Flow<String?> = flowOf(values[key])

        override suspend fun get(key: String): String? = values[key]

        override suspend fun put(key: String, value: String) {
            values[key] = value
        }

        override suspend fun isSetupCompleted(): Boolean =
            values[AppSettingKeys.SETUP_COMPLETED] == "true"
    }

    private class FakeAuditRepository : AuditRepository {
        val entries = mutableListOf<AuditEntry>()

        override suspend fun record(
            adminId: String?,
            action: String,
            entityType: String,
            entityId: String?,
            summary: Map<String, String?>,
            ip: String?,
        ): Outcome<Unit> {
            entries += AuditEntry(
                id = entries.size.toString(),
                adminId = adminId,
                action = action,
                entityType = entityType,
                entityId = entityId,
                changeSummary = summary.toString(),
                ip = ip,
                createdAt = 0L,
            )
            return Outcome.Success(Unit)
        }

        override fun observePage(limit: Int, offset: Int): Flow<List<AuditEntry>> =
            flowOf(emptyList())

        override suspend fun count(): Int = entries.size
    }
}
