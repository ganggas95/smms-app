package com.alhikmah.smms.data.remote

import com.alhikmah.smms.domain.DomainError
import com.alhikmah.smms.domain.Outcome
import com.alhikmah.smms.domain.power.PowerConfig
import com.alhikmah.smms.domain.power.PowerDeviceStatus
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
                    {"ok":true,"device":"Sound System","firmware":"1.0.0",
                     "relay":1,"relayOn":true,"ip":"192.168.1.50",
                     "rssiDbm":-58,"uptimeSec":120}
                """.trimIndent(),
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }

        val result = Esp32PowerClient(HttpClient(engine)).status(config)

        val value = assertIs<Outcome.Success<PowerDeviceStatus>>(result).value
        assertEquals(true, value.relayOn)
        assertEquals("Sound System", value.deviceName)
        assertEquals("1.0.0", value.firmware)
        assertEquals(-58, value.rssiDbm)
        assertEquals(120L, value.uptimeSeconds)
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
