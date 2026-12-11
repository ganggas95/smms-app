package com.alhikmah.smms.server

import com.alhikmah.smms.server.dto.AuthResponse
import io.ktor.client.HttpClient
import io.ktor.client.plugins.cookies.AcceptAllCookiesStorage
import io.ktor.client.plugins.cookies.HttpCookies
import io.ktor.client.request.delete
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

class ScheduleExtrasRoutesTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `audio markers require all slots and authenticated csrf`() = testApplication {
        val fixture = TestFixture()
        runBlocking { fixture.seedAdmin() }
        application { smmsApiModule(fixture.api) }
        val client = cookieClient()
        val csrf = login(client)

        val current = client.get("/api/v1/audio-markers")
        assertEquals(HttpStatusCode.OK, current.status)
        assertTrue(current.bodyAsText().contains("AZAN_SUBUH"))
        assertTrue(current.bodyAsText().contains("IQAMAH"))

        val markers = (
            listOf("AZAN_SUBUH", "AZAN_ZUHUR", "AZAN_ASAR", "AZAN_MAGRIB", "AZAN_ISYA")
                .map { slot -> """{"slot":"$slot","assetId":"asset-1","enabled":true}""" } +
                """{"slot":"IQAMAH","assetId":"asset-1","enabled":true}"""
            ).joinToString(",", prefix = "[", postfix = "]")
        val body = """{"markers":$markers}"""

        val updated = client.put("/api/v1/audio-markers") {
            header("X-CSRF-Token", csrf)
            contentType(ContentType.Application.Json)
            setBody(body)
        }
        assertEquals(HttpStatusCode.OK, updated.status)
        assertTrue(updated.bodyAsText().contains("\"enabled\":true"))

