package com.alhikmah.smms.server

import com.alhikmah.smms.domain.Outcome
import com.alhikmah.smms.domain.model.FocusBackground
import com.alhikmah.smms.domain.repository.FocusBackgroundRepository
import com.alhikmah.smms.server.dto.AuthResponse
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
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json

class FocusBackgroundRoutesTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `focus background defaults, opacity, upload, and delete work`() = testApplication {
        val repository = FakeFocusBackgroundRepository()
        val fixture = TestFixture(focusBackground = repository)
        runBlocking { fixture.seedAdmin() }
        application { smmsApiModule(fixture.api) }
        val client = cookieClient()
        val csrf = login(client)

        val default = client.get("/api/v1/display/focus-background")
        assertEquals(HttpStatusCode.OK, default.status)
        assertTrue(default.bodyAsText().contains("\"opacityPercent\":40"))
        assertTrue(default.bodyAsText().contains("\"panelOpacityPercent\":100"))
        assertTrue(!default.bodyAsText().contains("\"imageUrl\""))

        val opacity = client.put("/api/v1/display/focus-background") {
            header("X-CSRF-Token", csrf)
            contentType(ContentType.Application.Json)
            setBody("""{"opacityPercent":75,"panelOpacityPercent":65}""")
        }
        assertEquals(HttpStatusCode.OK, opacity.status)
        assertTrue(opacity.bodyAsText().contains("\"opacityPercent\":75"))
        assertTrue(opacity.bodyAsText().contains("\"panelOpacityPercent\":65"))

        val upload = client.post("/api/v1/display/focus-background/image") {
            header("X-CSRF-Token", csrf)
            setBody(
                MultiPartFormDataContent(
                    formData {
                        append(
                            "file",
                            byteArrayOf(1, 2, 3, 4),
                            Headers.build {
                                append(HttpHeaders.ContentType, "image/png")
                                append(HttpHeaders.ContentDisposition, "filename=\"focus.png\"")
                            },
                        )
                    },
                ),
            )
        }
        assertEquals(HttpStatusCode.OK, upload.status)
        assertTrue(upload.bodyAsText().contains("\"imageVersion\":1"))
        assertTrue(upload.bodyAsText().contains("/display/focus-background/image"))

        val deleted = client.delete("/api/v1/display/focus-background/image") {
            header("X-CSRF-Token", csrf)
        }
        assertEquals(HttpStatusCode.OK, deleted.status)
        assertTrue(!deleted.bodyAsText().contains("\"imageUrl\""))
    }

    @Test
    fun `focus background endpoints require auth and csrf`() = testApplication {
        val fixture = TestFixture(focusBackground = FakeFocusBackgroundRepository())
        runBlocking { fixture.seedAdmin() }
        application { smmsApiModule(fixture.api) }

        val unauth = cookieClient()
        assertEquals(
            HttpStatusCode.Unauthorized,
            unauth.get("/api/v1/display/focus-background").status,
        )
        login(unauth)
        val noCsrf = unauth.put("/api/v1/display/focus-background") {
            contentType(ContentType.Application.Json)
            setBody("""{"opacityPercent":50,"panelOpacityPercent":60}""")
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

private class FakeFocusBackgroundRepository : FocusBackgroundRepository {
    private val mutableState = MutableStateFlow(FocusBackground())
    override fun observe() = mutableState.asStateFlow()
    override suspend fun get() = mutableState.value

    override suspend fun update(
        opacityPercent: Int,
        panelOpacityPercent: Int,
        adminId: String?,
        ip: String?,
    ): Outcome<FocusBackground> {
        if (opacityPercent !in FocusBackground.MIN_OPACITY..FocusBackground.MAX_OPACITY ||
            panelOpacityPercent !in FocusBackground.MIN_OPACITY..FocusBackground.MAX_OPACITY
        ) {
            return Outcome.Failure(
                com.alhikmah.smms.domain.DomainError.Validation("opacityPercent", "Opacity tidak valid"),
            )
        }
        mutableState.value = mutableState.value.copy(
            opacityPercent = opacityPercent,
            panelOpacityPercent = panelOpacityPercent,
        )
        return Outcome.Success(mutableState.value)
    }

    override suspend fun saveImage(
        bytes: ByteArray,
        adminId: String?,
        ip: String?,
    ): Outcome<FocusBackground> {
        mutableState.value = mutableState.value.copy(
            imageVersion = 1,
            imagePath = "/tmp/focus.png",
        )
        return Outcome.Success(mutableState.value)
    }

    override suspend fun deleteImage(
        adminId: String?,
        ip: String?,
    ): Outcome<FocusBackground> {
        mutableState.value = mutableState.value.copy(imageVersion = null, imagePath = null)
        return Outcome.Success(mutableState.value)
    }
}
