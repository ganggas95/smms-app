package com.alhikmah.smms.platform.time

import com.alhikmah.smms.domain.time.TimeSourceKind
import com.alhikmah.smms.domain.time.TimeTrustPolicy
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.time.Instant
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext

/**
 * SNTP client with a small quorum: query independent public servers and use the median result.
 * This is enough to correct a TV whose system clock reset after a power loss.
 */
class SntpTimeSource(
    private val hosts: List<String> = DEFAULT_HOSTS,
    private val port: Int = DEFAULT_PORT,
    private val timeoutMillis: Int = DEFAULT_TIMEOUT_MILLIS,
    private val wallMillis: () -> Long = { System.currentTimeMillis() },
    private val monotonicMillis: () -> Long = { System.nanoTime() / 1_000_000L },
) : TimeSource {
    override suspend fun fetch(): TimeSample? = coroutineScope {
        val samples = hosts
            .map { host -> async { query(host) } }
            .awaitAll()
            .filterNotNull()
        selectBest(samples)
    }

    private suspend fun query(host: String): TimeSample? = withContext(Dispatchers.IO) {
        runCatching { queryBlocking(host) }.getOrNull()
    }

    private fun queryBlocking(host: String): TimeSample? {
        val sendWall = wallMillis()
        val sendMonotonic = monotonicMillis()
        val request = SntpPacket.buildRequest(sendWall)

        return DatagramSocket().use { socket ->
            socket.soTimeout = timeoutMillis
            val address = InetAddress.getByName(host)
            socket.connect(address, port)
            socket.send(DatagramPacket(request, request.size))

            val response = ByteArray(SntpPacket.PACKET_SIZE)
            socket.receive(DatagramPacket(response, response.size))
            val receiveWall = wallMillis()
            val receiveMonotonic = monotonicMillis()

            val parsed = SntpPacket.parseResponse(response, request) ?: return@use null
            // Reject the sample when the system clock moved during the exchange; the offset math
            // assumes a single stable local timeline.
            val wallDelta = receiveWall - sendWall
            val monotonicDelta = receiveMonotonic - sendMonotonic
            if (abs(wallDelta - monotonicDelta) > MAX_WALL_JUMP_MILLIS) return@use null

            val offset = (
                (parsed.receiveEpochMillis - sendWall) +
                    (parsed.transmitEpochMillis - receiveWall)
                ) / 2L
            val serverAtReceive = receiveWall + offset
            val instant = Instant.ofEpochMilli(serverAtReceive)
            if (!TimeTrustPolicy.isSane(instant)) return@use null

            TimeSample(
                instant = instant,
                monotonicMillis = receiveMonotonic,
                source = TimeSourceKind.NTP,
                sourceDetail = "NTP:$host",
                offsetMillis = offset,
            )
        }
    }

    private fun selectBest(samples: List<TimeSample>): TimeSample? {
        if (samples.isEmpty()) return null
        if (samples.size == 1) return samples.first()
        val sorted = samples.sortedBy { it.instant }
        val median = sorted[sorted.size / 2].instant
        return samples.minByOrNull {
            abs(it.instant.toEpochMilli() - median.toEpochMilli())
        }
    }

    companion object {
        val DEFAULT_HOSTS = listOf(
            "id.pool.ntp.org",
            "time.google.com",
            "time.cloudflare.com",
        )
        const val DEFAULT_PORT = 123
        const val DEFAULT_TIMEOUT_MILLIS = 3_000
        private const val MAX_WALL_JUMP_MILLIS = 2_000L
    }
}
