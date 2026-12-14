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

class ContentRoutesTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `inspiration CRUD requires auth and csrf`() = testApplication {
        val fixture = TestFixture()
        runBlocking { fixture.seedAdmin() }
        application { smmsApiModule(fixture.api) }
        val client = cookieClient()
        val csrf = login(client)

        val created = client.post("/api/v1/inspirations") {
            header("X-CSRF-Token", csrf)
            contentType(ContentType.Application.Json)
            setBody("""{"category":"QURAN","text":"Sesungguhnya bersama kesulitan ada kemudahan.","source":"QS. Al-Insyirah: 6","sortOrder":1,"isActive":true}""")
        }
        assertEquals(HttpStatusCode.Created, created.status)
        assertTrue(created.bodyAsText().contains("Al-Insyirah"))

        val list = client.get("/api/v1/inspirations?active=true")
        assertEquals(HttpStatusCode.OK, list.status)
        assertTrue(list.bodyAsText().contains("QURAN"))

        val noCsrf = client.post("/api/v1/inspirations") {
            contentType(ContentType.Application.Json)
            setBody("""{"category":"QUOTE","text":"Test"}""")
        }
        assertEquals(HttpStatusCode.Forbidden, noCsrf.status)
    }

    @Test
    fun `media upload audio events and media slides work`() = testApplication {
        val fixture = TestFixture()
        runBlocking { fixture.seedAdmin() }
        application { smmsApiModule(fixture.api) }
        val client = cookieClient()
        val csrf = login(client)

        val upload = client.post("/api/v1/media/assets") {
            header("X-CSRF-Token", csrf)
            setBody(
                MultiPartFormDataContent(
                    formData {
                        append("kind", "AUDIO")
                        append("category", "TARHIM")
                        append("title", "Tarhim Subuh")
                        append(
                            "file",
                            byteArrayOf(1, 2, 3, 4),
                            Headers.build {
                                append(HttpHeaders.ContentType, "audio/mpeg")
                                append(HttpHeaders.ContentDisposition, "filename=\"tarhim.mp3\"")
                            },
                        )
                    },
                ),
            )
        }
        assertEquals(HttpStatusCode.Created, upload.status)
        assertTrue(upload.bodyAsText().contains("Tarhim Subuh"))

        val events = client.put("/api/v1/audio-events") {
            header("X-CSRF-Token", csrf)
            contentType(ContentType.Application.Json)
            setBody(
                """
                {"events":[
                  {"prayer":"SUBUH","assetId":"asset-1","leadMinutes":15,"loop":false,"enabled":true},
                  {"prayer":"ZUHUR","assetId":null,"leadMinutes":15,"loop":false,"enabled":false},
                  {"prayer":"ASAR","assetId":null,"leadMinutes":15,"loop":false,"enabled":false},
                  {"prayer":"MAGRIB","assetId":null,"leadMinutes":15,"loop":false,"enabled":false},
                  {"prayer":"ISYA","assetId":null,"leadMinutes":15,"loop":false,"enabled":false}
                ]}
                """.trimIndent(),
            )
        }
        assertEquals(HttpStatusCode.OK, events.status)
        assertTrue(events.bodyAsText().contains("SUBUH"))

        val slide = client.post("/api/v1/media-slides") {
            header("X-CSRF-Token", csrf)
            contentType(ContentType.Application.Json)
            setBody(
                """{"title":"Sidang Isbat","sourceType":"YOUTUBE","url":"https://www.youtube.com/watch?v=dQw4w9WgXcQ","presentation":"TAKEOVER","durationSeconds":300,"priority":10,"enabled":true}""",
            )
        }
        assertEquals(HttpStatusCode.Created, slide.status)
        assertTrue(slide.bodyAsText().contains("YOUTUBE"))

        val slides = client.get("/api/v1/media-slides")
        assertEquals(HttpStatusCode.OK, slides.status)
        assertTrue(slides.bodyAsText().contains("Sidang Isbat"))

        val priority = client.put("/api/v1/audio-priority-events") {
            header("X-CSRF-Token", csrf)
            contentType(ContentType.Application.Json)
            setBody(
                """
                {"events":[
                  {"prayer":"SUBUH","assetId":"asset-1","leadMinutes":15,"loop":true,"enabled":true},
                  {"prayer":"ZUHUR","assetId":null,"leadMinutes":15,"loop":false,"enabled":false},
                  {"prayer":"ASAR","assetId":null,"leadMinutes":15,"loop":false,"enabled":false},
                  {"prayer":"MAGRIB","assetId":null,"leadMinutes":15,"loop":false,"enabled":false},
                  {"prayer":"ISYA","assetId":null,"leadMinutes":15,"loop":false,"enabled":false}
                ]}
                """.trimIndent(),
            )
        }
        assertEquals(HttpStatusCode.OK, priority.status)
        assertTrue(priority.bodyAsText().contains("SUBUH"))

        val priorityList = client.get("/api/v1/audio-priority-events")
        assertEquals(HttpStatusCode.OK, priorityList.status)
        assertTrue(priorityList.bodyAsText().contains("SUBUH"))
    }

    @Test
    fun `invalid audio event is rejected`() = testApplication {
        val fixture = TestFixture()
        runBlocking { fixture.seedAdmin() }
        application { smmsApiModule(fixture.api) }
        val client = cookieClient()
        val csrf = login(client)

        val response = client.put("/api/v1/audio-events") {
            header("X-CSRF-Token", csrf)
            contentType(ContentType.Application.Json)
            setBody("""{"events":[{"prayer":"SUBUH","leadMinutes":0,"enabled":false}]}""")
        }
        assertEquals(HttpStatusCode.BadRequest, response.status)
    }


    @Test
    fun `audio event and friday config accept playlists`() = testApplication {
        val fixture = TestFixture()
        runBlocking { fixture.seedAdmin() }
        application { smmsApiModule(fixture.api) }
        val client = cookieClient()
        val csrf = login(client)

        val events = client.put("/api/v1/audio-events") {
            header("X-CSRF-Token", csrf)
            contentType(ContentType.Application.Json)
            setBody(
                """
                {"events":[
                  {"prayer":"SUBUH","assetIds":["a","b"],"assetId":"a","leadMinutes":15,"loop":true,"enabled":true},
                  {"prayer":"ZUHUR","assetIds":[],"leadMinutes":15,"loop":false,"enabled":false},
                  {"prayer":"ASAR","assetIds":[],"leadMinutes":15,"loop":false,"enabled":false},
                  {"prayer":"MAGRIB","assetIds":[],"leadMinutes":15,"loop":false,"enabled":false},
                  {"prayer":"ISYA","assetIds":[],"leadMinutes":15,"loop":false,"enabled":false}
                ]}
                """.trimIndent(),
            )
        }
        assertEquals(HttpStatusCode.OK, events.status)
        assertTrue(events.bodyAsText().contains("\"assetIds\":[\"a\",\"b\"]"), events.bodyAsText())

        val friday = client.put("/api/v1/friday/config") {
            header("X-CSRF-Token", csrf)
            contentType(ContentType.Application.Json)
            setBody(
                """
                {"enabled":true,"audioEnabled":true,"audioAssetIds":["a","b"],"audioAssetId":"a",
                 "audioLeadMinutes":15,"audioLoop":true,"mainAudioEnabled":true,
                 "mainAudioAssetIds":["c"],"mainAudioAssetId":"c","mainAudioLeadMinutes":30,
                 "mainAudioLoop":false,"preAzanSeconds":60,"azanMinutes":15,
                 "khutbahMinutes":20,"shalatMinutes":10}
                """.trimIndent(),
            )
        }
        assertEquals(HttpStatusCode.OK, friday.status)
        assertTrue(friday.bodyAsText().contains("\"audioAssetIds\":[\"a\",\"b\"]"), friday.bodyAsText())
        assertTrue(friday.bodyAsText().contains("\"mainAudioAssetIds\":[\"c\"]"), friday.bodyAsText())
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
