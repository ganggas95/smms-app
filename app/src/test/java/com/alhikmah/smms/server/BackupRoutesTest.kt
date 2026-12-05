package com.alhikmah.smms.server

import com.alhikmah.smms.server.dto.AuthResponse
import io.ktor.client.HttpClient
import io.ktor.client.plugins.cookies.AcceptAllCookiesStorage
import io.ktor.client.plugins.cookies.HttpCookies
import io.ktor.client.request.forms.MultiPartFormDataContent
import io.ktor.client.request.forms.formData
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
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

class BackupRoutesTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `create and list backups`() = testApplication {
        val fixture = TestFixture()
        runBlocking { fixture.seedAdmin() }
        application { smmsApiModule(fixture.api) }
        val client = cookieClient()
        val csrf = login(client)

        val created = client.post("/api/v1/backup") {
            header("X-CSRF-Token", csrf)
            contentType(ContentType.Application.Json)
            setBody("""{"passphrase":"rahasia-ku"}""")
        }
        assertEquals(HttpStatusCode.Created, created.status)
        assertTrue(created.bodyAsText().contains("smms-test.smmsbackup"))
        assertTrue(created.bodyAsText().contains("\"encrypted\":true"))

        val list = client.get("/api/v1/backup/list")
        assertEquals(HttpStatusCode.OK, list.status)
        assertTrue(list.bodyAsText().contains("smms-test.smmsbackup"))
    }

    @Test
    fun `restore upload and csrf`() = testApplication {
        val fixture = TestFixture()
        runBlocking { fixture.seedAdmin() }
        application { smmsApiModule(fixture.api) }
        val client = cookieClient()
        val csrf = login(client)

        val restore = client.post("/api/v1/backup/restore") {
            header("X-CSRF-Token", csrf)
            setBody(
                MultiPartFormDataContent(
                    formData {
                        append(
                            "file",
                            byteArrayOf(1, 2, 3, 4),
                            Headers.build {
                                append(HttpHeaders.ContentType, "application/octet-stream")
                                append(HttpHeaders.ContentDisposition, "filename=\"test.smmsbackup\"")
                            },
                        )
                        append("passphrase", "rahasia-ku")
                    },
                ),
            )
        }
        assertEquals(HttpStatusCode.OK, restore.status)
        assertTrue(restore.bodyAsText().contains("tablesRestored"))

        val noCsrf = client.post("/api/v1/backup") {
            contentType(ContentType.Application.Json)
            setBody("{}")
        }
        assertEquals(HttpStatusCode.Forbidden, noCsrf.status)
    }

    @Test
    fun `download missing backup returns not found`() = testApplication {
        val fixture = TestFixture()
        runBlocking { fixture.seedAdmin() }
        application { smmsApiModule(fixture.api) }
        val client = cookieClient()
        login(client)

        val response = client.get("/api/v1/backup/download/not-found.smmsbackup")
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
