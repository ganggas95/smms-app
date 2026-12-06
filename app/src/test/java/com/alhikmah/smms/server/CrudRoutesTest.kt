package com.alhikmah.smms.server

import com.alhikmah.smms.server.dto.AnnouncementDto
import com.alhikmah.smms.server.dto.AuthResponse
import com.alhikmah.smms.server.dto.OfficerDto
import io.ktor.client.HttpClient
import io.ktor.client.plugins.cookies.AcceptAllCookiesStorage
import io.ktor.client.plugins.cookies.HttpCookies
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.forms.MultiPartFormDataContent
import io.ktor.client.request.forms.formData
import io.ktor.client.request.patch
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
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json

class CrudRoutesTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `mosque profile is readable and patchable`() = testApplication {
        val fixture = TestFixture()
        runBlocking { fixture.seedAdmin() }
        application { smmsApiModule(fixture.api) }
        val client = cookieClient()
        val csrf = login(client)

        val before = client.get("/api/v1/mosque/profile")
        assertEquals(HttpStatusCode.OK, before.status)
        assertTrue(before.bodyAsText().contains("Masjid Uji"))

        val updated = client.patch("/api/v1/mosque/profile") {
            header("X-CSRF-Token", csrf)
            contentType(ContentType.Application.Json)
            setBody("""{"name":"Masjid Al-Hikmah","timezone":"Asia/Makassar"}""")
        }

