package com.alhikmah.smms.domain.power

import com.alhikmah.smms.domain.Outcome

/** Kontrak klien HTTP ke firmware ESP32. */
interface PowerDeviceClient {
    suspend fun status(config: PowerConfig): Outcome<PowerDeviceStatus>

    suspend fun setRelay(config: PowerConfig, on: Boolean): Outcome<PowerDeviceStatus>

    /** Waktu dari RTC perangkat. Konfigurasi boleh berstatus nonaktif; URL tetap dipakai. */
    suspend fun time(config: PowerConfig): Outcome<PowerDeviceTime>

    /** Menulis waktu UTC ke RTC perangkat lewat `GET /time/set?epoch=...`. */
    suspend fun setTime(config: PowerConfig, epochSeconds: Long): Outcome<Unit>
}
