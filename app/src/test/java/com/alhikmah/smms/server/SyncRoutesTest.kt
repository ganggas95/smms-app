package com.alhikmah.smms.server

import com.alhikmah.smms.server.dto.AuthResponse
import com.alhikmah.smms.sync.model.SyncCandidate
import com.alhikmah.smms.sync.model.SyncCandidateKind
import com.alhikmah.smms.sync.model.SyncFetchResult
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
import java.time.LocalDate
import java.time.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json

class SyncRoutesTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `sync status and location proxies require auth`() = testApplication {
        val fixture = TestFixture()
        runBlocking { fixture.seedAdmin() }
        application { smmsApiModule(fixture.api) }
        val client = cookieClient()
        val csrf = login(client)

        val status = client.get("/api/v1/sync/status")
        assertEquals(HttpStatusCode.OK, status.status)
        assertTrue(status.bodyAsText().contains("attribution"))

        val provinces = client.get("/api/v1/sync/equran/provinces")
        assertEquals(HttpStatusCode.OK, provinces.status)
        assertTrue(provinces.bodyAsText().contains("Sulawesi Selatan"))

        val cities = client.post("/api/v1/sync/equran/kabkota") {
            header("X-CSRF-Token", csrf)
            contentType(ContentType.Application.Json)
            setBody("""{"province":"Sulawesi Selatan"}""")
        }
        assertEquals(HttpStatusCode.OK, cities.status)
        assertTrue(cities.bodyAsText().contains("Kota Makassar"))
    }

    @Test
    fun `sync config saves provider and location`() = testApplication {
        val fixture = TestFixture()
        runBlocking { fixture.seedAdmin() }
        application { smmsApiModule(fixture.api) }
        val client = cookieClient()
        val csrf = login(client)

        val response = client.put("/api/v1/sync/config") {
            header("X-CSRF-Token", csrf)
            contentType(ContentType.Application.Json)
            setBody(
                """
                {"provider":"EQURAN","province":"Sulawesi Selatan","kabkota":"Kota Makassar",
                 "autoSync":true,"autoApproveNew":false,"acceptSource":true}
                """.trimIndent(),
            )
        }

        assertEquals(HttpStatusCode.OK, response.status)
        assertTrue(response.bodyAsText().contains("\"provider\":\"EQURAN\""))
        assertEquals("EQURAN", fixture.sync.currentConfig.provider)
        assertTrue(fixture.sync.currentConfig.termsAcceptedAt != null)
    }

    @Test
    fun `fetch and preview expose candidates`() = testApplication {
        val fixture = TestFixture()
        runBlocking { fixture.seedAdmin() }
        fixture.sync.lastFetch = SyncFetchResult(
            months = listOf("2026-12", "2027-01"),
            newCount = 2,
            updateCount = 0,
            conflictCount = 1,
            pendingCount = 3,
            usedCacheCount = 0,
        )
        fixture.sync.previewItems = mutableListOf(
            SyncCandidate(
                id = "c1",
                date = LocalDate.of(2026, 12, 5),
                prayer = com.alhikmah.smms.domain.model.PrayerName.SUBUH,
                oldTime = null,
                newTime = LocalTime.parse("04:45"),
                oldSource = null,
                kind = SyncCandidateKind.NEW,
            ),
        )
        application { smmsApiModule(fixture.api) }
        val client = cookieClient()
        val csrf = login(client)

        val fetch = client.post("/api/v1/sync/schedules") {
            header("X-CSRF-Token", csrf)
            contentType(ContentType.Application.Json)
            setBody("""{"monthsAhead":1,"forceRefresh":false}""")
        }
        assertEquals(HttpStatusCode.OK, fetch.status)
        assertTrue(fetch.bodyAsText().contains("\"newCount\":2"))

        val preview = client.get("/api/v1/sync/preview")
        assertEquals(HttpStatusCode.OK, preview.status)
        assertTrue(preview.bodyAsText().contains("\"kind\":\"NEW\""))
    }

    @Test
    fun `approve and reject candidates`() = testApplication {
        val fixture = TestFixture()
        runBlocking { fixture.seedAdmin() }
        application { smmsApiModule(fixture.api) }
        val client = cookieClient()
        val csrf = login(client)

        val approve = client.post("/api/v1/sync/approve") {
            header("X-CSRF-Token", csrf)
            contentType(ContentType.Application.Json)
            setBody("""{"candidateIds":["c1","c2"],"confirmConflicts":false}""")
        }
        assertEquals(HttpStatusCode.OK, approve.status)
        assertTrue(approve.bodyAsText().contains("\"applied\":2"))

        val reject = client.post("/api/v1/sync/reject") {
            header("X-CSRF-Token", csrf)
            contentType(ContentType.Application.Json)
            setBody("""{"candidateIds":["c3"]}""")
        }
        assertEquals(HttpStatusCode.NoContent, reject.status)
    }

    @Test
    fun `sync mutation requires csrf`() = testApplication {
        val fixture = TestFixture()
        runBlocking { fixture.seedAdmin() }
        application { smmsApiModule(fixture.api) }
        val client = cookieClient()
        login(client)

        val response = client.put("/api/v1/sync/config") {
            contentType(ContentType.Application.Json)
            setBody("""{"provider":"NONE"}""")
        }

        assertEquals(HttpStatusCode.Forbidden, response.status)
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
