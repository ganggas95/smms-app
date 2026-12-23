package com.alhikmah.smms.server

import com.alhikmah.smms.domain.DomainError
import com.alhikmah.smms.domain.Outcome
import com.alhikmah.smms.domain.power.PowerDeviceStatus
import com.alhikmah.smms.server.dto.AuthResponse
import io.ktor.client.HttpClient
import io.ktor.client.plugins.cookies.AcceptAllCookiesStorage
import io.ktor.client.plugins.cookies.HttpCookies
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json

class PowerRoutesTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `power endpoints require session and csrf`(): Unit = testApplication {
        val fixture = TestFixture()
        runBlocking { fixture.seedAdmin() }
        application { smmsApiModule(fixture.api) }
        val anonymous = createClient { install(HttpCookies) { storage = AcceptAllCookiesStorage() } }

        assertEquals(HttpStatusCode.Unauthorized, anonymous.get("/api/v1/power/status").status)
        assertEquals(HttpStatusCode.Unauthorized, anonymous.get("/api/v1/power/config").status)
        assertEquals(HttpStatusCode.Unauthorized, anonymous.get("/api/v1/power/automation").status)

        val client = cookieClient()
        login(client)

        val configWithoutCsrf = client.put("/api/v1/power/config") {
            contentType(ContentType.Application.Json)
            setBody("""{"enabled":false,"deviceUrl":""}""")
        }
        assertEquals(HttpStatusCode.Forbidden, configWithoutCsrf.status)

        val switchWithoutCsrf = client.post("/api/v1/power/switch") {
            contentType(ContentType.Application.Json)
            setBody("""{"on":true}""")
        }
        assertEquals(HttpStatusCode.Forbidden, switchWithoutCsrf.status)

