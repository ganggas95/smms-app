package com.alhikmah.smms.server

import com.alhikmah.smms.domain.DomainError
import com.alhikmah.smms.domain.model.DisplayResolution
import com.alhikmah.smms.server.dto.AuthResponse
import com.alhikmah.smms.server.dto.DisplayResolutionDto
import com.alhikmah.smms.server.dto.PengajianEventDto
import com.alhikmah.smms.server.dto.PengajianListDto
import io.ktor.client.HttpClient
import io.ktor.client.plugins.cookies.AcceptAllCookiesStorage
import io.ktor.client.plugins.cookies.HttpCookies
import io.ktor.client.request.delete
import io.ktor.client.request.forms.MultiPartFormDataContent
import io.ktor.client.request.forms.formData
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
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json

class PengajianRoutesTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `pengajian routes require auth`() = testApplication {
        val fixture = TestFixture()
        runBlocking { fixture.seedAdmin() }
        application { smmsApiModule(fixture.api) }
        val anonymous = createClient { install(HttpCookies) { storage = AcceptAllCookiesStorage() } }

        assertEquals(HttpStatusCode.Unauthorized, anonymous.get("/api/v1/pengajian").status)
        assertEquals(HttpStatusCode.Unauthorized, anonymous.get("/api/v1/system/display").status)
    }

    @Test
    fun `pengajian can be created listed updated and deleted`() = testApplication {
        val fixture = TestFixture()
        runBlocking { fixture.seedAdmin() }
        application { smmsApiModule(fixture.api) }
        val client = cookieClient()
        val csrf = login(client)

        val noCsrf = client.post("/api/v1/pengajian") {
            contentType(ContentType.Application.Json)
            setBody(validRequest())
        }
        assertEquals(HttpStatusCode.Forbidden, noCsrf.status)

        val created = client.post("/api/v1/pengajian") {
            header("X-CSRF-Token", csrf)
            contentType(ContentType.Application.Json)
            setBody(validRequest())
        }
        assertEquals(HttpStatusCode.Created, created.status)
        val event = json.decodeFromString<PengajianEventDto>(created.bodyAsText())
        assertTrue(created.bodyAsText().contains("\"focusMode\":true"))
        assertFalse(event.hasImage)

        val list = client.get("/api/v1/pengajian")
        assertEquals(HttpStatusCode.OK, list.status)
        val items = json.decodeFromString<PengajianListDto>(list.bodyAsText()).items
        assertEquals(1, items.size)
        assertEquals(event.id, items.first().id)

        val updated = client.put("/api/v1/pengajian/${event.id}") {
            header("X-CSRF-Token", csrf)
            contentType(ContentType.Application.Json)
            setBody(
                """{"title":"Maulid Nabi","date":"2027-01-15","startTime":"18:00","endTime":"20:00","focusMode":false,"isEnabled":false}""",
            )
        }
        assertEquals(HttpStatusCode.OK, updated.status)
        assertTrue(updated.bodyAsText().contains("\"title\":\"Maulid Nabi\""))
        assertTrue(updated.bodyAsText().contains("\"isEnabled\":false"))

        val removed = client.delete("/api/v1/pengajian/${event.id}") {
            header("X-CSRF-Token", csrf)
        }
        assertEquals(HttpStatusCode.NoContent, removed.status)
        assertEquals(0, json.decodeFromString<PengajianListDto>(
            client.get("/api/v1/pengajian").bodyAsText(),
        ).items.size)
    }

    @Test
    fun `invalid pengajian payloads are rejected`() = testApplication {
        val fixture = TestFixture()
        runBlocking { fixture.seedAdmin() }
        application { smmsApiModule(fixture.api) }
        val client = cookieClient()
        val csrf = login(client)

        val endBeforeStart = client.post("/api/v1/pengajian") {
            header("X-CSRF-Token", csrf)
            contentType(ContentType.Application.Json)
            setBody(
                """{"title":"Pengajian","date":"2027-01-15","startTime":"20:00","endTime":"19:00","focusMode":false,"isEnabled":true}""",
            )
        }
        assertEquals(HttpStatusCode.BadRequest, endBeforeStart.status)
        assertTrue(endBeforeStart.bodyAsText().contains("endTime"))

        val blankTitle = client.post("/api/v1/pengajian") {
            header("X-CSRF-Token", csrf)
            contentType(ContentType.Application.Json)
            setBody(
                """{"title":"   ","date":"2027-01-15","startTime":"19:00","endTime":"21:00","focusMode":false,"isEnabled":true}""",
            )
        }
        assertEquals(HttpStatusCode.BadRequest, blankTitle.status)

        val badDate = client.post("/api/v1/pengajian") {
            header("X-CSRF-Token", csrf)
            contentType(ContentType.Application.Json)
            setBody(
                """{"title":"Pengajian","date":"15-01-2027","startTime":"19:00","endTime":"21:00","focusMode":false,"isEnabled":true}""",
            )
        }
        assertEquals(HttpStatusCode.BadRequest, badDate.status)

        val unknown = client.put("/api/v1/pengajian/tidak-ada") {
            header("X-CSRF-Token", csrf)
            contentType(ContentType.Application.Json)
            setBody(validRequest())
        }
        assertEquals(HttpStatusCode.NotFound, unknown.status)
    }

    @Test
    fun `banner upload works without a detected tv resolution`() = testApplication {
        val fixture = TestFixture()
        runBlocking { fixture.seedAdmin() }
        fixture.store.tvResolution = null
        application { smmsApiModule(fixture.api) }
        val client = cookieClient()
        val csrf = login(client)

        val event = createEvent(client, csrf)

        val upload = client.post("/api/v1/pengajian/${event.id}/image") {
            header("X-CSRF-Token", csrf)
            setBody(bannerForm(byteArrayOf(1, 2, 3, 4)))
        }
        assertEquals(HttpStatusCode.OK, upload.status)
        assertTrue(upload.bodyAsText().contains("\"hasImage\":true"))
    }

    @Test
    fun `banner upload rejects an image the processor refuses`() = testApplication {
        val fixture = TestFixture()
        runBlocking { fixture.seedAdmin() }
        fixture.pengajianRepository.rejectImage = DomainError.Validation(
            "file",
            "Rasio gambar 1920×1200 (1,60:1) tidak didukung. TV masjid 16:9 — unggah banner " +
                "rasio 16:9 (mis. 1920×1080, 1280×720, 3840×2160).",
        )
        application { smmsApiModule(fixture.api) }
        val client = cookieClient()
        val csrf = login(client)

        val event = createEvent(client, csrf)

        val upload = client.post("/api/v1/pengajian/${event.id}/image") {
            header("X-CSRF-Token", csrf)
            setBody(bannerForm(byteArrayOf(1, 2, 3, 4)))
        }
        assertEquals(HttpStatusCode.BadRequest, upload.status)
        assertTrue(upload.bodyAsText().contains("16:9"))
    }

    @Test
    fun `banner can be uploaded served and deleted`() = testApplication {
        val fixture = TestFixture()
        runBlocking { fixture.seedAdmin() }
        application { smmsApiModule(fixture.api) }
        val client = cookieClient()
        val csrf = login(client)

        val event = createEvent(client, csrf)

        val upload = client.post("/api/v1/pengajian/${event.id}/image") {
            header("X-CSRF-Token", csrf)
            setBody(bannerForm(byteArrayOf(9, 8, 7, 6)))
        }
        assertEquals(HttpStatusCode.OK, upload.status)
        val uploaded = json.decodeFromString<PengajianEventDto>(upload.bodyAsText())
        assertTrue(uploaded.hasImage)
        assertTrue(uploaded.imageUrl!!.startsWith("/api/v1/pengajian/${event.id}/image"))
        assertTrue(upload.bodyAsText().contains("\"hasImage\":true"))

        val served = client.get(uploaded.imageUrl!!)
        assertEquals(HttpStatusCode.OK, served.status)
        assertEquals(ContentType.Image.JPEG, served.contentType()?.withoutParameters())

        val deleted = client.delete("/api/v1/pengajian/${event.id}/image") {
            header("X-CSRF-Token", csrf)
        }
        assertEquals(HttpStatusCode.OK, deleted.status)
        assertTrue(deleted.bodyAsText().contains("\"hasImage\":false"))

        assertEquals(
            HttpStatusCode.NotFound,
            client.get("/api/v1/pengajian/${event.id}/image").status,
        )
    }

    @Test
    fun `unknown banner id is not found`() = testApplication {
        val fixture = TestFixture()
        runBlocking { fixture.seedAdmin() }
        application { smmsApiModule(fixture.api) }
        val client = cookieClient()
        val csrf = login(client)

        val upload = client.post("/api/v1/pengajian/hilang/image") {
            header("X-CSRF-Token", csrf)
            setBody(bannerForm(byteArrayOf(1, 2, 3, 4)))
        }
        assertEquals(HttpStatusCode.NotFound, upload.status)

        assertEquals(HttpStatusCode.NotFound, client.get("/api/v1/pengajian/hilang/image").status)
    }

    @Test
    fun `system display reports the tv resolution`() = testApplication {
        val fixture = TestFixture()
        runBlocking { fixture.seedAdmin() }
        application { smmsApiModule(fixture.api) }
        val client = cookieClient()
        login(client)

        val detected = json.decodeFromString<DisplayResolutionDto>(
            client.get("/api/v1/system/display").bodyAsText(),
        )
        assertTrue(detected.detected)
        assertEquals(1920, detected.width)
        assertEquals(1080, detected.height)

        fixture.store.tvResolution = DisplayResolution.UNKNOWN
        val missing = json.decodeFromString<DisplayResolutionDto>(
            client.get("/api/v1/system/display").bodyAsText(),
        )
        assertFalse(missing.detected)
        assertEquals(0, missing.width)
    }

    private suspend fun createEvent(client: HttpClient, csrf: String): PengajianEventDto {
        val created = client.post("/api/v1/pengajian") {
            header("X-CSRF-Token", csrf)
            contentType(ContentType.Application.Json)
            setBody(validRequest())
        }
        assertEquals(HttpStatusCode.Created, created.status)
        return json.decodeFromString<PengajianEventDto>(created.bodyAsText())
    }

    private fun validRequest(): String =
        """
        {"title":"Maulid Nabi 1448 H","date":"2027-01-15","startTime":"19:00",
         "endTime":"21:00","focusMode":true,"isEnabled":true}
        """.trimIndent()

    private fun bannerForm(bytes: ByteArray): MultiPartFormDataContent =
        MultiPartFormDataContent(
            formData {
                append(
                    "file",
                    bytes,
                    Headers.build {
                        append(HttpHeaders.ContentType, "image/jpeg")
                        append(HttpHeaders.ContentDisposition, "filename=\"banner.jpg\"")
                    },
                )
            },
        )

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
