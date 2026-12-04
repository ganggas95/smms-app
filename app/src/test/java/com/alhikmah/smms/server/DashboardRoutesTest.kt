package com.alhikmah.smms.server

import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.testing.testApplication
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class DashboardRoutesTest {
    private val assets = mapOf(
        "index.html" to "<html><body>SMMS</body></html>".toByteArray(),
        "assets/app.js" to "console.log('smms');".toByteArray(),
        "assets/app.css" to "body{color:#fff}".toByteArray(),
    )

    @Test
    fun `root serves index with no store cache`() = testApplication {
        application { dashboardRoutes { assets[it] } }

        val response = client.get("/")

        assertEquals(HttpStatusCode.OK, response.status)
        assertEquals("no-store", response.headers[HttpHeaders.CacheControl])
        assertTrue(response.bodyAsText().contains("SMMS"))
    }

    @Test
    fun `hashed assets get correct content type and immutable cache`() = testApplication {
        application { dashboardRoutes { assets[it] } }

        val js = client.get("/assets/app.js")
        val css = client.get("/assets/app.css")

        assertEquals(HttpStatusCode.OK, js.status)
        assertEquals(HttpStatusCode.OK, css.status)
        assertNotNull(js.headers[HttpHeaders.ContentType])
        assertTrue(js.headers[HttpHeaders.ContentType]!!.contains("javascript"))
        assertTrue(js.headers[HttpHeaders.CacheControl]!!.contains("immutable"))
        assertTrue(css.headers[HttpHeaders.ContentType]!!.contains("text/css"))
    }

    @Test
    fun `spa route falls back to index html`() = testApplication {
        application { dashboardRoutes { assets[it] } }

        val response = client.get("/prayers")

        assertEquals(HttpStatusCode.OK, response.status)
        assertEquals("no-store", response.headers[HttpHeaders.CacheControl])
        assertTrue(response.bodyAsText().contains("SMMS"))
    }

    @Test
    fun `missing asset outside index returns 404`() = testApplication {
        application { dashboardRoutes { assets[it] } }

        val response = client.get("/assets/missing.js")

        assertEquals(HttpStatusCode.NotFound, response.status)
    }

    @Test
    fun `missing dashboard bundle still returns a helpful placeholder`() = testApplication {
        application { dashboardRoutes { null } }

        val response = client.get("/")

        assertEquals(HttpStatusCode.OK, response.status)
        assertTrue(response.bodyAsText().contains("/api/v1/health"))
    }

    @Test
    fun `path traversal is rejected`() = testApplication {
        application { dashboardRoutes { assets[it] } }

        val response = client.get("/assets/..%2F..%2Fsecret.txt")

        assertEquals(HttpStatusCode.NotFound, response.status)
    }
}
