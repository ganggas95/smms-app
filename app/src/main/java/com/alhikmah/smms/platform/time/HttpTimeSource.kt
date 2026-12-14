package com.alhikmah.smms.platform.time

import com.alhikmah.smms.domain.time.TimeSourceKind
import com.alhikmah.smms.domain.time.TimeTrustPolicy
import java.net.HttpURLConnection
import java.net.URI
import java.time.Instant
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Last-resort network time source that reads the HTTP `Date` header. HTTPS is attempted first; the
 * plain HTTP endpoints are used only when TLS fails because the device clock is far off. Endpoints
 * are captive-portal probes that return 204 without redirecting, so a hotel/router portal cannot
 * inject an arbitrary date.
 */
class HttpTimeSource(
    private val urls: List<String> = DEFAULT_URLS,
    private val timeoutMillis: Int = DEFAULT_TIMEOUT_MILLIS,
    private val wallMillis: () -> Long = { System.currentTimeMillis() },
    private val monotonicMillis: () -> Long = { System.nanoTime() / 1_000_000L },
) : TimeSource {
    override suspend fun fetch(): TimeSample? = withContext(Dispatchers.IO) {
        urls.firstNotNullOfOrNull { url ->
            runCatching { queryBlocking(url) }.getOrNull()
        }
    }

    private fun queryBlocking(urlString: String): TimeSample? {
        val uri = URI.create(urlString)
        val connection = (uri.toURL().openConnection() as? HttpURLConnection) ?: return null
        try {
            connection.connectTimeout = timeoutMillis
            connection.readTimeout = timeoutMillis
            connection.instanceFollowRedirects = false
            connection.useCaches = false
            connection.requestMethod = "GET"
            connection.setRequestProperty("User-Agent", "SMMS-TimeSync/1.0")

            val sendMonotonic = monotonicMillis()
            val sendWall = wallMillis()
            if (connection.responseCode != HttpURLConnection.HTTP_NO_CONTENT) return null
            val receiveWall = wallMillis()
            val receiveMonotonic = monotonicMillis()

            val header = connection.getHeaderField("Date")
            val parsed = parseHttpDateHeader(header) ?: return null

            val roundTrip = (receiveMonotonic - sendMonotonic).coerceAtLeast(0L)
            val instant = parsed.plusMillis(roundTrip / 2)
            if (!TimeTrustPolicy.isSane(instant)) return null

            return TimeSample(
                instant = instant,
                monotonicMillis = receiveMonotonic,
                source = TimeSourceKind.HTTP,
                sourceDetail = "HTTP:${uri.host}",
                offsetMillis = instant.toEpochMilli() - receiveWall,
            )
        } finally {
            connection.disconnect()
        }
    }

    companion object {
        val DEFAULT_URLS = listOf(
            "https://www.google.com/generate_204",
            "https://cp.cloudflare.com/generate_204",
            "http://connectivitycheck.gstatic.com/generate_204",
            "http://cp.cloudflare.com/generate_204",
        )
        const val DEFAULT_TIMEOUT_MILLIS = 3_000
    }
}

internal fun parseHttpDateHeader(header: String?): Instant? {
    val value = header?.trim().orEmpty()
    if (value.isEmpty()) return null
    return runCatching {
        Instant.from(DateTimeFormatter.RFC_1123_DATE_TIME.parse(value))
    }.getOrNull()
}
