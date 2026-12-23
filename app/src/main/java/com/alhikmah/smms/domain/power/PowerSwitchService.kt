package com.alhikmah.smms.domain.power

import com.alhikmah.smms.domain.DomainError
import com.alhikmah.smms.domain.Outcome
import com.alhikmah.smms.domain.repository.SettingsRepository
import com.alhikmah.smms.domain.settings.AppSettingKeys
import com.alhikmah.smms.domain.time.TimeTrustPolicy
import com.alhikmah.smms.platform.AppClock
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Sumber tunggal untuk konfigurasi dan kontrol daya sound system.
 *
 * Status perangkat di-cache singkat di memori agar auto-refresh dashboard tidak membanjiri
 * ESP32. Error jaringan tidak dilempar: [status] selalu mengembalikan keadaan terakhir yang
 * diketahui beserta pesan [PowerStatus.lastError].
 */
class PowerSwitchService(
    private val settings: SettingsRepository,
    private val client: PowerDeviceClient,
    private val clock: AppClock,
    private val cacheTtlMillis: Long = 2_000L,
) {
    private val mutex = Mutex()
    private var cachedStatus: PowerStatus? = null
    private var cachedAtMillis: Long = 0L

    suspend fun config(): PowerConfig = readConfig()

    suspend fun automationConfig(): PowerAutomationConfig {
        val rawLead = settings.get(AppSettingKeys.POWER_AUTO_ON_LEAD_SECONDS)?.toIntOrNull()
            ?: PowerAutomationConfig.DEFAULT_AUTO_ON_LEAD_SECONDS
        return PowerAutomationConfig(
            autoOnEnabled = settings.get(AppSettingKeys.POWER_AUTO_ON_ENABLED)
                ?.toBooleanStrictOrNull() ?: false,
            autoOnLeadSeconds = rawLead.coerceIn(
                PowerAutomationConfig.MIN_AUTO_ON_LEAD_SECONDS,
                PowerAutomationConfig.MAX_AUTO_ON_LEAD_SECONDS,
            ),
            autoOffEnabled = settings.get(AppSettingKeys.POWER_AUTO_OFF_ENABLED)
                ?.toBooleanStrictOrNull() ?: false,
        )
    }

    suspend fun updateAutomationConfig(
        update: PowerAutomationConfig,
    ): Outcome<PowerAutomationConfig> = mutex.withLock {
        if (update.autoOnLeadSeconds !in (
                PowerAutomationConfig.MIN_AUTO_ON_LEAD_SECONDS..
                    PowerAutomationConfig.MAX_AUTO_ON_LEAD_SECONDS
                )
        ) {
            return@withLock Outcome.Failure(
                DomainError.Validation(
                    "autoOnLeadSeconds",
                    "Lead time harus ${PowerAutomationConfig.MIN_AUTO_ON_LEAD_SECONDS}–" +
                        "${PowerAutomationConfig.MAX_AUTO_ON_LEAD_SECONDS} detik",
                ),
            )
        }
        settings.put(AppSettingKeys.POWER_AUTO_ON_ENABLED, update.autoOnEnabled.toString())
        settings.put(
            AppSettingKeys.POWER_AUTO_ON_LEAD_SECONDS,
            update.autoOnLeadSeconds.toString(),
        )
        settings.put(AppSettingKeys.POWER_AUTO_OFF_ENABLED, update.autoOffEnabled.toString())
        Outcome.Success(update)
    }

    suspend fun updateConfig(update: PowerConfigUpdate): Outcome<PowerConfig> = mutex.withLock {
        val rawUrl = update.deviceUrl.trim()
        val normalizedUrl = when {
            rawUrl.isEmpty() && !update.enabled -> ""
            else -> try {
                PowerDeviceUrl.normalize(rawUrl)
            } catch (error: IllegalArgumentException) {
                return@withLock Outcome.Failure(
                    DomainError.Validation(
                        "deviceUrl",
                        error.message ?: "Alamat perangkat tidak valid",
                    ),
                )
            }
        }

        val current = readConfig()
        val token = when (val incoming = update.token) {
            null -> current.token
            else -> {
                val trimmed = incoming.trim()
                if (trimmed.length > MAX_TOKEN_LENGTH) {
                    return@withLock Outcome.Failure(
                        DomainError.Validation("token", "Token maksimal $MAX_TOKEN_LENGTH karakter"),
                    )
                }
                if (trimmed.any { it.isWhitespace() }) {
                    return@withLock Outcome.Failure(
                        DomainError.Validation("token", "Token tidak boleh mengandung spasi"),
                    )
                }
                trimmed
            }
        }

        settings.put(AppSettingKeys.POWER_ENABLED, update.enabled.toString())
        settings.put(AppSettingKeys.POWER_DEVICE_URL, normalizedUrl)
        settings.put(AppSettingKeys.POWER_DEVICE_TOKEN, token)
        cachedStatus = null
        cachedAtMillis = 0L
        Outcome.Success(PowerConfig(enabled = update.enabled, deviceUrl = normalizedUrl, token = token))
    }

    /**
     * Status perangkat saat ini. Tidak pernah melempar error jaringan.
     *
     * @param force lewati cache 2 detik (dipakai tombol "Segarkan").
     */
    suspend fun status(force: Boolean = false): PowerStatus = mutex.withLock {
        val config = readConfig()
        if (!config.configured) {
            return@withLock PowerStatus(
                enabled = config.enabled,
                configured = false,
                online = false,
            )
        }
        if (!config.enabled) {
            return@withLock PowerStatus(
                enabled = false,
                configured = true,
                online = false,
                deviceUrl = config.deviceUrl,
            )
        }

        val now = clock.nowMillis()
        val cached = cachedStatus
        if (!force && cached != null && now - cachedAtMillis < cacheTtlMillis) {
            return@withLock cached
        }

        when (val outcome = client.status(config)) {
            is Outcome.Success -> {
                val status = outcome.value.toStatus(config.deviceUrl, now)
                cachedStatus = status
                cachedAtMillis = now
                status
            }

            is Outcome.Failure -> PowerStatus(
                enabled = true,
                configured = true,
                online = false,
                relayOn = cached?.relayOn,
                deviceUrl = config.deviceUrl,
                deviceName = cached?.deviceName,
                firmware = cached?.firmware,
                ip = cached?.ip,
                rssiDbm = cached?.rssiDbm,
                uptimeSeconds = cached?.uptimeSeconds,
                resetReason = cached?.resetReason,
                resetReasonCode = cached?.resetReasonCode,
                bootCount = cached?.bootCount,
                brownoutCount = cached?.brownoutCount,
                temperatureC = cached?.temperatureC,
                temperatureValid = cached?.temperatureValid,
                temperatureSensorReady = cached?.temperatureSensorReady,
                temperatureSensorCount = cached?.temperatureSensorCount,
                temperatureSensor = cached?.temperatureSensor,
                temperatureAgeSeconds = cached?.temperatureAgeSeconds,
                temperatureStatus = cached?.temperatureStatus,
                temperatureWarnC = cached?.temperatureWarnC,
                temperatureCriticalC = cached?.temperatureCriticalC,
                lastSeenAt = cached?.lastSeenAt,
                lastError = outcome.error.message,
            )
        }
    }

    suspend fun switch(on: Boolean): Outcome<PowerStatus> = mutex.withLock {
        val config = readConfig()
        if (!config.configured) {
            return@withLock Outcome.Failure(
                DomainError.Conflict("Perangkat ESP32 belum dikonfigurasi"),
            )
        }
        if (!config.enabled) {
            return@withLock Outcome.Failure(
                DomainError.Conflict("Kontrol daya belum diaktifkan"),
            )
        }

        when (val outcome = client.setRelay(config, on)) {
            is Outcome.Failure -> Outcome.Failure(outcome.error)
            is Outcome.Success -> {
                val now = clock.nowMillis()
                val status = outcome.value.toStatus(config.deviceUrl, now)
                cachedStatus = status
                cachedAtMillis = now
                Outcome.Success(status)
            }
        }
    }

    /**
     * Membaca RTC perangkat untuk sumber waktu SMMS. Sengaja tidak bergantung pada
     * `power.enabled`: flag itu hanya mengatur kontrol relay. Alamat yang terisi sudah cukup.
     */
    suspend fun readDeviceTime(): Outcome<PowerDeviceTime> {
        val config = readConfig()
        if (!config.configured) {
            return Outcome.Failure(
                DomainError.ProviderUnavailable("Alamat perangkat belum dikonfigurasi"),
            )
        }
        return client.time(config)
    }

    /**
     * Menulis waktu UTC yang sudah terpercaya ke RTC perangkat. Tidak memakai cache status.
     * Kegagalan tidak boleh membatalkan sinkronisasi waktu SMMS.
     */
    suspend fun writeDeviceTime(epochSeconds: Long): Outcome<Unit> {
        if (epochSeconds < TimeTrustPolicy.MIN_SANE_INSTANT.epochSecond ||
            epochSeconds > TimeTrustPolicy.MAX_SANE_INSTANT.epochSecond
        ) {
            return Outcome.Failure(
                DomainError.Validation("epochSeconds", "Waktu RTC perangkat tidak valid"),
            )
        }
        val config = readConfig()
        if (!config.configured) {
            return Outcome.Failure(
                DomainError.ProviderUnavailable("Alamat perangkat belum dikonfigurasi"),
            )
        }
        return client.setTime(config, epochSeconds)
    }

    private suspend fun readConfig(): PowerConfig = PowerConfig(
        enabled = settings.get(AppSettingKeys.POWER_ENABLED)?.toBooleanStrictOrNull() ?: false,
        deviceUrl = settings.get(AppSettingKeys.POWER_DEVICE_URL).orEmpty(),
        token = settings.get(AppSettingKeys.POWER_DEVICE_TOKEN).orEmpty(),
    )

    private fun PowerDeviceStatus.toStatus(deviceUrl: String, seenAt: Long): PowerStatus = PowerStatus(
        enabled = true,
        configured = true,
        online = true,
        relayOn = relayOn,
        deviceUrl = deviceUrl,
        deviceName = deviceName,
        firmware = firmware,
        ip = ip,
        rssiDbm = rssiDbm,
        uptimeSeconds = uptimeSeconds,
        resetReason = resetReason,
        resetReasonCode = resetReasonCode,
        bootCount = bootCount,
        brownoutCount = brownoutCount,
        temperatureC = temperatureC,
        temperatureValid = temperatureValid,
        temperatureSensorReady = temperatureSensorReady,
        temperatureSensorCount = temperatureSensorCount,
        temperatureSensor = temperatureSensor,
        temperatureAgeSeconds = temperatureAgeSeconds,
        temperatureStatus = temperatureStatus,
        temperatureWarnC = temperatureWarnC,
        temperatureCriticalC = temperatureCriticalC,
        lastSeenAt = seenAt,
        lastError = null,
    )

    private companion object {
        const val MAX_TOKEN_LENGTH = 128
    }
}