        assertEquals(HttpStatusCode.OK, updated.status)
        assertTrue(updated.bodyAsText().contains("Masjid Al-Hikmah"))
        assertEquals("Masjid Al-Hikmah", fixture.store.mosque?.name)
    }

    @Test
    fun `prayer can be created and listed`() = testApplication {
        val fixture = TestFixture()
        runBlocking { fixture.seedAdmin() }
        application { smmsApiModule(fixture.api) }
        val client = cookieClient()
        val csrf = login(client)

        val created = client.post("/api/v1/prayers") {
            header("X-CSRF-Token", csrf)
            contentType(ContentType.Application.Json)
            setBody("""{"date":"2026-12-05","prayer":"SUBUH","time":"04:45"}""")
        }
        assertEquals(HttpStatusCode.Created, created.status)

        val list = client.get("/api/v1/prayers?date=2026-12-05")
        assertEquals(HttpStatusCode.OK, list.status)
        val body = list.bodyAsText()
        assertTrue(body.contains("\"prayer\":\"SUBUH\""), body)
        assertTrue(body.contains("\"time\":\"04:45\""), body)
    }

    @Test
    fun `archived officer cannot be assigned`() = testApplication {
        val fixture = TestFixture()
        runBlocking { fixture.seedAdmin() }
        application { smmsApiModule(fixture.api) }
        val client = cookieClient()
        val csrf = login(client)

        val created = client.post("/api/v1/officers") {
            header("X-CSRF-Token", csrf)
            contentType(ContentType.Application.Json)
            setBody("""{"name":"Ustaz Ahmad","category":"IMAM"}""")
        }
        assertEquals(HttpStatusCode.Created, created.status)
        val officer = json.decodeFromString<OfficerDto>(created.bodyAsText())

        val archived = client.delete("/api/v1/officers/${officer.id}") {
            header("X-CSRF-Token", csrf)
        }
        assertEquals(HttpStatusCode.NoContent, archived.status)

        val assignment = client.post("/api/v1/assignments") {
            header("X-CSRF-Token", csrf)
            contentType(ContentType.Application.Json)
            setBody(
                """{"date":"2026-12-05","prayer":"SUBUH","imamId":"${officer.id}"}""",
            )
        }

        assertEquals(HttpStatusCode.UnprocessableEntity, assignment.status)
        assertTrue(assignment.bodyAsText().contains("INACTIVE_OFFICER"))
    }

    @Test
    fun `announcement active filter excludes future items`() = testApplication {
        val fixture = TestFixture()
        runBlocking { fixture.seedAdmin() }
        application { smmsApiModule(fixture.api) }
        val client = cookieClient()
        val csrf = login(client)
        val now = fixture.clock.nowMillis()

        val active = client.post("/api/v1/announcements") {
            header("X-CSRF-Token", csrf)
            contentType(ContentType.Application.Json)
            setBody(
                """{"title":"Aktif","content":"Isi","startAt":${now - 1000},"endAt":${now + 100000}}""",
            )
        }
        assertEquals(HttpStatusCode.Created, active.status)

        val future = client.post("/api/v1/announcements") {
            header("X-CSRF-Token", csrf)
            contentType(ContentType.Application.Json)
            setBody("""{"title":"Mendatang","content":"Isi","startAt":${now + 100000}}""")
        }
        assertEquals(HttpStatusCode.Created, future.status)

        val list = client.get("/api/v1/announcements?active=true")
        assertEquals(HttpStatusCode.OK, list.status)
        val items = json.decodeFromString<List<AnnouncementDto>>(list.bodyAsText())
        assertEquals(listOf("Aktif"), items.map { it.title })
    }

    @Test
    fun `display configuration can be updated`() = testApplication {
        val fixture = TestFixture()
        runBlocking { fixture.seedAdmin() }
        application { smmsApiModule(fixture.api) }
        val client = cookieClient()
        val csrf = login(client)

        val body = """
            {"configs":[
              {"slide":"PRAYER","durationSeconds":25,"enabled":true,"order":0},
              {"slide":"OFFICERS","durationSeconds":12,"enabled":true,"order":1},
              {"slide":"FRIDAY","durationSeconds":12,"enabled":true,"order":2},
              {"slide":"ANNOUNCEMENTS","durationSeconds":18,"enabled":true,"order":3}
            ]}
        """.trimIndent()

        val updated = client.put("/api/v1/display/config") {
            header("X-CSRF-Token", csrf)
            contentType(ContentType.Application.Json)
            setBody(body)
        }

        assertEquals(HttpStatusCode.OK, updated.status)
        assertTrue(updated.bodyAsText().contains("\"durationSeconds\":25"))
        assertTrue(fixture.store.displayConfigs.all { it.durationSeconds == 25 || it.durationSeconds == 12 || it.durationSeconds == 18 })
    }

    @Test
    fun `friday service stores roles`() = testApplication {
        val fixture = TestFixture()
        runBlocking { fixture.seedAdmin() }
        application { smmsApiModule(fixture.api) }
        val client = cookieClient()
        val csrf = login(client)

        val khatib = createOfficer(client, csrf, "Khatib Satu")
        val imam = createOfficer(client, csrf, "Imam Satu")

        val response = client.post("/api/v1/friday-services") {
            header("X-CSRF-Token", csrf)
            contentType(ContentType.Application.Json)
            setBody(
                """
                {"date":"2026-12-05","khutbahTopic":"Sabar",
                 "assignments":{"KHATIB":"${khatib.id}","IMAM":"${imam.id}"}}
                """.trimIndent(),
            )
        }

        assertEquals(HttpStatusCode.Created, response.status)
        val body = response.bodyAsText()
        assertTrue(body.contains("\"role\":\"KHATIB\""), body)
        assertTrue(body.contains("\"role\":\"IMAM\""), body)
    }

    @Test
    fun `iqamah rules can be updated`() = testApplication {
        val fixture = TestFixture()
        runBlocking { fixture.seedAdmin() }
        application { smmsApiModule(fixture.api) }
        val client = cookieClient()
        val csrf = login(client)

        val updated = client.put("/api/v1/iqamah-rules") {
            header("X-CSRF-Token", csrf)
            contentType(ContentType.Application.Json)
            setBody("""{"rules":[{"prayer":"SUBUH","intervalMinutes":25}]}""")
        }

        assertEquals(HttpStatusCode.OK, updated.status)
        assertTrue(updated.bodyAsText().contains("\"intervalMinutes\":25"))
        assertEquals(25, fixture.store.iqamahRules.first { it.prayer == com.alhikmah.smms.domain.model.PrayerName.SUBUH }.intervalMinutes)
    }

    @Test
    fun `system status reports whether SMMS is the home launcher`() = testApplication {
        val fixture = TestFixture()
        runBlocking { fixture.seedAdmin() }
        fixture.store.homeLauncher = true
        application { smmsApiModule(fixture.api) }
        val client = cookieClient()
        login(client)

        val response = client.get("/api/v1/system/status")

        assertEquals(HttpStatusCode.OK, response.status)
        assertTrue(response.bodyAsText().contains("\"homeLauncher\":true"))
    }

    @Test
    fun `unknown api path returns 404 for an authenticated admin`() = testApplication {
        val fixture = TestFixture()
        runBlocking { fixture.seedAdmin() }
        application { smmsApiModule(fixture.api) }
        val client = cookieClient()
        login(client)

        val response = client.get("/api/v1/nope")

        assertEquals(HttpStatusCode.NotFound, response.status)
    }

    @Test
    fun `mosque logo can be uploaded and deleted without profile save clearing it`() = testApplication {
        val fixture = TestFixture()
        runBlocking { fixture.seedAdmin() }
        application { smmsApiModule(fixture.api) }
        val client = cookieClient()
        val csrf = login(client)

        val uploaded = client.post("/api/v1/mosque/logo") {
            header("X-CSRF-Token", csrf)
            setBody(
                MultiPartFormDataContent(
                    formData {
                        append(
                            "file",
                            byteArrayOf(1, 2, 3),
                            Headers.build {
                                append(HttpHeaders.ContentType, "image/png")
                                append(HttpHeaders.ContentDisposition, "filename=\"logo.png\"")
                            },
                        )
                    },
                ),
            )
        }

        assertEquals(HttpStatusCode.OK, uploaded.status)
        assertEquals("logo-test.png", fixture.store.mosque?.logoPath)

        val savedProfile = client.patch("/api/v1/mosque/profile") {
            header("X-CSRF-Token", csrf)
            contentType(ContentType.Application.Json)
            setBody("""{"name":"Masjid Tanpa Logo Baru","timezone":"Asia/Makassar"}""")
        }
        assertEquals(HttpStatusCode.OK, savedProfile.status)
        assertEquals("logo-test.png", fixture.store.mosque?.logoPath)

        val deleted = client.delete("/api/v1/mosque/logo") {
            header("X-CSRF-Token", csrf)
        }
        assertEquals(HttpStatusCode.OK, deleted.status)
        assertNull(fixture.store.mosque?.logoPath)
    }

    private suspend fun createOfficer(client: HttpClient, csrf: String, name: String): OfficerDto {
        val response = client.post("/api/v1/officers") {
            header("X-CSRF-Token", csrf)
            contentType(ContentType.Application.Json)
            setBody("""{"name":"$name","category":"IMAM"}""")
        }
        assertEquals(HttpStatusCode.Created, response.status)
        return json.decodeFromString(response.bodyAsText())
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
