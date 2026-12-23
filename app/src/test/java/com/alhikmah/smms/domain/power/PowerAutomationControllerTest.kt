package com.alhikmah.smms.domain.power

import com.alhikmah.smms.domain.DomainError
import com.alhikmah.smms.domain.Outcome
import com.alhikmah.smms.domain.display.AudioStart
import com.alhikmah.smms.domain.model.PrayerName
import com.alhikmah.smms.domain.repository.SettingsRepository
import com.alhikmah.smms.domain.settings.AppSettingKeys
import com.alhikmah.smms.platform.AppClock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest

private class AutomationTestClock(private val now: Instant) : AppClock {
    override fun now(): Instant = now

    override fun zone(): ZoneId = ZoneId.of("Asia/Makassar")
}

private class AutomationMemorySettings(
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

private class AutomationFakeClient : PowerDeviceClient {
    val relayCalls = mutableListOf<Boolean>()
    var relayResult: Outcome<PowerDeviceStatus> = Outcome.Success(PowerDeviceStatus(relayOn = false))

    override suspend fun status(config: PowerConfig): Outcome<PowerDeviceStatus> =
        Outcome.Success(PowerDeviceStatus(relayOn = false))

    override suspend fun setRelay(
        config: PowerConfig,
        on: Boolean,
    ): Outcome<PowerDeviceStatus> {
        relayCalls += on
        return when (val result = relayResult) {
            is Outcome.Failure -> result
            is Outcome.Success -> Outcome.Success(result.value.copy(relayOn = on))
        }
    }

    override suspend fun time(config: PowerConfig): Outcome<PowerDeviceTime> =
        Outcome.Success(PowerDeviceTime(valid = true))

    override suspend fun setTime(config: PowerConfig, epochSeconds: Long): Outcome<Unit> =
        Outcome.Success(Unit)
}

@OptIn(ExperimentalCoroutinesApi::class)
class PowerAutomationControllerTest {
    private val zone = ZoneId.of("Asia/Makassar")
    private val date = LocalDate.of(2026, 12, 5)
    private val azan = date.atTime(java.time.LocalTime.parse("04:45")).atZone(zone).toInstant()
    private val prayerEnd = azan.plusSeconds(35 * 60L)
    private val audioStart = azan.minusSeconds(15 * 60L)

    private fun at(time: String): Instant =
        date.atTime(java.time.LocalTime.parse(time)).atZone(zone).toInstant()

    private fun window() = PrayerPowerWindow(
        date = date,
        prayer = PrayerName.SUBUH,
        start = azan,
        end = prayerEnd,
    )

    private fun audioStarts() = listOf(AudioStart(PrayerName.SUBUH, audioStart))

    private fun service(clock: Instant, client: AutomationFakeClient): PowerSwitchService =
        PowerSwitchService(
            settings = AutomationMemorySettings(
                mutableMapOf(
                    AppSettingKeys.POWER_ENABLED to "true",
                    AppSettingKeys.POWER_DEVICE_URL to "http://192.168.1.50",
                    AppSettingKeys.POWER_DEVICE_TOKEN to "",
                ),
            ),
            client = client,
            clock = AutomationTestClock(clock),
        )

    @Test
    fun `relay turns on at lead time once per prayer session`() = runTest {
        val client = AutomationFakeClient()
        val controller = PowerAutomationController(
            power = service(at("04:28"), client),
            scope = this,
        )
        val config = PowerAutomationConfig(autoOnEnabled = true, autoOnLeadSeconds = 60)

        controller.onTick(
            now = at("04:28:59"),
            date = date,
            config = config,
            audioStarts = audioStarts(),
            prayerWindows = listOf(window()),
            audioActive = false,
        )
        advanceUntilIdle()
        assertEquals(emptyList(), client.relayCalls)

        controller.onTick(
            now = at("04:29:00"),
            date = date,
            config = config,
            audioStarts = audioStarts(),
            prayerWindows = listOf(window()),
            audioActive = false,
        )
        advanceUntilIdle()
        assertEquals(listOf(true), client.relayCalls)

        controller.onTick(
            now = at("04:29:01"),
            date = date,
            config = config,
            audioStarts = audioStarts(),
            prayerWindows = listOf(window()),
            audioActive = false,
        )
        advanceUntilIdle()
        assertEquals(listOf(true), client.relayCalls)
    }

    @Test
    fun `auto off waits until prayer end and never cuts active audio`() = runTest {
        val client = AutomationFakeClient()
        val controller = PowerAutomationController(
            power = service(at("05:19"), client),
            scope = this,
        )
        val config = PowerAutomationConfig(autoOnEnabled = false, autoOffEnabled = true)

        controller.onTick(
            now = at("05:19:00"),
            date = date,
            config = config,
            audioStarts = emptyList(),
            prayerWindows = listOf(window()),
            audioActive = false,
        )
        advanceUntilIdle()
        assertEquals(emptyList(), client.relayCalls)

        controller.onTick(
            now = at("05:20:00"),
            date = date,
            config = config,
            audioStarts = emptyList(),
            prayerWindows = listOf(window()),
            audioActive = true,
        )
        advanceUntilIdle()
        assertEquals(emptyList(), client.relayCalls)

        controller.onTick(
            now = at("05:20:10"),
            date = date,
            config = config,
            audioStarts = emptyList(),
            prayerWindows = listOf(window()),
            audioActive = false,
        )
        advanceUntilIdle()
        assertEquals(listOf(false), client.relayCalls)
    }

    @Test
    fun `failed automatic switch is retried a limited number of times`() = runTest {
        val client = AutomationFakeClient().apply {
            relayResult = Outcome.Failure(DomainError.ProviderUnavailable("ESP32 mati"))
        }
        val controller = PowerAutomationController(
            power = service(at("04:30"), client),
            scope = this,
            retryCooldownMillis = 5_000L,
            maxAttempts = 2,
        )
        val config = PowerAutomationConfig(autoOnEnabled = true, autoOnLeadSeconds = 0)

        suspend fun tick(now: Instant) {
            controller.onTick(
                now = now,
                date = date,
                config = config,
                audioStarts = audioStarts(),
                prayerWindows = listOf(window()),
                audioActive = false,
            )
            advanceUntilIdle()
        }

        tick(at("04:30:00"))
        assertEquals(listOf(true), client.relayCalls)

        tick(at("04:30:04"))
        assertEquals(listOf(true), client.relayCalls)

        tick(at("04:30:05"))
        assertEquals(listOf(true, true), client.relayCalls)

        tick(at("04:30:20"))
        assertEquals(listOf(true, true), client.relayCalls)
    }
}
