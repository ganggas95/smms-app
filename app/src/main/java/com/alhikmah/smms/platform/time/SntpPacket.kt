package com.alhikmah.smms.platform.time

import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Minimal SNTPv4 request/response codec. NTP timestamps are seconds since 1900 with a 32-bit
 * fraction; SMMS only needs millisecond precision for prayer schedules.
 */
object SntpPacket {
    const val PACKET_SIZE = 48
    private const val NTP_EPOCH_OFFSET_SECONDS = 2_208_988_800L
    private const val MODE_OFFSET = 0
    private const val STRATUM_OFFSET = 1
    private const val ORIGINATE_OFFSET = 24
    private const val RECEIVE_OFFSET = 32
    private const val TRANSMIT_OFFSET = 40
    private const val MAX_STRATUM = 15

    data class Response(
        val receiveEpochMillis: Long,
        val transmitEpochMillis: Long,
        val stratum: Int,
    )

    fun buildRequest(transmitEpochMillis: Long): ByteArray {
        val packet = ByteArray(PACKET_SIZE)
        // LI = 0, VN = 4, Mode = 3 (client)
        packet[MODE_OFFSET] = 0x23
        writeTimestamp(packet, TRANSMIT_OFFSET, transmitEpochMillis)
        return packet
    }

    fun parseResponse(packet: ByteArray, request: ByteArray): Response? {
        if (packet.size < PACKET_SIZE || request.size < PACKET_SIZE) return null
        val mode = packet[MODE_OFFSET].toInt() and 0x07
        val version = (packet[MODE_OFFSET].toInt() shr 3) and 0x07
        if (mode != 4 || version < 3) return null
        val stratum = packet[STRATUM_OFFSET].toInt() and 0xFF
        if (stratum !in 1..MAX_STRATUM) return null
        if (!originateMatches(packet, request)) return null

        val receive = readTimestamp(packet, RECEIVE_OFFSET)
        val transmit = readTimestamp(packet, TRANSMIT_OFFSET)
        if (isZeroTimestamp(packet, RECEIVE_OFFSET) ||
            isZeroTimestamp(packet, TRANSMIT_OFFSET) ||
            receive <= 0L ||
            transmit <= 0L
        ) {
            return null
        }
        return Response(
            receiveEpochMillis = receive,
            transmitEpochMillis = transmit,
            stratum = stratum,
        )
    }

    fun readTimestamp(packet: ByteArray, offset: Int): Long {
        val buffer = ByteBuffer.wrap(packet).order(ByteOrder.BIG_ENDIAN)
        val seconds = buffer.getInt(offset).toLong() and 0xFFFF_FFFFL
        val fraction = buffer.getInt(offset + 4).toLong() and 0xFFFF_FFFFL
        // Wrap into NTP era 1 after 2036. Current builds are far from that boundary.
        val adjustedSeconds = if (seconds < NTP_EPOCH_OFFSET_SECONDS) {
            seconds + (1L shl 32)
        } else {
            seconds
        }
        val millis = (adjustedSeconds - NTP_EPOCH_OFFSET_SECONDS) * 1_000L
        return millis + (fraction * 1_000L / 0x1_0000_0000L)
    }

    fun writeTimestamp(packet: ByteArray, offset: Int, epochMillis: Long) {
        val seconds = epochMillis / 1_000L + NTP_EPOCH_OFFSET_SECONDS
        val fraction = ((epochMillis % 1_000L) shl 32) / 1_000L
        val buffer = ByteBuffer.wrap(packet).order(ByteOrder.BIG_ENDIAN)
        buffer.putInt(offset, (seconds and 0xFFFF_FFFFL).toInt())
        buffer.putInt(offset + 4, (fraction and 0xFFFF_FFFFL).toInt())
    }

    private fun originateMatches(packet: ByteArray, request: ByteArray): Boolean {
        for (index in 0 until 8) {
            if (packet[ORIGINATE_OFFSET + index] != request[TRANSMIT_OFFSET + index]) {
                return false
            }
        }
        return true
    }

    private fun isZeroTimestamp(packet: ByteArray, offset: Int): Boolean {
        for (index in 0 until 8) {
            if (packet[offset + index] != 0.toByte()) return false
        }
        return true
    }
}
