package com.alhikmah.smms.server

import com.alhikmah.smms.server.dto.AuthResponse
import io.ktor.client.HttpClient
import io.ktor.client.plugins.cookies.AcceptAllCookiesStorage
import io.ktor.client.plugins.cookies.HttpCookies
import io.ktor.client.request.forms.MultiPartFormDataContent
import io.ktor.client.request.forms.formData
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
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

class DisplayBackgroundRoutesTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `background defaults require auth and can be updated`() = testApplication {
        val fixture = TestFixture()
        runBlocking { fixture.seedAdmin() }
        application { smmsApiModule(fixture.api) }
        val client = cookieClient()
        val csrf = login(client)

        val default = client.get("/api/v1/display/background")
        assertEquals(HttpStatusCode.OK, default.status)
        assertTrue(default.bodyAsText().contains("\"mode\":\"THEME\""))

        val updated = client.put("/api/v1/display/background") {
            header("X-CSRF-Token", csrf)
            contentType(ContentType.Application.Json)
            setBody("""{"mode":"COLOR","color":"#123ABC","dimPercent":35}""")
        }
        assertEquals(HttpStatusCode.OK, updated.status)
        assertTrue(updated.bodyAsText().contains("\"color\":\"#123ABC\""))
    }

    @Test
    fun `invalid color and image mode without upload are rejected`() = testApplication {
        val fixture = TestFixture()
        runBlocking { fixture.seedAdmin() }
        application { smmsApiModule(fixture.api) }
        val client = cookieClient()
        val csrf = login(client)

        val badColor = client.put("/api/v1/display/background") {
            header("X-CSRF-Token", csrf)
            contentType(ContentType.Application.Json)
            setBody("""{"mode":"COLOR","color":"red","dimPercent":35}""")
        }
        assertEquals(HttpStatusCode.BadRequest, badColor.status)

        val imageWithoutUpload = client.put("/api/v1/display/background") {
            header("X-CSRF-Token", csrf)
            contentType(ContentType.Application.Json)
            setBody("""{"mode":"IMAGE","color":"#06131A","dimPercent":35}""")
        }
        assertEquals(HttpStatusCode.BadRequest, imageWithoutUpload.status)
    }

    @Test
    fun `upload stores an image and delete resets mode`() = testApplication {
        val fixture = TestFixture()
        runBlocking { fixture.seedAdmin() }
        application { smmsApiModule(fixture.api) }
        val client = cookieClient()
        val csrf = login(client)

        val upload = client.post("/api/v1/display/background/image") {
            header("X-CSRF-Token", csrf)
            setBody(
                MultiPartFormDataContent(
                    formData {
                        append(
                            "file",
                            byteArrayOf(1, 2, 3, 4),
                            Headers.build {
                                append(HttpHeaders.ContentType, "image/png")
                                append(HttpHeaders.ContentDisposition, "filename=\"background.png\"")
                            },
                        )
                    },
                ),
            )
        }
        assertEquals(HttpStatusCode.OK, upload.status)
        assertTrue(upload.bodyAsText().contains("imageUrl"))

        val delete = client.delete("/api/v1/display/background/image") {
            header("X-CSRF-Token", csrf)
        }
        assertEquals(HttpStatusCode.OK, delete.status)
        assertTrue(delete.bodyAsText().contains("\"mode\":\"THEME\""))
    }

    @Test
    fun `background mutation requires csrf`() = testApplication {
        val fixture = TestFixture()
        runBlocking { fixture.seedAdmin() }
        application { smmsApiModule(fixture.api) }
        val client = cookieClient()
        login(client)

        val response = client.put("/api/v1/display/background") {
            contentType(ContentType.Application.Json)
            setBody("""{"mode":"COLOR","color":"#123ABC","dimPercent":35}""")
        }
        assertEquals(HttpStatusCode.Forbidden, response.status)
    }

    @Test
    fun `missing image returns not found`() = testApplication {
        val fixture = TestFixture()
        runBlocking { fixture.seedAdmin() }
        application { smmsApiModule(fixture.api) }
        val client = cookieClient()
        login(client)

        val response = client.get("/api/v1/display/background/image")
        assertEquals(HttpStatusCode.NotFound, response.status)
    }

    private suspend fun login(client: HttpClient): String {
        val response = client.post("/api/v1/auth/login") {
            contentType(ContentType.Application.Json)
            setBody("""{"username":"admin","password":"password123"}""")
        }
        assertEquals(HttpStatusCode.OK, response.status)
        return json.decodeFromString<AuthResponse>(response.bodyAsText()).csrfToken
    }

    private fun ApplicationTestBuilder.cookieClient(): HttpClient = createClient {
        install(HttpCookies) {
            storage = AcceptAllCookiesStorage()
        }
    }
}
