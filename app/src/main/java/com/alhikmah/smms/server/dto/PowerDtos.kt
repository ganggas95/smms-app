package com.alhikmah.smms.server.dto

import com.alhikmah.smms.domain.power.PowerAutomationConfig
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
data class PowerAutomationConfigDto(
    val autoOnEnabled: Boolean = false,
    val autoOnLeadSeconds: Int = PowerAutomationConfig.DEFAULT_AUTO_ON_LEAD_SECONDS,
    val autoOffEnabled: Boolean = false,
)

@Serializable
data class PowerSwitchRequest(val on: Boolean)

fun PowerAutomationConfig.toDto(): PowerAutomationConfigDto = PowerAutomationConfigDto(
    autoOnEnabled = autoOnEnabled,
    autoOnLeadSeconds = autoOnLeadSeconds,
    autoOffEnabled = autoOffEnabled,
)

fun PowerAutomationConfigDto.toDomain(): PowerAutomationConfig = PowerAutomationConfig(
    autoOnEnabled = autoOnEnabled,
    autoOnLeadSeconds = autoOnLeadSeconds,
    autoOffEnabled = autoOffEnabled,
)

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
    lastSeenAt = lastSeenAt,
    lastError = lastError,
)

fun PowerConfig.toDto(): PowerConfigDto = PowerConfigDto(
    enabled = enabled,
    deviceUrl = deviceUrl,
    hasToken = token.isNotBlank(),
)
