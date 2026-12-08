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

class RamadhanRoutesTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `ramadhan config and officers require auth and csrf`() = testApplication {
        val fixture = TestFixture()
        runBlocking { fixture.seedAdmin() }
        application { smmsApiModule(fixture.api) }
        val anonymous = createClient { install(HttpCookies) { storage = AcceptAllCookiesStorage() } }

        assertEquals(HttpStatusCode.Unauthorized, anonymous.get("/api/v1/ramadhan/config").status)

        val client = cookieClient()
        val csrf = login(client)

        val defaults = client.get("/api/v1/ramadhan/config")
        assertEquals(HttpStatusCode.OK, defaults.status)
        assertTrue(defaults.bodyAsText().contains("\"nights\":30"))

        val noCsrf = client.put("/api/v1/ramadhan/config") {
            contentType(ContentType.Application.Json)
            setBody("""{"enabled":true,"firstNightDate":"2027-02-17","nights":30,"imsakOffsetMinutes":10}""")
        }
        assertEquals(HttpStatusCode.Forbidden, noCsrf.status)

        val updated = client.put("/api/v1/ramadhan/config") {
            header("X-CSRF-Token", csrf)
            contentType(ContentType.Application.Json)
            setBody(
                """{"enabled":true,"firstNightDate":"2027-02-17","nights":30,"imsakOffsetMinutes":10,"imsak20AssetId":null,"imsak10AssetId":null,"imsak5AssetId":null,"imsakNowAssetId":null}""",
            )
        }
        assertEquals(HttpStatusCode.OK, updated.status)
        assertTrue(updated.bodyAsText().contains("\"firstNightDate\":\"2027-02-17\""))

        val invalidNights = client.put("/api/v1/ramadhan/config") {
            header("X-CSRF-Token", csrf)
            contentType(ContentType.Application.Json)
            setBody("""{"enabled":true,"firstNightDate":"2027-02-17","nights":28,"imsakOffsetMinutes":10}""")
        }
        assertEquals(HttpStatusCode.BadRequest, invalidNights.status)

        val officers = client.put("/api/v1/ramadhan/officers") {
            header("X-CSRF-Token", csrf)
            contentType(ContentType.Application.Json)
            setBody(
                """{"assignments":[{"date":"2027-02-17","role":"IMAM","officerId":"officer-1"},{"date":"2027-02-17","role":"DOA","officerId":"officer-2"}]}""",
            )
        }
        assertEquals(HttpStatusCode.OK, officers.status)
        assertTrue(officers.bodyAsText().contains("\"role\":\"IMAM\""))

        val list = client.get("/api/v1/ramadhan/officers")
        assertEquals(HttpStatusCode.OK, list.status)
        assertTrue(list.bodyAsText().contains("officer-2"))

        val outsideRange = client.put("/api/v1/ramadhan/officers") {
            header("X-CSRF-Token", csrf)
            contentType(ContentType.Application.Json)
            setBody("""{"assignments":[{"date":"2027-04-01","role":"IMAM","officerId":"officer-1"}]}""")
        }
        assertEquals(HttpStatusCode.BadRequest, outsideRange.status)
    }

    @Test
    fun `inspirations expose ramadhan only flag`() = testApplication {
        val fixture = TestFixture()
        runBlocking { fixture.seedAdmin() }
        application { smmsApiModule(fixture.api) }
        val client = cookieClient()
        val csrf = login(client)

        val created = client.post("/api/v1/inspirations") {
            header("X-CSRF-Token", csrf)
            contentType(ContentType.Application.Json)
            setBody(
                """{"category":"QUOTE","text":"Ramadhan penuh berkah","sortOrder":1,"isActive":true,"fridayOnly":false,"ramadhanOnly":true}""",
            )
        }
        assertEquals(HttpStatusCode.Created, created.status)
        assertTrue(created.bodyAsText().contains("\"ramadhanOnly\":true"))

        val list = client.get("/api/v1/inspirations")
        assertTrue(list.bodyAsText().contains("\"ramadhanOnly\":true"))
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
