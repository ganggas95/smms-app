package com.alhikmah.smms.data.remote

import com.alhikmah.smms.domain.DomainError
import com.alhikmah.smms.domain.Outcome
import com.alhikmah.smms.domain.power.PowerConfig
import com.alhikmah.smms.domain.power.PowerDeviceClient
import com.alhikmah.smms.domain.power.PowerDeviceStatus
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
    )

    private companion object {
        const val OFFLINE_MESSAGE =
            "Perangkat ESP32 tidak merespons. Periksa alamat IP, daya, dan jaringan."
    }
}
