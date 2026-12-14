package com.alhikmah.smms.platform.time

import com.alhikmah.smms.domain.time.TimeSourceKind
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.time.Instant
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

class SntpTimeSourceTest {
    private val serverTime = Instant.parse("2026-12-13T12:00:00Z").toEpochMilli()

    @Test
    fun `reads a loopback SNTP response`() = runBlocking {
        val server = DatagramSocket(0, InetAddress.getByName("127.0.0.1"))
        val responder = thread(name = "sntp-test-server") {
            runCatching {
                val request = ByteArray(SntpPacket.PACKET_SIZE)
                val packet = DatagramPacket(request, request.size)
                server.receive(packet)

                val response = ByteArray(SntpPacket.PACKET_SIZE)
                response[0] = 0x24
                response[1] = 1
                for (index in 0 until 8) {
                    response[24 + index] = request[40 + index]
                }
                SntpPacket.writeTimestamp(response, 32, serverTime)
                SntpPacket.writeTimestamp(response, 40, serverTime + 1_000L)
                server.send(
                    DatagramPacket(
                        response,
                        response.size,
                        packet.socketAddress,
                    ),
                )
            }
            server.close()
        }

        val source = SntpTimeSource(
            hosts = listOf("127.0.0.1"),
            port = server.localPort,
            timeoutMillis = 2_000,
        )

        val sample = assertNotNull(source.fetch())
        responder.join(3_000)

        assertEquals(TimeSourceKind.NTP, sample.source)
        assertEquals("NTP:127.0.0.1", sample.sourceDetail)
        assertTrue(sample.instant.isAfter(Instant.parse("2026-12-13T11:59:50Z")))
        assertTrue(sample.instant.isBefore(Instant.parse("2026-12-13T12:00:10Z")))
    }

    @Test
    fun `returns null when no server answers`() = runBlocking {
        val silent = DatagramSocket(0, InetAddress.getByName("127.0.0.1"))
        val source = SntpTimeSource(
            hosts = listOf("127.0.0.1"),
            port = silent.localPort,
            timeoutMillis = 200,
        )

        try {
            assertNull(source.fetch())
        } finally {
            silent.close()
        }
    }
}
