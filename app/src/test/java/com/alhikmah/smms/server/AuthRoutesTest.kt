package com.alhikmah.smms.server

import io.ktor.client.HttpClient
import io.ktor.client.plugins.cookies.AcceptAllCookiesStorage
import io.ktor.client.plugins.cookies.HttpCookies
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.patch
import io.ktor.client.request.post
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

class AuthRoutesTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `login with valid credentials issues a session`() = testApplication {
        val fixture = TestFixture()
        runBlocking { fixture.seedAdmin() }
        application { smmsApiModule(fixture.api) }
        val client = cookieClient()

        val response = client.post("/api/v1/auth/login") {
            contentType(ContentType.Application.Json)
            setBody("""{"username":"admin","password":"password123"}""")
        }

        assertEquals(HttpStatusCode.OK, response.status)
        val body = response.bodyAsText()
        assertTrue(body.contains("\"csrfToken\""), body)
        assertTrue(response.headers.getAll("Set-Cookie").orEmpty().any { it.contains("smms_session") })

        val session = client.get("/api/v1/auth/session")
        assertEquals(HttpStatusCode.OK, session.status)
        assertTrue(session.bodyAsText().contains("\"username\":\"admin\""))
    }

    @Test
    fun `wrong password is rejected`() = testApplication {
        val fixture = TestFixture()
        runBlocking { fixture.seedAdmin() }
        application { smmsApiModule(fixture.api) }

        val response = cookieClient().post("/api/v1/auth/login") {
            contentType(ContentType.Application.Json)
            setBody("""{"username":"admin","password":"salah"}""")
        }

        assertEquals(HttpStatusCode.Unauthorized, response.status)
        assertTrue(response.bodyAsText().contains("UNAUTHORIZED"))
    }

    @Test
    fun `five failed logins trigger rate limiting`() = testApplication {
        val fixture = TestFixture()
        runBlocking { fixture.seedAdmin() }
        application { smmsApiModule(fixture.api) }
        val client = cookieClient()

        repeat(5) {
            val response = client.post("/api/v1/auth/login") {
                contentType(ContentType.Application.Json)
                setBody("""{"username":"admin","password":"salah"}""")
            }
            assertEquals(HttpStatusCode.Unauthorized, response.status)
        }

        val blocked = client.post("/api/v1/auth/login") {
            contentType(ContentType.Application.Json)
            setBody("""{"username":"admin","password":"salah"}""")
        }

        assertEquals(HttpStatusCode.TooManyRequests, blocked.status)
        assertTrue(blocked.headers["Retry-After"] != null)
    }

    @Test
    fun `setup requires the TV pin and creates the first admin`() = testApplication {
        val fixture = TestFixture()
        runBlocking { fixture.setupPin.initialize() }
        val pin = fixture.setupPin.pin.value!!
        application { smmsApiModule(fixture.api) }
        val client = cookieClient()

        val response = client.post("/api/v1/setup") {
            contentType(ContentType.Application.Json)
            setBody("""{"pin":"$pin","username":"takmir","password":"password123"}""")
        }

        assertEquals(HttpStatusCode.Created, response.status)
        val status = client.get("/api/v1/setup/status")
        assertTrue(status.bodyAsText().contains("\"initialized\":true"))
        val session = client.get("/api/v1/auth/session")
        assertEquals(HttpStatusCode.OK, session.status)
        assertTrue(session.bodyAsText().contains("\"username\":\"takmir\""))
    }

    @Test
    fun `wrong setup pin is rejected`() = testApplication {
        val fixture = TestFixture()
        runBlocking { fixture.setupPin.initialize() }
        application { smmsApiModule(fixture.api) }

        val response = cookieClient().post("/api/v1/setup") {
            contentType(ContentType.Application.Json)
            setBody("""{"pin":"000000","username":"takmir","password":"password123"}""")
        }

        assertEquals(HttpStatusCode.Unauthorized, response.status)
    }

    @Test
    fun `setup is not available after an admin exists`() = testApplication {
        val fixture = TestFixture()
        runBlocking { fixture.seedAdmin() }
        application { smmsApiModule(fixture.api) }

        val response = cookieClient().post("/api/v1/setup") {
            contentType(ContentType.Application.Json)
            setBody("""{"pin":"123456","username":"takmir","password":"password123"}""")
        }

        assertEquals(HttpStatusCode.Conflict, response.status)
    }

    @Test
    fun `mutation without csrf header is rejected`() = testApplication {
        val fixture = TestFixture()
        runBlocking { fixture.seedAdmin() }
        application { smmsApiModule(fixture.api) }
        val client = cookieClient()
        val csrf = login(client)

        val withoutCsrf = client.patch("/api/v1/mosque/profile") {
            contentType(ContentType.Application.Json)
            setBody(mosqueBody("Masjid Tanpa CSRF"))
        }
        assertEquals(HttpStatusCode.Forbidden, withoutCsrf.status)

        val withCsrf = client.patch("/api/v1/mosque/profile") {
            header("X-CSRF-Token", csrf)
            contentType(ContentType.Application.Json)
            setBody(mosqueBody("Masjid Dengan CSRF"))
        }
        assertEquals(HttpStatusCode.OK, withCsrf.status)
        assertTrue(withCsrf.bodyAsText().contains("Masjid Dengan CSRF"))
    }

    @Test
    fun `logout invalidates the session`() = testApplication {
        val fixture = TestFixture()
        runBlocking { fixture.seedAdmin() }
        application { smmsApiModule(fixture.api) }
        val client = cookieClient()
        val csrf = login(client)

        val logout = client.post("/api/v1/auth/logout") {
            header("X-CSRF-Token", csrf)
        }
        assertEquals(HttpStatusCode.NoContent, logout.status)

        val session = client.get("/api/v1/auth/session")
        assertEquals(HttpStatusCode.Unauthorized, session.status)
    }

    @Test
    fun `audit log records login and mutations`() = testApplication {
        val fixture = TestFixture()
        runBlocking { fixture.seedAdmin() }
        application { smmsApiModule(fixture.api) }
        val client = cookieClient()
        val csrf = login(client)

        client.patch("/api/v1/mosque/profile") {
            header("X-CSRF-Token", csrf)
            contentType(ContentType.Application.Json)
            setBody(mosqueBody("Masjid Audit"))
        }

        val audit = client.get("/api/v1/audit-logs")
        assertEquals(HttpStatusCode.OK, audit.status)
        val body = audit.bodyAsText()
        assertTrue(body.contains("LOGIN_SUCCESS"), body)
        assertTrue(body.contains("MOSQUE_UPDATE"), body)
    }


    @Test
    fun `expired session is rejected`() = testApplication {
        val fixture = TestFixture()
        runBlocking { fixture.seedAdmin() }
        application { smmsApiModule(fixture.api) }
        val client = cookieClient()
        login(client)

        fixture.clock.advanceMillis(13 * 60 * 60 * 1000L)

        val session = client.get("/api/v1/auth/session")
        assertEquals(HttpStatusCode.Unauthorized, session.status)
    }

    @Test
    fun `idle session is rejected after four hours`() = testApplication {
        val fixture = TestFixture()
        runBlocking { fixture.seedAdmin() }
        application { smmsApiModule(fixture.api) }
        val client = cookieClient()
        login(client)

        fixture.clock.advanceMillis(5 * 60 * 60 * 1000L)

        val session = client.get("/api/v1/auth/session")
        assertEquals(HttpStatusCode.Unauthorized, session.status)
    }

    @Test
    fun `password change invalidates all sessions`() = testApplication {
        val fixture = TestFixture()
        runBlocking { fixture.seedAdmin() }
        application { smmsApiModule(fixture.api) }
        val client = cookieClient()
        val csrf = login(client)

        val change = client.post("/api/v1/auth/password") {
            header("X-CSRF-Token", csrf)
            contentType(ContentType.Application.Json)
            setBody("""{"currentPassword":"password123","newPassword":"password456"}""")
        }
        assertEquals(HttpStatusCode.NoContent, change.status)

        val session = client.get("/api/v1/auth/session")
        assertEquals(HttpStatusCode.Unauthorized, session.status)

        val oldLogin = client.post("/api/v1/auth/login") {
            contentType(ContentType.Application.Json)
            setBody("""{"username":"admin","password":"password123"}""")
        }
        assertEquals(HttpStatusCode.Unauthorized, oldLogin.status)

        val newLogin = client.post("/api/v1/auth/login") {
            contentType(ContentType.Application.Json)
            setBody("""{"username":"admin","password":"password456"}""")
        }
        assertEquals(HttpStatusCode.OK, newLogin.status)
    }

    private suspend fun login(client: HttpClient): String {
        val response = client.post("/api/v1/auth/login") {
            contentType(ContentType.Application.Json)
            setBody("""{"username":"admin","password":"password123"}""")
        }
        assertEquals(HttpStatusCode.OK, response.status)
        val auth = json.decodeFromString<com.alhikmah.smms.server.dto.AuthResponse>(response.bodyAsText())
        return auth.csrfToken
    }

    private fun ApplicationTestBuilder.cookieClient(): HttpClient = createClient {
        install(HttpCookies) {
            storage = AcceptAllCookiesStorage()
        }
    }

    private fun mosqueBody(name: String): String =
        """{"name":"$name","timezone":"Asia/Makassar"}"""
}
