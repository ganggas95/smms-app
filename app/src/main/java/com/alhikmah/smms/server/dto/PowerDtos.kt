package com.alhikmah.smms.server.dto

import com.alhikmah.smms.domain.power.PowerConfig
import com.alhikmah.smms.domain.power.PowerStatus
import kotlinx.serialization.Serializable

@Serializable
data class PowerStatusDto(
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

@Serializable
data class PowerConfigDto(
    val enabled: Boolean,
    val deviceUrl: String,
    val hasToken: Boolean,
)

@Serializable
data class PowerConfigRequest(
    val enabled: Boolean,
    val deviceUrl: String,
    /** `null` mempertahankan token yang ada; string kosong menghapus token. */
    val token: String? = null,
)

@Serializable
data class PowerSwitchRequest(val on: Boolean)

fun PowerStatus.toDto(): PowerStatusDto = PowerStatusDto(
    enabled = enabled,
    configured = configured,
    online = online,
    relayOn = relayOn,
    deviceUrl = deviceUrl,
    deviceName = deviceName,
    firmware = firmware,
    ip = ip,
    rssiDbm = rssiDbm,
    uptimeSeconds = uptimeSeconds,
    lastSeenAt = lastSeenAt,
    lastError = lastError,
)

fun PowerConfig.toDto(): PowerConfigDto = PowerConfigDto(
    enabled = enabled,
    deviceUrl = deviceUrl,
    hasToken = token.isNotBlank(),
)
