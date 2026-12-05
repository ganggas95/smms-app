package com.alhikmah.smms.server

import com.alhikmah.smms.server.dto.AuthResponse
import io.ktor.client.HttpClient
import io.ktor.client.plugins.cookies.AcceptAllCookiesStorage
import io.ktor.client.plugins.cookies.HttpCookies
import io.ktor.client.request.get
import io.ktor.client.request.header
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
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class PrayerCsvRoutesTest {
    private val json = Json { ignoreUnknownKeys = true }
    private val csv = """
        prayer_date,prayer_name,prayer_time
        2026-12-05,SUBUH,04:45
        2026-12-05,ZUHUR,12:05
    """.trimIndent()

    @Test
    fun `dry run previews and apply imports atomically`() = testApplication {
        val fixture = TestFixture()
        runBlocking { fixture.seedAdmin() }
        application { smmsApiModule(fixture.api) }
        val client = cookieClient()
        val csrf = login(client)

        val dryRun = client.post("/api/v1/prayers/import") {
            header("X-CSRF-Token", csrf)
            contentType(ContentType.Application.Json)
            setBody(jsonBody(csv, true))
        }
        assertEquals(HttpStatusCode.OK, dryRun.status)
        assertTrue(dryRun.bodyAsText().contains("\"ok\":true"))
        assertTrue(dryRun.bodyAsText().contains("\"dryRun\":true"))
        assertTrue(fixture.store.prayers.isEmpty())

        val apply = client.post("/api/v1/prayers/import") {
            header("X-CSRF-Token", csrf)
            contentType(ContentType.Application.Json)
            setBody(jsonBody(csv, false))
        }
        assertEquals(HttpStatusCode.OK, apply.status)
        assertTrue(apply.bodyAsText().contains("\"imported\":2"))
        assertEquals(2, fixture.store.prayers.size)
    }

    @Test
    fun `invalid csv returns issues and does not write`() = testApplication {
        val fixture = TestFixture()
        runBlocking { fixture.seedAdmin() }
        application { smmsApiModule(fixture.api) }
        val client = cookieClient()
        val csrf = login(client)

        val response = client.post("/api/v1/prayers/import") {
            header("X-CSRF-Token", csrf)
            contentType(ContentType.Application.Json)
            setBody(jsonBody("prayer_date,prayer_name,prayer_time\n2026-12-05,NGAWUR,04:45", false))
        }
        assertEquals(HttpStatusCode.OK, response.status)
        assertTrue(response.bodyAsText().contains("\"ok\":false"))
        assertTrue(response.bodyAsText().contains("Nama shalat"))
        assertTrue(fixture.store.prayers.isEmpty())
    }

    @Test
    fun `export returns csv attachment`() = testApplication {
        val fixture = TestFixture()
        runBlocking { fixture.seedAdmin() }
        application { smmsApiModule(fixture.api) }
        val client = cookieClient()
        login(client)

        val response = client.get("/api/v1/prayers/export.csv?month=2026-12")
        assertEquals(HttpStatusCode.OK, response.status)
        assertEquals(ContentType.Text.CSV, response.contentType()?.withoutParameters())
        assertTrue(response.bodyAsText().startsWith("prayer_date,prayer_name,prayer_time"))
    }

    private fun jsonBody(csv: String, dryRun: Boolean): String =
        """{"csv":${json.encodeToString(csv)},"dryRun":$dryRun}"""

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
