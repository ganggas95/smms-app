package com.alhikmah.smms.data.remote

import com.alhikmah.smms.domain.DomainError
import com.alhikmah.smms.domain.Outcome
import com.alhikmah.smms.domain.power.PowerConfig
import com.alhikmah.smms.domain.power.PowerDeviceClient
import com.alhikmah.smms.domain.power.PowerDeviceStatus
import com.alhikmah.smms.domain.power.PowerDeviceTime
import io.ktor.client.HttpClient
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json

/**
 * Klien HTTP ke firmware ESP32 (`firmware/esp32-sound-switch`).
 *
 * Semua panggilan dibatasi [timeoutMillis] agar dashboard tidak menggantung saat perangkat
 * mati. Error perangkat tidak pernah dipetakan menjadi 401 agar sesi dashboard tidak
 * dianggap kedaluwarsa.
 */
class Esp32PowerClient(
    private val client: HttpClient,
    private val json: Json = Json { ignoreUnknownKeys = true },
    private val timeoutMillis: Long = 5_000L,
) : PowerDeviceClient {

    override suspend fun status(config: PowerConfig): Outcome<PowerDeviceStatus> =
        request(config, path = "/status", on = null)

    override suspend fun setRelay(config: PowerConfig, on: Boolean): Outcome<PowerDeviceStatus> =
        request(config, path = if (on) "/on" else "/off", on = on)

    override suspend fun time(config: PowerConfig): Outcome<PowerDeviceTime> {
        if (config.deviceUrl.isBlank()) {
            return Outcome.Failure(DomainError.ProviderUnavailable("Alamat perangkat belum dikonfigurasi"))
        }
        return try {
            withTimeout(timeoutMillis) {
                val response = client.get(config.deviceUrl + "/time") { applyToken(config) }
                handleTimeResponse(response)
            }
        } catch (error: TimeoutCancellationException) {
            Outcome.Failure(DomainError.ProviderUnavailable(OFFLINE_MESSAGE, error))
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Outcome.Failure(DomainError.ProviderUnavailable(OFFLINE_MESSAGE, error))
        }
    }

    override suspend fun setTime(config: PowerConfig, epochSeconds: Long): Outcome<Unit> {
        if (config.deviceUrl.isBlank()) {
            return Outcome.Failure(DomainError.ProviderUnavailable("Alamat perangkat belum dikonfigurasi"))
        }
        if (epochSeconds <= 0L) {
            return Outcome.Failure(DomainError.Validation("epochSeconds", "Waktu tidak valid"))
        }
        return try {
            withTimeout(timeoutMillis) {
                val response = client.get(config.deviceUrl + "/time/set?epoch=" + epochSeconds) {
                    applyToken(config)
                }
                handleSetTimeResponse(response)
            }
        } catch (error: TimeoutCancellationException) {
            Outcome.Failure(DomainError.ProviderUnavailable(OFFLINE_MESSAGE, error))
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Outcome.Failure(DomainError.ProviderUnavailable(OFFLINE_MESSAGE, error))
        }
    }

    private suspend fun handleTimeResponse(response: HttpResponse): Outcome<PowerDeviceTime> {
        if (!response.status.isSuccess()) {
            return Outcome.Failure(protocolError(response.status))
        }
        val payload = try {
            json.decodeFromString<TimePayload>(response.bodyAsText())
        } catch (_: Exception) {
            return Outcome.Failure(
                DomainError.ProviderProtocol("Respons waktu perangkat tidak dapat dibaca"),
            )
        }
        if (payload.ok == false) {
            return Outcome.Failure(DomainError.ProviderProtocol("Perangkat menolak permintaan waktu"))
        }
        return Outcome.Success(
            PowerDeviceTime(
                epochSeconds = payload.epoch,
                chip = payload.source,
                valid = payload.valid == true && payload.ready == true,
            ),
        )
    }

    private suspend fun handleSetTimeResponse(response: HttpResponse): Outcome<Unit> {
        if (!response.status.isSuccess()) {
            return Outcome.Failure(protocolError(response.status))
        }
        val payload = try {
            json.decodeFromString<OkPayload>(response.bodyAsText())
        } catch (_: Exception) {
            return Outcome.Failure(
                DomainError.ProviderProtocol("Respons set waktu perangkat tidak dapat dibaca"),
            )
        }
        if (payload.ok == false) {
            return Outcome.Failure(DomainError.ProviderProtocol("Perangkat menolak set waktu"))
        }
        return Outcome.Success(Unit)
    }

    private suspend fun request(
        config: PowerConfig,
        path: String,
        on: Boolean?,
    ): Outcome<PowerDeviceStatus> {
        if (config.deviceUrl.isBlank()) {
            return Outcome.Failure(DomainError.ProviderUnavailable("Alamat perangkat belum dikonfigurasi"))
        }
        return try {
            withTimeout(timeoutMillis) {
                val response = if (on == null) {
                    client.get(config.deviceUrl + path) { applyToken(config) }
                } else {
                    client.post(config.deviceUrl + path) { applyToken(config) }
                }
                handleResponse(response)
            }
        } catch (error: TimeoutCancellationException) {
            Outcome.Failure(DomainError.ProviderUnavailable(OFFLINE_MESSAGE, error))
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Outcome.Failure(DomainError.ProviderUnavailable(OFFLINE_MESSAGE, error))
        }
    }

    private suspend fun handleResponse(response: HttpResponse): Outcome<PowerDeviceStatus> {
        if (!response.status.isSuccess()) {
            return Outcome.Failure(protocolError(response.status))
        }
        val payload = try {
            json.decodeFromString<StatusPayload>(response.bodyAsText())
        } catch (_: Exception) {
            return Outcome.Failure(
                DomainError.ProviderProtocol("Respons perangkat tidak dapat dibaca"),
            )
        }
        if (payload.ok == false) {
            return Outcome.Failure(DomainError.ProviderProtocol("Perangkat menolak permintaan"))
        }
        val relayOn = payload.relayOn
            ?: payload.relay?.let { it != 0 }
            ?: return Outcome.Failure(
                DomainError.ProviderProtocol("Status relay tidak ada pada respons perangkat"),
            )
        return Outcome.Success(
            PowerDeviceStatus(
                relayOn = relayOn,
                deviceName = payload.device,
                firmware = payload.firmware,
                ip = payload.ip,
                rssiDbm = payload.rssiDbm,
                uptimeSeconds = payload.uptimeSec,
                resetReason = payload.resetReason,
                resetReasonCode = payload.resetReasonCode,
                bootCount = payload.bootCount,
                brownoutCount = payload.brownoutCount,
                temperatureC = payload.tempC,
                temperatureValid = payload.tempValid,
                temperatureSensorReady = payload.tempSensorReady,
                temperatureSensorCount = payload.tempSensorCount,
                temperatureSensor = payload.tempSensorAddress,
                temperatureAgeSeconds = payload.tempUpdatedSec,
                temperatureStatus = payload.tempStatus,
                temperatureWarnC = payload.tempWarnC,
                temperatureCriticalC = payload.tempCriticalC,
            ),
        )
    }

    private fun protocolError(status: HttpStatusCode): DomainError {
        val hint = when (status) {
            HttpStatusCode.Unauthorized, HttpStatusCode.Forbidden ->
                " Periksa token perangkat di dashboard."
            else -> ""
        }
        return DomainError.ProviderProtocol(
            "Perangkat menolak permintaan (HTTP ${status.value}).$hint",
        )
    }

    private fun HttpRequestBuilder.applyToken(config: PowerConfig) {
        if (config.token.isNotBlank()) {
            header("X-Auth-Token", config.token)
        }
    }

    @Serializable
    private data class StatusPayload(
        val ok: Boolean? = null,
        val device: String? = null,
        val firmware: String? = null,
        val relay: Int? = null,
        val relayOn: Boolean? = null,
        val ip: String? = null,
        val rssiDbm: Int? = null,
        val uptimeSec: Long? = null,
        val resetReason: String? = null,
        val resetReasonCode: Int? = null,
        val bootCount: Long? = null,
        val brownoutCount: Long? = null,
        val tempSensorEnabled: Boolean? = null,
        val tempSensorReady: Boolean? = null,
        val tempSensorCount: Int? = null,
        val tempSensorAddress: String? = null,
        val tempC: Double? = null,
        val tempValid: Boolean? = null,
        val tempUpdatedSec: Long? = null,
        val tempStatus: String? = null,
        val tempWarnC: Double? = null,
        val tempCriticalC: Double? = null,
    )

    @Serializable
    private data class TimePayload(
        val ok: Boolean? = null,
        val ready: Boolean? = null,
        val valid: Boolean? = null,
        val source: String? = null,
        val epoch: Long? = null,
    )

    @Serializable
    private data class OkPayload(
        val ok: Boolean? = null,
    )

    private companion object {
        const val OFFLINE_MESSAGE =
            "Perangkat ESP32 tidak merespons. Periksa alamat IP, daya, dan jaringan."
    }
}
