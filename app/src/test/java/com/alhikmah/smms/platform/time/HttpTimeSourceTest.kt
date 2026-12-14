package com.alhikmah.smms.platform.time

import com.alhikmah.smms.domain.time.TimeSourceKind
import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.time.Instant
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

class HttpTimeSourceTest {
    private val fixedInstant = Instant.parse("2026-12-13T12:00:00Z")

    @Test
    fun `parses the RFC 1123 date header`() {
        assertEquals(
            fixedInstant,
            parseHttpDateHeader("Sun, 13 Dec 2026 12:00:00 GMT"),
        )
        assertNull(parseHttpDateHeader(null))
        assertNull(parseHttpDateHeader("not a date"))
    }

    @Test
    fun `reads the date header from a captive portal probe`() = runBlocking {
        val before = Instant.now()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/generate_204") { exchange ->
            exchange.responseHeaders.set("Date", format(Instant.now()))
            exchange.sendResponseHeaders(204, -1)
            exchange.close()
        }
        server.start()
        try {
            val source = HttpTimeSource(
                urls = listOf("http://127.0.0.1:${server.address.port}/generate_204"),
                timeoutMillis = 2_000,
            )

            val sample = assertNotNull(source.fetch())

            assertEquals(TimeSourceKind.HTTP, sample.source)
            assertEquals("HTTP:127.0.0.1", sample.sourceDetail)
            assertTrue(sample.instant.isAfter(before.minusSeconds(30)))
            assertTrue(sample.instant.isBefore(before.plusSeconds(30)))
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun `rejects a response without the expected status`() = runBlocking {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/generate_204") { exchange ->
            exchange.responseHeaders.set("Date", format(Instant.now()))
            exchange.sendResponseHeaders(200, -1)
            exchange.close()
        }
        server.start()
        try {
            val source = HttpTimeSource(
                urls = listOf("http://127.0.0.1:${server.address.port}/generate_204"),
                timeoutMillis = 2_000,
            )

            assertNull(source.fetch())
        } finally {
            server.stop(0)
        }
    }

    private fun format(instant: Instant): String =
        DateTimeFormatter.RFC_1123_DATE_TIME.format(
            ZonedDateTime.ofInstant(instant, ZoneOffset.UTC),
        )
}
