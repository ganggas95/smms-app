package com.alhikmah.smms.domain.power

import com.alhikmah.smms.domain.DomainError
import com.alhikmah.smms.domain.Outcome
import com.alhikmah.smms.domain.repository.SettingsRepository
import com.alhikmah.smms.domain.settings.AppSettingKeys
import com.alhikmah.smms.platform.AppClock
import java.time.Instant
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking

private class MutableClock(
    var current: Instant = Instant.parse("2026-12-12T00:00:00Z"),
) : AppClock {
    override fun now(): Instant = current

    override fun zone(): ZoneId = ZoneId.of("Asia/Makassar")

    fun advance(millis: Long) {
        current = current.plusMillis(millis)
    }
}

private class MemorySettings(
    private val values: MutableMap<String, String> = mutableMapOf(),
) : SettingsRepository {
    override fun observe(key: String): Flow<String?> = flowOf(values[key])

    override suspend fun get(key: String): String? = values[key]

    override suspend fun put(key: String, value: String) {
        values[key] = value
    }

    override suspend fun isSetupCompleted(): Boolean =
        values[AppSettingKeys.SETUP_COMPLETED] == "true"
}

private class RecordingClient(
    var result: Outcome<PowerDeviceStatus>,
) : PowerDeviceClient {
    var calls = 0
        private set

    override suspend fun status(config: PowerConfig): Outcome<PowerDeviceStatus> {
        calls += 1
        return result
    }

    override suspend fun setRelay(config: PowerConfig, on: Boolean): Outcome<PowerDeviceStatus> {
        calls += 1
        return when (val current = result) {
            is Outcome.Failure -> current
            is Outcome.Success -> Outcome.Success(current.value.copy(relayOn = on))
        }
    }
}

class PowerSwitchServiceTest {
    private val clock = MutableClock()

    private fun success(relayOn: Boolean = false): Outcome<PowerDeviceStatus> = Outcome.Success(
        PowerDeviceStatus(
            relayOn = relayOn,
            deviceName = "Sound System Uji",
            firmware = "1.0.0-test",
            ip = "192.168.1.50",
            rssiDbm = -55,
            uptimeSeconds = 120,
        ),
    )

    private fun enabledSettings(): MemorySettings = MemorySettings(
        mutableMapOf(
            AppSettingKeys.POWER_ENABLED to "true",
            AppSettingKeys.POWER_DEVICE_URL to "http://192.168.1.50",
            AppSettingKeys.POWER_DEVICE_TOKEN to "",
        ),
    )

    @Test
    fun `status without configuration does not call device`(): Unit = runBlocking {
        val client = RecordingClient(success())
        val service = PowerSwitchService(MemorySettings(), client, clock)

        val status = service.status()

        assertEquals(false, status.configured)
        assertEquals(false, status.online)
        assertEquals(0, client.calls)
    }

    @Test
    fun `status disabled does not call device`(): Unit = runBlocking {
        val settings = MemorySettings(
            mutableMapOf(
                AppSettingKeys.POWER_ENABLED to "false",
                AppSettingKeys.POWER_DEVICE_URL to "http://192.168.1.50",
            ),
        )
        val client = RecordingClient(success())
        val service = PowerSwitchService(settings, client, clock)

        val status = service.status()

        assertEquals(true, status.configured)
        assertEquals(false, status.enabled)
        assertEquals(false, status.online)
        assertEquals(0, client.calls)
    }

    @Test
    fun `status caches result and force bypasses cache`(): Unit = runBlocking {
        val client = RecordingClient(success(relayOn = false))
        val service = PowerSwitchService(enabledSettings(), client, clock)

        val first = service.status()
        assertEquals(true, first.online)
        assertEquals(false, first.relayOn)
        assertEquals(1, client.calls)

        clock.advance(500)
        service.status()
        assertEquals(1, client.calls)

        service.status(force = true)
        assertEquals(2, client.calls)
    }

