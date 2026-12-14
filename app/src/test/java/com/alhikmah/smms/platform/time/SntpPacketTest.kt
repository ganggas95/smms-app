package com.alhikmah.smms.platform.time

import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class SntpPacketTest {
    private val clientMillis = Instant.parse("2026-12-13T12:00:00Z").toEpochMilli()
    private val receiveMillis = Instant.parse("2026-12-13T12:00:01Z").toEpochMilli()
    private val transmitMillis = Instant.parse("2026-12-13T12:00:02.500Z").toEpochMilli()

    @Test
    fun `request is a v4 client packet carrying the transmit time`() {
        val request = SntpPacket.buildRequest(clientMillis)

        assertEquals(SntpPacket.PACKET_SIZE, request.size)
        assertEquals(0x23, request[0].toInt() and 0xFF)
        assertEquals(clientMillis, SntpPacket.readTimestamp(request, 40))
    }

    @Test
    fun `parses a valid server response`() {
        val request = SntpPacket.buildRequest(clientMillis)
        val response = responseFor(request)

        val parsed = assertNotNull(SntpPacket.parseResponse(response, request))

        assertEquals(receiveMillis, parsed.receiveEpochMillis)
        assertEquals(transmitMillis, parsed.transmitEpochMillis)
        assertEquals(1, parsed.stratum)
    }

    @Test
    fun `rejects a response with a different originate timestamp`() {
        val request = SntpPacket.buildRequest(clientMillis)
        val response = responseFor(request)
        response[24] = (response[24].toInt() xor 0x01).toByte()

        assertNull(SntpPacket.parseResponse(response, request))
    }

    @Test
    fun `rejects wrong mode and stratum`() {
        val request = SntpPacket.buildRequest(clientMillis)
        val wrongMode = responseFor(request).also { it[0] = 0x23 }
        assertNull(SntpPacket.parseResponse(wrongMode, request))

        val wrongStratum = responseFor(request).also { it[1] = 0 }
        assertNull(SntpPacket.parseResponse(wrongStratum, request))
    }

    @Test
    fun `rejects truncated and zero transmit timestamps`() {
        val request = SntpPacket.buildRequest(clientMillis)
        assertNull(SntpPacket.parseResponse(ByteArray(20), request))

        val zeroTransmit = responseFor(request).also {
            for (index in 40 until 48) it[index] = 0
        }
        assertNull(SntpPacket.parseResponse(zeroTransmit, request))
    }

    @Test
    fun `timestamp conversion keeps millisecond precision`() {
        val packet = ByteArray(SntpPacket.PACKET_SIZE)
        SntpPacket.writeTimestamp(packet, 40, transmitMillis)

        assertEquals(transmitMillis, SntpPacket.readTimestamp(packet, 40))
    }

    private fun responseFor(request: ByteArray): ByteArray {
        val response = ByteArray(SntpPacket.PACKET_SIZE)
        response[0] = 0x24 // LI 0, VN 4, Mode 4 (server)
        response[1] = 1 // stratum 1
        for (index in 0 until 8) {
            response[24 + index] = request[40 + index]
        }
        SntpPacket.writeTimestamp(response, 32, receiveMillis)
        SntpPacket.writeTimestamp(response, 40, transmitMillis)
        return response
    }
}
