package com.alhikmah.smms.domain.power

import com.alhikmah.smms.domain.Outcome

/** Kontrak klien HTTP ke firmware ESP32. */
interface PowerDeviceClient {
    suspend fun status(config: PowerConfig): Outcome<PowerDeviceStatus>

    suspend fun setRelay(config: PowerConfig, on: Boolean): Outcome<PowerDeviceStatus>
}
