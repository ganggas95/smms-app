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
    val resetReason: String? = null,
    val resetReasonCode: Int? = null,
    val bootCount: Long? = null,
    val brownoutCount: Long? = null,
    val temperatureC: Double? = null,
    val temperatureValid: Boolean? = null,
    val temperatureSensorReady: Boolean? = null,
    val temperatureSensorCount: Int? = null,
    val temperatureSensor: String? = null,
    val temperatureAgeSeconds: Long? = null,
    val temperatureStatus: String? = null,
    val temperatureWarnC: Double? = null,
    val temperatureCriticalC: Double? = null,
)

/** Waktu yang dibaca dari RTC ESP32 lewat `GET /time`. */
data class PowerDeviceTime(
    val epochSeconds: Long? = null,
    val chip: String? = null,
    val valid: Boolean = false,
)

/**
 * Otomatisasi relay dari jadwal audio dan jendela shalat.
 *
 * [autoOnLeadSeconds] dihitung sebelum audio pertama untuk shalat tersebut mulai. Relay dinyalakan
 * paling lambat sedetik setelah titik itu selama jadwal masih valid. [autoOffEnabled] mematikan
 * relay setelah jendela shalat selesai, tetapi hanya bila tidak ada audio yang sedang diputar.
 */
data class PowerAutomationConfig(
    val autoOnEnabled: Boolean = false,
    val autoOnLeadSeconds: Int = DEFAULT_AUTO_ON_LEAD_SECONDS,
    val autoOffEnabled: Boolean = false,
) {
    companion object {
        const val MIN_AUTO_ON_LEAD_SECONDS = 0
        const val MAX_AUTO_ON_LEAD_SECONDS = 3600
        const val DEFAULT_AUTO_ON_LEAD_SECONDS = 60
    }
}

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
    val resetReason: String? = null,
    val resetReasonCode: Int? = null,
    val bootCount: Long? = null,
    val brownoutCount: Long? = null,
    val temperatureC: Double? = null,
    val temperatureValid: Boolean? = null,
    val temperatureSensorReady: Boolean? = null,
    val temperatureSensorCount: Int? = null,
    val temperatureSensor: String? = null,
    val temperatureAgeSeconds: Long? = null,
    val temperatureStatus: String? = null,
    val temperatureWarnC: Double? = null,
    val temperatureCriticalC: Double? = null,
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
