package com.alhikmah.smms.server

import com.alhikmah.smms.domain.Outcome
import com.alhikmah.smms.domain.time.TimeInfo
import com.alhikmah.smms.domain.time.TimeSourceKind
import com.alhikmah.smms.domain.time.TimeSync
import com.alhikmah.smms.domain.time.TimeTrust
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
import kotlinx.serialization.json.Json

class SystemRoutesTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `status exposes clock trust and server uptime`() = testApplication {
        val fixture = TestFixture()
        fixture.clock.info = TimeInfo(
            trust = TimeTrust.INVALID,
            source = TimeSourceKind.NTP,
            sourceDetail = "NTP:time.test",
            lastSyncEpochMillis = 1_765_000_000_000L,
            lastError = "Jam perangkat mundur",
        )
        runBlocking { fixture.seedAdmin() }
        application { smmsApiModule(fixture.api) }
        val client = cookieClient()
        login(client)

        val response = client.get("/api/v1/system/status")

        assertEquals(HttpStatusCode.OK, response.status)
        val body = response.bodyAsText()
        assertTrue(body.contains("\"clockWarning\":true"), body)
        assertTrue(body.contains("\"timeTrust\":\"INVALID\""), body)
        assertTrue(body.contains("\"timeSource\":\"NTP:time.test\""), body)
        assertTrue(body.contains("\"lastTimeSyncAt\":1765000000000"), body)
        assertTrue(body.contains("\"uptimeSeconds\":120"), body)
    }

    @Test
    fun `status without a time sync service still works`() = testApplication {
        val fixture = TestFixture()
        runBlocking { fixture.seedAdmin() }
        application { smmsApiModule(fixture.api) }
        val client = cookieClient()
        login(client)

        val response = client.get("/api/v1/system/status")

        assertEquals(HttpStatusCode.OK, response.status)
        assertTrue(response.bodyAsText().contains("\"clockWarning\":false"))
    }

    @Test
    fun `manual time endpoint applies the administrator value and audits it`() = testApplication {
        val timeSync = FakeTimeSync()
        val fixture = TestFixture(timeSync = timeSync)
        runBlocking { fixture.seedAdmin() }
        application { smmsApiModule(fixture.api) }
        val client = cookieClient()
        val csrf = login(client)

        val response = client.post("/api/v1/system/time") {
            header("X-CSRF-Token", csrf)
            contentType(ContentType.Application.Json)
            setBody("""{"epochMillis":1765600000000}""")
        }

        assertEquals(HttpStatusCode.OK, response.status)
        assertEquals(1_765_600_000_000L, timeSync.manualEpoch)
        assertTrue(response.bodyAsText().contains("\"trust\":\"TRUSTED\""))
    }

    @Test
    fun `automatic time sync endpoint forces a refresh`() = testApplication {
        val timeSync = FakeTimeSync()
        val fixture = TestFixture(timeSync = timeSync)
        runBlocking { fixture.seedAdmin() }
        application { smmsApiModule(fixture.api) }
        val client = cookieClient()
        val csrf = login(client)

        val response = client.post("/api/v1/system/time/sync") {
            header("X-CSRF-Token", csrf)
        }

        assertEquals(HttpStatusCode.OK, response.status)
        assertEquals(1, timeSync.syncCalls)
        assertEquals(true, timeSync.forced)
    }

    @Test
    fun `time endpoints reject requests without a session`() = testApplication {
        val fixture = TestFixture(timeSync = FakeTimeSync())
        application { smmsApiModule(fixture.api) }
        val client = cookieClient()

        val response = client.post("/api/v1/system/time/sync")

        assertEquals(HttpStatusCode.Unauthorized, response.status)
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

    private class FakeTimeSync : TimeSync {
        var syncCalls: Int = 0
            private set
        var forced: Boolean? = null
            private set
        var manualEpoch: Long? = null
            private set

        override suspend fun syncNow(force: Boolean): Outcome<TimeInfo> {
            syncCalls += 1
            forced = force
            return Outcome.Success(
                TimeInfo(
                    trust = TimeTrust.TRUSTED,
                    source = TimeSourceKind.NTP,
                    sourceDetail = "NTP:time.test",
                    lastSyncEpochMillis = 1_765_600_000_000L,
                ),
            )
        }

        override suspend fun applyManualTime(
            epochMillis: Long,
            adminId: String?,
            ip: String?,
        ): Outcome<TimeInfo> {
            manualEpoch = epochMillis
            return Outcome.Success(
                TimeInfo(
                    trust = TimeTrust.TRUSTED,
                    source = TimeSourceKind.MANUAL,
                    sourceDetail = "Dashboard",
                    lastSyncEpochMillis = epochMillis,
                ),
            )
        }
    }
}
