package com.alhikmah.smms.server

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

class DisplayCountdownWordingRoutesTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `wording defaults and custom copy can be saved and reloaded`() = testApplication {
        val fixture = TestFixture()
        runBlocking { fixture.seedAdmin() }
        application { smmsApiModule(fixture.api) }
        val client = cookieClient()
        val csrf = login(client)

        val default = client.get("/api/v1/display/countdown-wording")
        assertEquals(HttpStatusCode.OK, default.status)
        assertTrue(default.bodyAsText().contains("\"preAzan\""))
        assertTrue(default.bodyAsText().contains("\"azan\""))
        assertTrue(default.bodyAsText().contains("\"iqamah\""))
        assertTrue(default.bodyAsText().contains("\"recovery\""))
        assertTrue(default.bodyAsText().contains("\"fridayKhutbah\""))
        assertTrue(default.bodyAsText().contains("\"fridayShalat\""))
        assertTrue(default.bodyAsText().contains("Menjelang"))
        assertTrue(default.bodyAsText().contains("\"silentIcons\":true"))

        val updated = client.put("/api/v1/display/countdown-wording") {
            header("X-CSRF-Token", csrf)
            contentType(ContentType.Application.Json)
            setBody(
                """
                {
                  "preAzan": {
                    "title": "Menjelang {shalat}",
                    "body": "Pesan azan",
                    "source": "HR. Bukhari",
                    "silentIcons": true
                  },
                  "azan": {
                    "title": "Azan {shalat}",
                    "body": "Pesan azan waktu",
                    "source": "",
                    "silentIcons": false
                  },
                  "preIqamah": {
                    "title": "Menjelang Iqamah",
                    "body": "Pesan iqamah",
                    "source": "",
                    "silentIcons": true
                  },
                  "iqamah": {
                    "title": "Waktu Iqamah {shalat}",
                    "body": "Pesan iqamah waktu",
                    "source": "",
                    "silentIcons": true
                  },
                  "recovery": {
                    "title": "Shalat {shalat} Berjamaah",
                    "body": "Pesan shalat",
                    "source": "",
                    "silentIcons": true
                  },
                  "fridayKhutbah": {
                    "title": "Khutbah Jumat",
                    "body": "Pesan khutbah",
                    "source": "",
                    "silentIcons": true
                  },
                  "fridayShalat": {
                    "title": "Shalat Jumat",
                    "body": "Pesan shalat Jumat",
                    "source": "",
                    "silentIcons": true
                  }
                }
                """.trimIndent(),
            )
        }
        assertEquals(HttpStatusCode.OK, updated.status)
        assertTrue(updated.bodyAsText().contains("Pesan azan"))
        assertTrue(updated.bodyAsText().contains("Pesan azan waktu"))
        assertTrue(updated.bodyAsText().contains("Pesan iqamah"))
        assertTrue(updated.bodyAsText().contains("Pesan iqamah waktu"))
        assertTrue(updated.bodyAsText().contains("Pesan shalat"))
        assertTrue(updated.bodyAsText().contains("Pesan khutbah"))
        assertTrue(updated.bodyAsText().contains("Pesan shalat Jumat"))

        val reloaded = client.get("/api/v1/display/countdown-wording")
        assertEquals(HttpStatusCode.OK, reloaded.status)
        assertTrue(reloaded.bodyAsText().contains("Menjelang {shalat}"))
        assertTrue(reloaded.bodyAsText().contains("HR. Bukhari"))
        assertTrue(fixture.store.audit.any { it.action == "DISPLAY_COUNTDOWN_WORDING_UPDATE" })
    }

    @Test
    fun `overlong title is rejected`() = testApplication {
        val fixture = TestFixture()
        runBlocking { fixture.seedAdmin() }
        application { smmsApiModule(fixture.api) }
        val client = cookieClient()
        val csrf = login(client)
        val longTitle = "x".repeat(81)

        val response = client.put("/api/v1/display/countdown-wording") {
            header("X-CSRF-Token", csrf)
            contentType(ContentType.Application.Json)
            setBody("""{"preAzan":{"title":"$longTitle"}}""")
        }

        assertEquals(HttpStatusCode.BadRequest, response.status)
        assertTrue(response.bodyAsText().contains("preAzan.title"))
    }

    @Test
    fun `overlong title in a new focus state is rejected`() = testApplication {
        val fixture = TestFixture()
        runBlocking { fixture.seedAdmin() }
        application { smmsApiModule(fixture.api) }
        val client = cookieClient()
        val csrf = login(client)
        val longTitle = "x".repeat(81)

        val response = client.put("/api/v1/display/countdown-wording") {
            header("X-CSRF-Token", csrf)
            contentType(ContentType.Application.Json)
            setBody("""{"fridayKhutbah":{"title":"$longTitle"}}""")
        }

        assertEquals(HttpStatusCode.BadRequest, response.status)
        assertTrue(response.bodyAsText().contains("fridayKhutbah.title"))
    }

    @Test
    fun `wording endpoints require auth and csrf`() = testApplication {
        val fixture = TestFixture()
        runBlocking { fixture.seedAdmin() }
        application { smmsApiModule(fixture.api) }

        val unauthClient = cookieClient()
        val unauth = unauthClient.get("/api/v1/display/countdown-wording")
        assertEquals(HttpStatusCode.Unauthorized, unauth.status)

        login(unauthClient)
        val missingCsrf = unauthClient.put("/api/v1/display/countdown-wording") {
            contentType(ContentType.Application.Json)
            setBody("""{"preAzan":{"title":"A"}}""")
        }
        assertEquals(HttpStatusCode.Forbidden, missingCsrf.status)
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
