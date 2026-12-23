package com.alhikmah.smms.platform.time

import com.alhikmah.smms.domain.Outcome
import com.alhikmah.smms.domain.power.PowerSwitchService
import com.alhikmah.smms.domain.time.TimeSourceKind
import com.alhikmah.smms.domain.time.TimeTrustPolicy
import java.time.Instant

/**
 * Sumber waktu lokal dari RTC ESP32 (`GET /time`).
 *
 * Perangkat memakai konfigurasi yang sama dengan kontrol daya sound system. Flag
 * `power.enabled` hanya mengatur relay; selama alamat perangkat terisi, RTC boleh dibaca.
 * Sampel ditolak bila RTC tidak valid, epoch kosong, atau berada di luar rentang wajar.
 */
class Esp32RtcTimeSource(
    private val power: PowerSwitchService,
    private val wallMillis: () -> Long = { System.currentTimeMillis() },
    private val monotonicMillis: () -> Long = { System.nanoTime() / 1_000_000L },
) : TimeSource {
    override suspend fun fetch(): TimeSample? {
        val config = power.config()
        if (!config.configured) return null

        val startedMono = monotonicMillis()
        val time = when (val outcome = power.readDeviceTime()) {
            is Outcome.Success -> outcome.value
            is Outcome.Failure -> return null
        }
        val receivedMono = monotonicMillis()
        val receivedWall = wallMillis()

        if (!time.valid) return null
        val epochSeconds = time.epochSeconds ?: return null
        if (epochSeconds < TimeTrustPolicy.MIN_SANE_INSTANT.epochSecond ||
            epochSeconds > TimeTrustPolicy.MAX_SANE_INSTANT.epochSecond
        ) {
            return null
        }

        val roundTripMillis = (receivedMono - startedMono).coerceAtLeast(0L)
        val instant = Instant.ofEpochSecond(epochSeconds).plusMillis(roundTripMillis / 2L)
        if (!TimeTrustPolicy.isSane(instant)) return null

        val host = config.deviceUrl.removePrefix("http://").removeSuffix("/")
        val detail = buildString {
            append("ESP32 RTC")
            time.chip?.takeIf { it.isNotBlank() }?.let { append(" (").append(it).append(")") }
            if (host.isNotBlank()) append(" @ ").append(host)
        }

        return TimeSample(
            instant = instant,
            monotonicMillis = receivedMono,
            source = TimeSourceKind.ESP32_RTC,
            sourceDetail = detail,
            offsetMillis = instant.toEpochMilli() - receivedWall,
        )
    }
}
