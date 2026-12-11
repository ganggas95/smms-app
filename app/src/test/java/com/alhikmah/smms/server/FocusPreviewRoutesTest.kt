package com.alhikmah.smms.server

import com.alhikmah.smms.domain.display.CountdownCopy
import com.alhikmah.smms.domain.display.FocusPreview
import com.alhikmah.smms.domain.display.FocusPreviewController
import com.alhikmah.smms.domain.display.PriorityState
import com.alhikmah.smms.server.dto.AuthResponse
import io.ktor.client.HttpClient
import io.ktor.client.plugins.cookies.AcceptAllCookiesStorage
import io.ktor.client.plugins.cookies.HttpCookies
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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json

class FocusPreviewRoutesTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `valid preview is accepted and audited`() = testApplication {
        val controller = FakeFocusPreviewController()
        val fixture = TestFixture(focusPreview = controller)
        runBlocking { fixture.seedAdmin() }
        application { smmsApiModule(fixture.api) }
        val client = cookieClient()
        val csrf = login(client)

        val response = client.post("/api/v1/display/focus-preview") {
            header("X-CSRF-Token", csrf)
            contentType(ContentType.Application.Json)
            setBody(
                """{"state":"PRE_AZAN","copy":{"title":"Tes","body":"Isi tes","source":"","silentIcons":false},"opacityPercent":40,"panelOpacityPercent":70}""",
            )
        }

        assertEquals(HttpStatusCode.Accepted, response.status)
        assertTrue(response.bodyAsText().contains("\"durationSeconds\":10"))
        assertEquals(PriorityState.PRE_AZAN, controller.shown?.state)
        assertEquals("Tes", controller.shown?.copy?.title)
        assertEquals(70, controller.shown?.panelOpacityPercent)
        assertTrue(fixture.store.audit.any { it.action == "DISPLAY_FOCUS_PREVIEW" })
    }

    @Test
    fun `invalid state, copy, and opacity are rejected`() = testApplication {
        val fixture = TestFixture(focusPreview = FakeFocusPreviewController())
        runBlocking { fixture.seedAdmin() }
        application { smmsApiModule(fixture.api) }
        val client = cookieClient()
        val csrf = login(client)

        val normal = client.post("/api/v1/display/focus-preview") {
            header("X-CSRF-Token", csrf)
            contentType(ContentType.Application.Json)
            setBody("""{"state":"NORMAL_ROTATION","copy":{}}""")
        }
        assertEquals(HttpStatusCode.BadRequest, normal.status)

        val opacity = client.post("/api/v1/display/focus-preview") {
            header("X-CSRF-Token", csrf)
            contentType(ContentType.Application.Json)
            setBody("""{"state":"PRE_AZAN","copy":{},"opacityPercent":101}""")
        }
        assertEquals(HttpStatusCode.BadRequest, opacity.status)

        val longTitle = "x".repeat(81)
        val copy = client.post("/api/v1/display/focus-preview") {
            header("X-CSRF-Token", csrf)
            contentType(ContentType.Application.Json)
            setBody("""{"state":"PRE_AZAN","copy":{"title":"$longTitle"}}""")
        }
        assertEquals(HttpStatusCode.BadRequest, copy.status)
    }

    @Test
    fun `preview endpoint requires auth and csrf`() = testApplication {
        val fixture = TestFixture(focusPreview = FakeFocusPreviewController())
        runBlocking { fixture.seedAdmin() }
        application { smmsApiModule(fixture.api) }

        val unauth = cookieClient()
        val unauthResponse = unauth.post("/api/v1/display/focus-preview") {
            contentType(ContentType.Application.Json)
            setBody("""{"state":"PRE_AZAN","copy":{}}""")
        }
        assertEquals(HttpStatusCode.Unauthorized, unauthResponse.status)

        login(unauth)
        val noCsrf = unauth.post("/api/v1/display/focus-preview") {
            contentType(ContentType.Application.Json)
            setBody("""{"state":"PRE_AZAN","copy":{}}""")
        }
        assertEquals(HttpStatusCode.Forbidden, noCsrf.status)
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

private class FakeFocusPreviewController : FocusPreviewController {
    private val mutableState = MutableStateFlow<FocusPreview?>(null)
    override val state = mutableState.asStateFlow()
    var shown: FocusPreview? = null

    override fun show(
        state: PriorityState,
        copy: CountdownCopy,
        opacityPercent: Int,
        panelOpacityPercent: Int,
    ): FocusPreview {
        val preview = FocusPreview(
            state = state,
            copy = copy,
            opacityPercent = opacityPercent,
            panelOpacityPercent = panelOpacityPercent,
            remainingSeconds = 10,
            expiresAt = 1L,
        )
        shown = preview
        mutableState.value = preview
        return preview
    }

    override fun clear() {
        mutableState.value = null
    }
}