    @Test
    fun `status failure keeps last relay state and error`(): Unit = runBlocking {
        val client = RecordingClient(success(relayOn = true))
        val service = PowerSwitchService(enabledSettings(), client, clock)

        service.status()
        clock.advance(5_000)
        client.result = Outcome.Failure(DomainError.ProviderUnavailable("Perangkat mati"))

        val status = service.status(force = true)

        assertEquals(false, status.online)
        assertEquals(true, status.relayOn)
        assertEquals("Perangkat mati", status.lastError)
    }

    @Test
    fun `switch requires configured and enabled device`(): Unit = runBlocking {
        val service = PowerSwitchService(MemorySettings(), RecordingClient(success()), clock)

        val result = service.switch(true)

        assertIs<Outcome.Failure>(result)
        assertIs<DomainError.Conflict>(result.error)
    }

    @Test
    fun `switch calls device and returns relay state`(): Unit = runBlocking {
        val client = RecordingClient(success())
        val service = PowerSwitchService(enabledSettings(), client, clock)

        val result = service.switch(true)

        val status = assertIs<Outcome.Success<PowerStatus>>(result).value
        assertEquals(true, status.relayOn)
        assertEquals(1, client.calls)
    }

    @Test
    fun `update config normalizes url and keeps token when null`(): Unit = runBlocking {
        val settings = MemorySettings(
            mutableMapOf(AppSettingKeys.POWER_DEVICE_TOKEN to "token-lama"),
        )
        val service = PowerSwitchService(settings, RecordingClient(success()), clock)

        val result = service.updateConfig(
            PowerConfigUpdate(
                enabled = true,
                deviceUrl = " 192.168.1.50:8000 ",
                token = null,
            ),
        )

        val config = assertIs<Outcome.Success<PowerConfig>>(result).value
        assertEquals("http://192.168.1.50:8000", config.deviceUrl)
        assertEquals("token-lama", config.token)
        assertEquals("true", settings.get(AppSettingKeys.POWER_ENABLED))
        assertEquals("http://192.168.1.50:8000", settings.get(AppSettingKeys.POWER_DEVICE_URL))
    }

    @Test
    fun `update config clears token with empty string`(): Unit = runBlocking {
        val settings = MemorySettings(
            mutableMapOf(AppSettingKeys.POWER_DEVICE_TOKEN to "token-lama"),
        )
        val service = PowerSwitchService(settings, RecordingClient(success()), clock)

        val result = service.updateConfig(
            PowerConfigUpdate(enabled = false, deviceUrl = "", token = ""),
        )

        val config = assertIs<Outcome.Success<PowerConfig>>(result).value
        assertEquals("", config.deviceUrl)
        assertEquals("", config.token)
    }

    @Test
    fun `update config requires url when enabled`(): Unit = runBlocking {
        val service = PowerSwitchService(
            MemorySettings(),
            RecordingClient(success()),
            clock,
        )

        val result = service.updateConfig(
            PowerConfigUpdate(enabled = true, deviceUrl = ""),
        )

        val error = assertIs<DomainError.Validation>(assertIs<Outcome.Failure>(result).error)
        assertEquals("deviceUrl", error.field)
    }

    @Test
    fun `update config rejects public url`(): Unit = runBlocking {
        val service = PowerSwitchService(
            MemorySettings(),
            RecordingClient(success()),
            clock,
        )

        val result = service.updateConfig(
            PowerConfigUpdate(enabled = true, deviceUrl = "8.8.8.8"),
        )

        val error = assertIs<DomainError.Validation>(assertIs<Outcome.Failure>(result).error)
        assertEquals("deviceUrl", error.field)
    }

    @Test
    fun `update config rejects token with whitespace`(): Unit = runBlocking {
        val service = PowerSwitchService(
            MemorySettings(),
            RecordingClient(success()),
            clock,
        )

        val result = service.updateConfig(
            PowerConfigUpdate(
                enabled = true,
                deviceUrl = "192.168.1.50",
                token = "token dengan spasi",
            ),
        )

        val error = assertIs<DomainError.Validation>(assertIs<Outcome.Failure>(result).error)
        assertEquals("token", error.field)
    }
}