        val status = client.get("/api/v1/power/status")
        assertEquals(HttpStatusCode.OK, status.status)
    }

    @Test
    fun `automation config updates with validation and audit`(): Unit = testApplication {
        val fixture = TestFixture()
        runBlocking { fixture.seedAdmin() }
        application { smmsApiModule(fixture.api) }
        val client = cookieClient()
        val csrf = login(client)

        val defaults = client.get("/api/v1/power/automation")
        assertEquals(HttpStatusCode.OK, defaults.status)
        assertTrue(defaults.bodyAsText().contains("\"autoOnEnabled\":false"))
        assertTrue(defaults.bodyAsText().contains("\"autoOnLeadSeconds\":60"))
        assertTrue(defaults.bodyAsText().contains("\"autoOffEnabled\":false"))

        val withoutCsrf = client.put("/api/v1/power/automation") {
            contentType(ContentType.Application.Json)
            setBody("""{"autoOnEnabled":true,"autoOnLeadSeconds":30,"autoOffEnabled":true}""")
        }
        assertEquals(HttpStatusCode.Forbidden, withoutCsrf.status)

        val updated = client.put("/api/v1/power/automation") {
            header("X-CSRF-Token", csrf)
            contentType(ContentType.Application.Json)
            setBody("""{"autoOnEnabled":true,"autoOnLeadSeconds":30,"autoOffEnabled":true}""")
        }
        assertEquals(HttpStatusCode.OK, updated.status)
        assertTrue(updated.bodyAsText().contains("\"autoOnLeadSeconds\":30"))
        assertTrue(fixture.store.audit.any { it.action == "POWER_AUTOMATION_UPDATE" })

        val invalid = client.put("/api/v1/power/automation") {
            header("X-CSRF-Token", csrf)
            contentType(ContentType.Application.Json)
            setBody("""{"autoOnEnabled":true,"autoOnLeadSeconds":3601,"autoOffEnabled":true}""")
        }
        assertEquals(HttpStatusCode.BadRequest, invalid.status)
        assertTrue(invalid.bodyAsText().contains("\"autoOnLeadSeconds\""))
    }

    @Test
    fun `status exposes esp32 reset telemetry`(): Unit = testApplication {
        val fixture = TestFixture()
        runBlocking { fixture.seedAdmin() }
        application { smmsApiModule(fixture.api) }
        val client = cookieClient()
        val csrf = login(client)
        configure(client, csrf)
        fixture.powerClient.statusResult = Outcome.Success(
            PowerDeviceStatus(
                relayOn = false,
                deviceName = "Sound System Uji",
                firmware = "1.3.0",
                resetReason = "BROWNOUT",
                resetReasonCode = 9,
                bootCount = 42,
                brownoutCount = 3,
                temperatureC = 34.5,
                temperatureValid = true,
                temperatureSensorReady = true,
                temperatureSensorCount = 1,
                temperatureSensor = "28:FF:00:00:00:00:00:01",
                temperatureAgeSeconds = 3,
                temperatureStatus = "OK",
                temperatureWarnC = 45.0,
                temperatureCriticalC = 60.0,
            ),
        )

        val status = client.get("/api/v1/power/status?refresh=1")

        assertEquals(HttpStatusCode.OK, status.status)
        val body = status.bodyAsText()
        assertTrue(body.contains("\"resetReason\":\"BROWNOUT\""))
        assertTrue(body.contains("\"bootCount\":42"))
        assertTrue(body.contains("\"brownoutCount\":3"))
        assertTrue(body.contains("\"temperatureC\":34.5"))
        assertTrue(body.contains("\"temperatureStatus\":\"OK\""))
        assertTrue(body.contains("\"temperatureSensorReady\":true"))
    }

    @Test
    fun `config defaults to unconfigured`(): Unit = testApplication {
        val fixture = TestFixture()
        runBlocking { fixture.seedAdmin() }
        application { smmsApiModule(fixture.api) }
        val client = cookieClient()
        login(client)

        val config = client.get("/api/v1/power/config")
        assertEquals(HttpStatusCode.OK, config.status)
        val configBody = config.bodyAsText()
        assertTrue(configBody.contains("\"enabled\":false"))
        assertTrue(configBody.contains("\"hasToken\":false"))

        val status = client.get("/api/v1/power/status")
        assertEquals(HttpStatusCode.OK, status.status)
        assertTrue(status.bodyAsText().contains("\"configured\":false"))
        assertTrue(fixture.powerClient.calls.isEmpty())
    }

    @Test
    fun `config rejects public url`(): Unit = testApplication {
        val fixture = TestFixture()
        runBlocking { fixture.seedAdmin() }
        application { smmsApiModule(fixture.api) }
        val client = cookieClient()
        val csrf = login(client)

        val response = client.put("/api/v1/power/config") {
            header("X-CSRF-Token", csrf)
            contentType(ContentType.Application.Json)
            setBody("""{"enabled":true,"deviceUrl":"8.8.8.8"}""")
        }

        assertEquals(HttpStatusCode.BadRequest, response.status)
        assertTrue(response.bodyAsText().contains("\"deviceUrl\""))
        assertTrue(fixture.powerClient.calls.isEmpty())
    }

    @Test
    fun `saving config enables device status`(): Unit = testApplication {
        val fixture = TestFixture()
        runBlocking { fixture.seedAdmin() }
        application { smmsApiModule(fixture.api) }
        val client = cookieClient()
        val csrf = login(client)
        configure(client, csrf)

        val status = client.get("/api/v1/power/status")

        assertEquals(HttpStatusCode.OK, status.status)
        val body = status.bodyAsText()
        assertTrue(body.contains("\"online\":true"))
        assertTrue(body.contains("\"relayOn\":false"))
        assertTrue(fixture.powerClient.calls.contains("status"))
    }

    @Test
    fun `switch records audit and returns relay state`(): Unit = testApplication {
        val fixture = TestFixture()
        runBlocking { fixture.seedAdmin() }
        application { smmsApiModule(fixture.api) }
        val client = cookieClient()
        val csrf = login(client)
        configure(client, csrf)

        val response = client.post("/api/v1/power/switch") {
            header("X-CSRF-Token", csrf)
            contentType(ContentType.Application.Json)
            setBody("""{"on":true}""")
        }

        assertEquals(HttpStatusCode.OK, response.status)
        assertTrue(response.bodyAsText().contains("\"relayOn\":true"))
        assertTrue(fixture.powerClient.calls.contains("on"))
        assertTrue(fixture.store.audit.any { it.action == "POWER_SWITCH" })
        assertTrue(fixture.store.audit.any { it.action == "POWER_CONFIG_UPDATE" })
    }

    @Test
    fun `device failure is reported without logout`(): Unit = testApplication {
        val fixture = TestFixture()
        runBlocking { fixture.seedAdmin() }
        application { smmsApiModule(fixture.api) }
        val client = cookieClient()
        val csrf = login(client)
        configure(client, csrf)
        fixture.powerClient.statusResult =
            Outcome.Failure(DomainError.ProviderUnavailable("Perangkat mati"))

        val status = client.get("/api/v1/power/status?refresh=1")
        assertEquals(HttpStatusCode.OK, status.status)
        val body = status.bodyAsText()
        assertTrue(body.contains("\"online\":false"))
        assertTrue(body.contains("Perangkat mati"))

        val switch = client.post("/api/v1/power/switch") {
            header("X-CSRF-Token", csrf)
            contentType(ContentType.Application.Json)
            setBody("""{"on":true}""")
        }
        assertEquals(HttpStatusCode.ServiceUnavailable, switch.status)

        assertEquals(HttpStatusCode.OK, client.get("/api/v1/power/config").status)
    }

    private suspend fun configure(client: HttpClient, csrf: String) {
        val response = client.put("/api/v1/power/config") {
            header("X-CSRF-Token", csrf)
            contentType(ContentType.Application.Json)
            setBody("""{"enabled":true,"deviceUrl":"192.168.1.50"}""")
        }
        assertEquals(HttpStatusCode.OK, response.status)
    }

    private fun ApplicationTestBuilder.cookieClient(): HttpClient = createClient {
        install(HttpCookies) { storage = AcceptAllCookiesStorage() }
    }

    private suspend fun login(client: HttpClient): String {
        val response = client.post("/api/v1/auth/login") {
            contentType(ContentType.Application.Json)
            setBody("""{"username":"admin","password":"password123"}""")
        }
        assertEquals(HttpStatusCode.OK, response.status)
        return json.decodeFromString<AuthResponse>(response.bodyAsText()).csrfToken
    }
}
