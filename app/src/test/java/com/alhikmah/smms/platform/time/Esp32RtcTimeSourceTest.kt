package com.alhikmah.smms.platform.time

import com.alhikmah.smms.domain.DomainError
import com.alhikmah.smms.domain.Outcome
import com.alhikmah.smms.domain.power.PowerConfig
import com.alhikmah.smms.domain.power.PowerDeviceClient
import com.alhikmah.smms.domain.power.PowerDeviceStatus
import com.alhikmah.smms.domain.power.PowerDeviceTime
import com.alhikmah.smms.domain.power.PowerSwitchService
import com.alhikmah.smms.domain.repository.SettingsRepository
import com.alhikmah.smms.domain.settings.AppSettingKeys
import com.alhikmah.smms.domain.time.TimeSourceKind
import com.alhikmah.smms.platform.AppClock
import java.time.Instant
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking

class Esp32RtcTimeSourceTest {
    private val epochSeconds = 1_797_595_200L
    private val settings = MemorySettings()
    private val client = FakeClient()
    private val service = PowerSwitchService(settings, client, FixedClock())

    @Test
    fun `valid device RTC becomes an ESP32 time sample`(): Unit = runBlocking {
        settings.values[AppSettingKeys.POWER_DEVICE_URL] = "http://192.168.1.50"
        client.timeResult = Outcome.Success(
            PowerDeviceTime(epochSeconds = epochSeconds, chip = "DS3231", valid = true),
        )
        val source = Esp32RtcTimeSource(
            power = service,
            wallMillis = { epochSeconds * 1000L },
            monotonicMillis = { 5_000L },
        )

        val sample = source.fetch()

        requireNotNull(sample)
        assertEquals(Instant.ofEpochSecond(epochSeconds), sample.instant)
        assertEquals(TimeSourceKind.ESP32_RTC, sample.source)
        assertEquals("ESP32 RTC (DS3231) @ 192.168.1.50", sample.sourceDetail)
        assertEquals(5_000L, sample.monotonicMillis)
    }

    @Test
    fun `round trip is split around the reported second`(): Unit = runBlocking {
        settings.values[AppSettingKeys.POWER_DEVICE_URL] = "http://192.168.1.50"
        client.timeResult = Outcome.Success(
            PowerDeviceTime(epochSeconds = epochSeconds, chip = "DS3231", valid = true),
        )
        var mono = 1_000L
        val source = Esp32RtcTimeSource(
            power = service,
            wallMillis = { epochSeconds * 1000L },
            monotonicMillis = {
                val current = mono
                mono += 100L
                current
            },
        )

        val sample = source.fetch()

        requireNotNull(sample)
        assertEquals(Instant.ofEpochSecond(epochSeconds).plusMillis(50L), sample.instant)
        assertEquals(1_100L, sample.monotonicMillis)
    }

    @Test
    fun `unset RTC is ignored`(): Unit = runBlocking {
        settings.values[AppSettingKeys.POWER_DEVICE_URL] = "http://192.168.1.50"
        client.timeResult = Outcome.Success(
            PowerDeviceTime(epochSeconds = epochSeconds, chip = "DS3231", valid = false),
        )

        assertNull(Esp32RtcTimeSource(power = service).fetch())
    }

    @Test
    fun `implausible device time is ignored`(): Unit = runBlocking {
        settings.values[AppSettingKeys.POWER_DEVICE_URL] = "http://192.168.1.50"
        client.timeResult = Outcome.Success(
            PowerDeviceTime(epochSeconds = 1L, chip = "DS3231", valid = true),
        )

        assertNull(Esp32RtcTimeSource(power = service).fetch())
    }

    @Test
    fun `unconfigured device is skipped without calling it`(): Unit = runBlocking {
        val result = Esp32RtcTimeSource(power = service).fetch()

        assertNull(result)
        assertEquals(0, client.timeCalls)
    }

    @Test
    fun `device failure is skipped`(): Unit = runBlocking {
        settings.values[AppSettingKeys.POWER_DEVICE_URL] = "http://192.168.1.50"
        client.timeResult = Outcome.Failure(DomainError.ProviderUnavailable("offline"))

        assertNull(Esp32RtcTimeSource(power = service).fetch())
    }

    private class MemorySettings : SettingsRepository {
        val values = mutableMapOf<String, String>()

        override fun observe(key: String): Flow<String?> = flowOf(values[key])

        override suspend fun get(key: String): String? = values[key]

        override suspend fun put(key: String, value: String) {
            values[key] = value
        }

        override suspend fun isSetupCompleted(): Boolean =
            values[AppSettingKeys.SETUP_COMPLETED] == "true"
    }

    private class FixedClock : AppClock {
        override fun now(): Instant = Instant.parse("2026-12-18T12:00:00Z")

        override fun zone(): ZoneId = ZoneId.of("Asia/Makassar")
    }

    private class FakeClient : PowerDeviceClient {
        var timeCalls = 0
            private set
        var timeResult: Outcome<PowerDeviceTime> =
            Outcome.Failure(DomainError.ProviderUnavailable("not configured"))

        override suspend fun status(config: PowerConfig): Outcome<PowerDeviceStatus> =
            Outcome.Failure(DomainError.ProviderUnavailable("unused"))

        override suspend fun setRelay(config: PowerConfig, on: Boolean): Outcome<PowerDeviceStatus> =
            Outcome.Failure(DomainError.ProviderUnavailable("unused"))

        override suspend fun time(config: PowerConfig): Outcome<PowerDeviceTime> {
            timeCalls += 1
            return timeResult
        }

        override suspend fun setTime(config: PowerConfig, epochSeconds: Long): Outcome<Unit> =
            Outcome.Success(Unit)
    }
}