        val missingCsrf = client.put("/api/v1/audio-markers") {
            contentType(ContentType.Application.Json)
            setBody(body)
        }
        assertEquals(HttpStatusCode.Forbidden, missingCsrf.status)
    }

    @Test
    fun `auxiliary times crud and visibility`() = testApplication {
        val fixture = TestFixture()
        runBlocking { fixture.seedAdmin() }
        application { smmsApiModule(fixture.api) }
        val client = cookieClient()
        val csrf = login(client)

        val created = client.post("/api/v1/auxiliary-times") {
            header("X-CSRF-Token", csrf)
            contentType(ContentType.Application.Json)
            setBody("""{"date":"2026-12-05","timeName":"IMSAK","time":"04:08"}""")
        }
        assertEquals(HttpStatusCode.Created, created.status)
        assertTrue(created.bodyAsText().contains("04:08"))

        val list = client.get("/api/v1/auxiliary-times/month?month=2026-12")
        assertEquals(HttpStatusCode.OK, list.status)
        assertTrue(list.bodyAsText().contains("IMSAK"))

        val duplicate = client.post("/api/v1/auxiliary-times") {
            header("X-CSRF-Token", csrf)
            contentType(ContentType.Application.Json)
            setBody("""{"date":"2026-12-05","timeName":"IMSAK","time":"04:10"}""")
        }
        assertEquals(HttpStatusCode.Conflict, duplicate.status)

        val visible = client.put("/api/v1/display/auxiliary-times") {
            header("X-CSRF-Token", csrf)
            contentType(ContentType.Application.Json)
            setBody("""{"enabled":["IMSAK","DHUHA"]}""")
        }
        assertEquals(HttpStatusCode.OK, visible.status)
        assertTrue(visible.bodyAsText().contains("IMSAK"))
        assertTrue(visible.bodyAsText().contains("DHUHA"))

        val readVisibility = client.get("/api/v1/display/auxiliary-times")
        assertTrue(readVisibility.bodyAsText().contains("DHUHA"))

        val listDto = json.decodeFromString<com.alhikmah.smms.server.dto.AuxiliaryTimeListDto>(
            list.bodyAsText(),
        )
        val delete = client.delete("/api/v1/auxiliary-times/${listDto.items.first().id}") {
            header("X-CSRF-Token", csrf)
        }
        assertEquals(HttpStatusCode.NoContent, delete.status)
    }

    @Test
    fun `low power config defaults and validation`() = testApplication {
        val fixture = TestFixture()
        runBlocking { fixture.seedAdmin() }
        application { smmsApiModule(fixture.api) }
        val client = cookieClient()
        val csrf = login(client)

        val defaults = client.get("/api/v1/display/low-power")
        assertEquals(HttpStatusCode.OK, defaults.status)
        assertTrue(defaults.bodyAsText().contains("\"startTime\":\"00:00\""))

        val updated = client.put("/api/v1/display/low-power") {
            header("X-CSRF-Token", csrf)
            contentType(ContentType.Application.Json)
            setBody(
                """{"enabled":true,"startTime":"23:00","durationMinutes":480,"dimPercent":45}""",
            )
        }
        assertEquals(HttpStatusCode.OK, updated.status)
        assertTrue(updated.bodyAsText().contains("\"durationMinutes\":480"))

        val invalid = client.put("/api/v1/display/low-power") {
            header("X-CSRF-Token", csrf)
            contentType(ContentType.Application.Json)
            setBody("""{"enabled":true,"startTime":"00:00","durationMinutes":0,"dimPercent":45}""")
        }
        assertEquals(HttpStatusCode.BadRequest, invalid.status)

        val noCsrf = client.put("/api/v1/display/low-power") {
            contentType(ContentType.Application.Json)
            setBody("""{"enabled":false,"startTime":"00:00","durationMinutes":360,"dimPercent":30}""")
        }
        assertEquals(HttpStatusCode.Forbidden, noCsrf.status)
    }

    @Test
    fun `friday config and friday-only inspiration`() = testApplication {
        val fixture = TestFixture()
        runBlocking { fixture.seedAdmin() }
        application { smmsApiModule(fixture.api) }
        val client = cookieClient()
        val csrf = login(client)

        val config = client.get("/api/v1/friday/config")
        assertEquals(HttpStatusCode.OK, config.status)
        assertTrue(config.bodyAsText().contains("\"enabled\":true"))
        assertTrue(config.bodyAsText().contains("\"preAzanSeconds\":60"))
        assertTrue(config.bodyAsText().contains("\"azanMinutes\":15"))
        assertTrue(config.bodyAsText().contains("\"shalatMinutes\":10"))

        val updated = client.put("/api/v1/friday/config") {
            header("X-CSRF-Token", csrf)
            contentType(ContentType.Application.Json)
            setBody(
                """{"enabled":true,"audioEnabled":false,"audioAssetId":null,"audioLeadMinutes":20,"audioLoop":true,"mainAudioEnabled":false,"mainAudioAssetId":null,"mainAudioLeadMinutes":35,"mainAudioLoop":false,"preAzanSeconds":45,"azanMinutes":10,"khutbahMinutes":18,"shalatMinutes":8}""",
            )
        }
        assertEquals(HttpStatusCode.OK, updated.status)
        assertTrue(updated.bodyAsText().contains("\"khutbahMinutes\":18"))
        assertTrue(updated.bodyAsText().contains("\"preAzanSeconds\":45"))
        assertTrue(updated.bodyAsText().contains("\"azanMinutes\":10"))
        assertTrue(updated.bodyAsText().contains("\"mainAudioLeadMinutes\":35"))

        val invalid = client.put("/api/v1/friday/config") {
            header("X-CSRF-Token", csrf)
            contentType(ContentType.Application.Json)
            setBody("""{"khutbahMinutes":21}""")
        }
        assertEquals(HttpStatusCode.BadRequest, invalid.status)

        val inspiration = client.post("/api/v1/inspirations") {
            header("X-CSRF-Token", csrf)
            contentType(ContentType.Application.Json)
            setBody(
                """{"category":"QUOTE","text":"Jumat penuh berkah","sortOrder":1,"isActive":true,"fridayOnly":true}""",
            )
        }
        assertEquals(HttpStatusCode.Created, inspiration.status)
        assertTrue(inspiration.bodyAsText().contains("\"fridayOnly\":true"))

        val list = client.get("/api/v1/inspirations")
        assertTrue(list.bodyAsText().contains("\"fridayOnly\":true"))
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
