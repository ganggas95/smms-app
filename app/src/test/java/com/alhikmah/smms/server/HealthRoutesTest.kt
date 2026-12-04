package com.alhikmah.smms.server

import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.server.testing.testApplication
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class HealthRoutesTest {
    @Test
    fun `health endpoint is public and reports version`() = testApplication {
        val fixture = TestFixture()
        application { smmsApiModule(fixture.api) }

        val response = client.get("/api/v1/health")

        assertEquals(HttpStatusCode.OK, response.status)
        val body = response.bodyAsText()
        assertTrue(body.contains("\"status\":\"ok\""), body)
        assertTrue(body.contains("\"version\":\"1.0.0-test\""), body)
    }

    @Test
    fun `setup status is public and starts uninitialized`() = testApplication {
        val fixture = TestFixture()
        application { smmsApiModule(fixture.api) }

        val response = client.get("/api/v1/setup/status")

        assertEquals(HttpStatusCode.OK, response.status)
        assertTrue(response.bodyAsText().contains("\"initialized\":false"))
    }

    @Test
    fun `protected endpoint requires a session`() = testApplication {
        val fixture = TestFixture()
        application { smmsApiModule(fixture.api) }

        val response = client.get("/api/v1/officers")

        assertEquals(HttpStatusCode.Unauthorized, response.status)
        assertTrue(response.bodyAsText().contains("UNAUTHORIZED"))
    }
}
