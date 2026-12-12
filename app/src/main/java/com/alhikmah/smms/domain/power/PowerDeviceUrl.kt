package com.alhikmah.smms.domain.power

import java.net.URI
import java.net.URISyntaxException

/**
 * Normalisasi dan validasi alamat perangkat ESP32.
 *
 * Perangkat hanya memakai HTTP biasa di LAN, sehingga alamat dibatasi ke IPv4 privat,
 * hostname satu label, atau nama berakhiran `.local`. Pembatasan ini mencegah dashboard
 * dipakai sebagai proxy SSRF ke alamat internet.
 */
object PowerDeviceUrl {
    private const val MAX_LENGTH = 200
    private val LABEL = Regex("[a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?")

    /**
     * @return alamat kanonik `http://host` atau `http://host:port`.
     * @throws IllegalArgumentException dengan pesan Indonesia bila tidak valid.
     */
    fun normalize(raw: String): String {
        val trimmed = raw.trim()
        require(trimmed.isNotEmpty()) { "Alamat perangkat wajib diisi" }
        require(trimmed.length <= MAX_LENGTH) { "Alamat perangkat terlalu panjang" }
        require(!trimmed.any { it.isWhitespace() }) { "Alamat perangkat tidak boleh mengandung spasi" }
        require(!trimmed.contains("://") || trimmed.startsWith("http://", ignoreCase = true)) {
            "Hanya alamat http:// yang didukung (ESP32 memakai HTTP biasa)"
        }

        val candidate = if (trimmed.contains("://")) trimmed else "http://$trimmed"
        val uri = try {
            URI(candidate)
        } catch (_: URISyntaxException) {
            throw IllegalArgumentException("Alamat perangkat tidak valid")
        }

        require(uri.scheme?.equals("http", ignoreCase = true) == true) {
            "Hanya alamat http:// yang didukung (ESP32 memakai HTTP biasa)"
        }
        require(uri.userInfo == null) { "Alamat tidak boleh berisi user/password" }
        require(uri.rawQuery == null && uri.rawFragment == null) {
            "Alamat perangkat tidak boleh berisi query atau fragment"
        }
        val path = uri.path.orEmpty()
        require(path.isEmpty() || path == "/") { "Alamat perangkat tidak boleh berisi path" }

        val host = uri.host ?: throw IllegalArgumentException("Host perangkat tidak valid")
        require(isAllowedHost(host)) {
            "Gunakan alamat IPv4 privat (mis. 192.168.1.50) atau nama .local"
        }

        val canonicalHost = canonicalHost(host)
        val port = uri.port
        if (port != -1) {
            require(port in 1..65535) { "Port harus 1–65535" }
        }
        return if (port == -1 || port == 80) {
            "http://$canonicalHost"
        } else {
            "http://$canonicalHost:$port"
        }
    }

    private fun isAllowedHost(host: String): Boolean {
        if (host.any { it == ':' }) return false // IPv6 tidak didukung di v1
        val lower = host.lowercase()
        val ipv4 = parsePrivateIpv4(lower)
        if (ipv4 != null) return true
        if (lower.contains('.')) {
            if (!lower.endsWith(".local")) return false
            val labels = lower.removeSuffix(".local").split('.')
            return labels.isNotEmpty() && labels.all { LABEL.matches(it) }
        }
        return LABEL.matches(lower)
    }

    private fun canonicalHost(host: String): String {
        val lower = host.lowercase()
        val octets = parsePrivateIpv4(lower) ?: return lower
        return octets.joinToString(".")
    }

    /** @return octet IPv4 bila host privat, selain itu null. */
    private fun parsePrivateIpv4(host: String): List<Int>? {
        val parts = host.split('.')
        if (parts.size != 4) return null
        val octets = parts.map { part ->
            if (part.isEmpty()) return null
            part.toIntOrNull() ?: return null
        }
        if (octets.any { it !in 0..255 }) return null
        val first = octets[0]
        val second = octets[1]
        val private = first == 10 ||
            (first == 172 && second in 16..31) ||
            (first == 192 && second == 168) ||
            (first == 169 && second == 254) ||
            first == 127
        return if (private) octets else null
    }
}
