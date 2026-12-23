package com.alhikmah.smms.data.remote

import com.alhikmah.smms.domain.DomainError
import com.alhikmah.smms.domain.Outcome
import com.alhikmah.smms.domain.power.PowerConfig
import com.alhikmah.smms.domain.power.PowerDeviceStatus
import com.alhikmah.smms.domain.power.PowerDeviceTime
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking

class Esp32PowerClientTest {
    private val config = PowerConfig(
        enabled = true,
        deviceUrl = "http://192.168.1.50",
        token = "rahasia",
    )

    @Test
    fun `status parses payload and sends token header`(): Unit = runBlocking {
        val engine = MockEngine { request ->
            assertEquals("/status", request.url.encodedPath)
            assertEquals("rahasia", request.headers["X-Auth-Token"])
            respond(
                content = """
                    {"ok":true,"device":"Sound System","firmware":"1.3.0",
                     "relay":1,"relayOn":true,"ip":"192.168.1.50",
                     "rssiDbm":-58,"uptimeSec":120,
                     "resetReason":"BROWNOUT","resetReasonCode":9,
                     "bootCount":37,"brownoutCount":2,
                     "tempSensorEnabled":true,"tempSensorReady":true,"tempSensorCount":1,
                     "tempSensorAddress":"28:FF:00:00:00:00:00:01",
                     "tempC":34.5,"tempValid":true,"tempUpdatedSec":3,
                     "tempStatus":"OK","tempWarnC":45.0,"tempCriticalC":60.0}
                """.trimIndent(),
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }

        val result = Esp32PowerClient(HttpClient(engine)).status(config)

        val value = assertIs<Outcome.Success<PowerDeviceStatus>>(result).value
        assertEquals(true, value.relayOn)
        assertEquals("Sound System", value.deviceName)
        assertEquals("1.3.0", value.firmware)
        assertEquals(-58, value.rssiDbm)
        assertEquals(120L, value.uptimeSeconds)
        assertEquals("BROWNOUT", value.resetReason)
        assertEquals(9, value.resetReasonCode)
        assertEquals(37L, value.bootCount)
        assertEquals(2L, value.brownoutCount)
        assertEquals(34.5, value.temperatureC)
        assertEquals(true, value.temperatureValid)
        assertEquals(true, value.temperatureSensorReady)
        assertEquals(1, value.temperatureSensorCount)
        assertEquals("28:FF:00:00:00:00:00:01", value.temperatureSensor)
        assertEquals(3L, value.temperatureAgeSeconds)
        assertEquals("OK", value.temperatureStatus)
        assertEquals(45.0, value.temperatureWarnC)
        assertEquals(60.0, value.temperatureCriticalC)
    }

    @Test
    fun `status without reset telemetry keeps nulls for older firmware`(): Unit = runBlocking {
        val engine = MockEngine {
            respond(
                content = """{"ok":true,"relayOn":false,"firmware":"1.0.0"}""",
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }

        val result = Esp32PowerClient(HttpClient(engine)).status(config)

        val value = assertIs<Outcome.Success<PowerDeviceStatus>>(result).value
        assertEquals(null, value.resetReason)
        assertEquals(null, value.bootCount)
        assertEquals(null, value.brownoutCount)
        assertEquals(null, value.temperatureC)
        assertEquals(null, value.temperatureSensorReady)
    }

    @Test
    fun `set relay posts to on and maps response`(): Unit = runBlocking {
        val engine = MockEngine { request ->
            assertEquals(HttpMethod.Post, request.method)
            assertEquals("/on", request.url.encodedPath)
            respond(
                content = """{"ok":true,"relayOn":true}""",
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }

        val result = Esp32PowerClient(HttpClient(engine)).setRelay(config, true)

        val value = assertIs<Outcome.Success<PowerDeviceStatus>>(result).value
        assertEquals(true, value.relayOn)
    }

    @Test
    fun `relay integer is used when relayOn is absent`(): Unit = runBlocking {
        val engine = MockEngine {
            respond(
                content = """{"ok":true,"relay":1}""",
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }

        val result = Esp32PowerClient(HttpClient(engine)).status(config)

        assertEquals(true, assertIs<Outcome.Success<PowerDeviceStatus>>(result).value.relayOn)
    }

    @Test
    fun `http error maps to provider protocol`(): Unit = runBlocking {
        val engine = MockEngine {
            respond(
                content = """{"ok":false}""",
                status = HttpStatusCode.InternalServerError,
                headers = headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }

        val result = Esp32PowerClient(HttpClient(engine)).status(config)

        val error = assertIs<DomainError.ProviderProtocol>(
            assertIs<Outcome.Failure>(result).error,
        )
        assertTrue(error.message.contains("500"))
    }

    @Test
    fun `unauthorized mentions token`(): Unit = runBlocking {
        val engine = MockEngine {
            respond(
                content = """{"ok":false,"error":"UNAUTHORIZED"}""",
                status = HttpStatusCode.Unauthorized,
                headers = headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }

        val result = Esp32PowerClient(HttpClient(engine)).status(config)

        val error = assertIs<DomainError.ProviderProtocol>(
            assertIs<Outcome.Failure>(result).error,
        )
        assertTrue(error.message.contains("401"))
        assertTrue(error.message.contains("token"))
    }

    @Test
    fun `invalid json maps to provider protocol`(): Unit = runBlocking {
        val engine = MockEngine {
            respond(
                content = "bukan json",
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "text/plain"),
            )
        }

        val result = Esp32PowerClient(HttpClient(engine)).status(config)

        assertIs<DomainError.ProviderProtocol>(assertIs<Outcome.Failure>(result).error)
    }

    @Test
    fun `missing relay state maps to provider protocol`(): Unit = runBlocking {
        val engine = MockEngine {
            respond(
                content = """{"ok":true,"device":"AMP"}""",
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }

        val result = Esp32PowerClient(HttpClient(engine)).status(config)

        assertIs<DomainError.ProviderProtocol>(assertIs<Outcome.Failure>(result).error)
    }

    @Test
    fun `connection failure maps to provider unavailable`(): Unit = runBlocking {
        val engine = MockEngine { throw IOException("connection refused") }

        val result = Esp32PowerClient(HttpClient(engine)).status(config)

        assertIs<DomainError.ProviderUnavailable>(assertIs<Outcome.Failure>(result).error)
    }

    @Test
    fun `time parses RTC payload and sends token header`(): Unit = runBlocking {
        val engine = MockEngine { request ->
            assertEquals("/time", request.url.encodedPath)
            assertEquals("rahasia", request.headers["X-Auth-Token"])
            respond(
                content = """
                    {"ok":true,"enabled":true,"ready":true,"valid":true,
                     "source":"DS3231","synced":true,"utcOffsetSeconds":28800,
                     "time":"2026-12-18T18:06:02","epoch":1766061962}
                """.trimIndent(),
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }

        val result = Esp32PowerClient(HttpClient(engine)).time(config)

        val value = assertIs<Outcome.Success<PowerDeviceTime>>(result).value
        assertEquals(1766061962L, value.epochSeconds)
        assertEquals("DS3231", value.chip)
        assertEquals(true, value.valid)
    }

    @Test
    fun `time reports an unset RTC as not valid`(): Unit = runBlocking {
        val engine = MockEngine {
            respond(
                content = """{"ok":true,"ready":true,"valid":false,"source":"DS3231","epoch":null}""",
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }

        val result = Esp32PowerClient(HttpClient(engine)).time(config)

        val value = assertIs<Outcome.Success<PowerDeviceTime>>(result).value
        assertEquals(false, value.valid)
        assertEquals(null, value.epochSeconds)
    }

    @Test
    fun `set time requests the epoch and sends token`(): Unit = runBlocking {
        val engine = MockEngine { request ->
            assertEquals("/time/set", request.url.encodedPath)
            assertEquals("1766061962", request.url.parameters["epoch"])
            assertEquals("rahasia", request.headers["X-Auth-Token"])
            respond(
                content = """{"ok":true}""",
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }

        val result = Esp32PowerClient(HttpClient(engine)).setTime(config, 1766061962L)

        assertIs<Outcome.Success<Unit>>(result)
    }

    @Test
    fun `set time maps http error to provider protocol`(): Unit = runBlocking {
        val engine = MockEngine {
            respond(
                content = """{"ok":false,"error":"RTC_NOT_READY"}""",
                status = HttpStatusCode.ServiceUnavailable,
                headers = headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }

        val result = Esp32PowerClient(HttpClient(engine)).setTime(config, 1766061962L)

        assertIs<DomainError.ProviderProtocol>(assertIs<Outcome.Failure>(result).error)
    }

    @Test
    fun `slow device maps to provider unavailable`(): Unit = runBlocking {
        val engine = MockEngine {
            delay(200)
            respond(
                content = """{"ok":true,"relayOn":false}""",
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }
        val client = Esp32PowerClient(HttpClient(engine), timeoutMillis = 20)

        val result = client.status(config)

        assertIs<DomainError.ProviderUnavailable>(assertIs<Outcome.Failure>(result).error)
    }
}
