package com.alhikmah.smms.domain.power

/** Konfigurasi satu perangkat ESP32 yang mengendalikan daya sound system. */
data class PowerConfig(
    val enabled: Boolean = false,
    val deviceUrl: String = "",
    val token: String = "",
) {
    val configured: Boolean get() = deviceUrl.isNotBlank()
}

/** Status yang dilaporkan firmware lewat `GET /status`. */
data class PowerDeviceStatus(
    val relayOn: Boolean,
    val deviceName: String? = null,
    val firmware: String? = null,
    val ip: String? = null,
    val rssiDbm: Int? = null,
    val uptimeSeconds: Long? = null,
)

/** Gabungan konfigurasi + status terakhir untuk dashboard. */
data class PowerStatus(
    val enabled: Boolean,
    val configured: Boolean,
    val online: Boolean,
    val relayOn: Boolean? = null,
    val deviceUrl: String? = null,
    val deviceName: String? = null,
    val firmware: String? = null,
    val ip: String? = null,
    val rssiDbm: Int? = null,
    val uptimeSeconds: Long? = null,
    val lastSeenAt: Long? = null,
    val lastError: String? = null,
)

/**
 * Perubahan konfigurasi dari dashboard. `token = null` mempertahankan token yang ada;
 * string kosong menghapus token.
 */
data class PowerConfigUpdate(
    val enabled: Boolean,
    val deviceUrl: String,
    val token: String? = null,
)
