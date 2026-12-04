package com.alhikmah.smms.server.security

import java.net.InetAddress

/**
 * Allows loopback, RFC1918/private IPv4, IPv6 link-local, and IPv6 unique-local addresses.
 * Public addresses are rejected unless the policy is extended later.
 */
class IpAllowlist {
    fun isAllowed(remoteAddress: String?): Boolean {
        val raw = remoteAddress?.trim()?.takeIf { it.isNotEmpty() } ?: return false
        val normalized = if (raw.startsWith("::ffff:", ignoreCase = true)) raw.substring(7) else raw
        val address = runCatching { InetAddress.getByName(normalized) }.getOrNull() ?: return false
        return address.isLoopbackAddress ||
            address.isSiteLocalAddress ||
            address.isLinkLocalAddress ||
            isUniqueLocalIpv6(address)
    }

    private fun isUniqueLocalIpv6(address: InetAddress): Boolean {
        val bytes = address.address
        return bytes.size == 16 && (bytes[0].toInt() and 0xFE) == 0xFC
    }
}
