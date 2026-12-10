package com.alhikmah.smms.server

import com.alhikmah.smms.server.dto.AuthResponse
import io.ktor.client.HttpClient
import io.ktor.client.plugins.cookies.AcceptAllCookiesStorage
import io.ktor.client.plugins.cookies.HttpCookies
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.put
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

class DisplayThemeRoutesTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `theme defaults to AL_HIKMAH and can be updated`() = testApplication {
        val fixture = TestFixture()
        runBlocking { fixture.seedAdmin() }
        application { smmsApiModule(fixture.api) }
        val client = cookieClient()
        val csrf = login(client)

        val defaultRes = client.get("/api/v1/display/theme")
        assertEquals(HttpStatusCode.OK, defaultRes.status)
        assertTrue(defaultRes.bodyAsText().contains("\"themeId\":\"AL_HIKMAH\""))

        val updated = client.put("/api/v1/display/theme") {
            header("X-CSRF-Token", csrf)
            contentType(ContentType.Application.Json)
            setBody("""{"themeId":"ZAMRUD_NABAWI"}""")
        }
        assertEquals(HttpStatusCode.OK, updated.status)
        assertTrue(updated.bodyAsText().contains("\"themeId\":\"ZAMRUD_NABAWI\""))

        val reloaded = client.get("/api/v1/display/theme")
        assertEquals(HttpStatusCode.OK, reloaded.status)
        assertTrue(reloaded.bodyAsText().contains("\"themeId\":\"ZAMRUD_NABAWI\""))

        val sinematik = client.put("/api/v1/display/theme") {
            header("X-CSRF-Token", csrf)
            contentType(ContentType.Application.Json)
            setBody("""{"themeId":"SINEMATIK"}""")
        }
        assertEquals(HttpStatusCode.OK, sinematik.status)
        assertTrue(sinematik.bodyAsText().contains("\"themeId\":\"SINEMATIK\""))

        val reloadedSinematik = client.get("/api/v1/display/theme")
        assertEquals(HttpStatusCode.OK, reloadedSinematik.status)
        assertTrue(reloadedSinematik.bodyAsText().contains("\"themeId\":\"SINEMATIK\""))

        assertTrue(fixture.store.audit.any { it.action == "DISPLAY_THEME_UPDATE" })
    }

    @Test
    fun `invalid themeId is rejected and auth is required`() = testApplication {
        val fixture = TestFixture()
        runBlocking { fixture.seedAdmin() }
        application { smmsApiModule(fixture.api) }

        val unauthClient = cookieClient()
        val unauth = unauthClient.get("/api/v1/display/theme")
        assertEquals(HttpStatusCode.Unauthorized, unauth.status)

        val csrf = login(unauthClient)
        val badTheme = unauthClient.put("/api/v1/display/theme") {
            header("X-CSRF-Token", csrf)
            contentType(ContentType.Application.Json)
            setBody("""{"themeId":"NOT_A_THEME"}""")
        }
        assertEquals(HttpStatusCode.BadRequest, badTheme.status)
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
