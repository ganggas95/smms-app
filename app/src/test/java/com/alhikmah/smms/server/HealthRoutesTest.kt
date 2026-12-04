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
    fun `health endpoint returns ok and version`() = testApplication {
        application {
            smmsApiModule(
                version = "1.0.0-test",
                networkUrl = { "http://192.168.1.20:8080" },
                qrPng = { null },
            )
        }

        val response = client.get("/api/v1/health")

        assertEquals(HttpStatusCode.OK, response.status)
        val body = response.bodyAsText()
        assertTrue(body.contains("\"status\":\"ok\""), body)
        assertTrue(body.contains("\"version\":\"1.0.0-test\""), body)
    }

    @Test
    fun `qr is unavailable when no LAN address is known`() = testApplication {
        application {
            smmsApiModule(
                version = "1.0.0-test",
                networkUrl = { null },
                qrPng = { null },
            )
        }

        val response = client.get("/api/v1/system/qr.png")

        assertEquals(HttpStatusCode.ServiceUnavailable, response.status)
        assertTrue(response.bodyAsText().contains("NETWORK_UNAVAILABLE"))
    }

    @Test
    fun `unknown api route is not served by dashboard fallback`() = testApplication {
        application {
            smmsApiModule("1.0.0-test", { null }, { null })
            dashboardRoutes { path -> if (path == "index.html") "<html>ok</html>".toByteArray() else null }
        }

        val response = client.get("/api/v1/unknown")

        assertEquals(HttpStatusCode.NotFound, response.status)
    }
}
