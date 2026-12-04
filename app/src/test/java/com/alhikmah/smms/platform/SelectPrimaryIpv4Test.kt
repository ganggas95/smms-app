package com.alhikmah.smms.platform

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SelectPrimaryIpv4Test {
    @Test
    fun `prefers wlan or ethernet interfaces`() {
        val candidates = listOf(
            Ipv4Candidate("rmnet0", "10.0.0.4", isUp = true, isLoopback = false),
            Ipv4Candidate("wlan0", "192.168.1.20", isUp = true, isLoopback = false),
        )

        assertEquals("192.168.1.20", selectPrimaryIpv4(candidates))
    }

    @Test
    fun `skips loopback and down interfaces`() {
        val candidates = listOf(
            Ipv4Candidate("lo", "127.0.0.1", isUp = true, isLoopback = true),
            Ipv4Candidate("wlan0", "192.168.1.21", isUp = false, isLoopback = false),
            Ipv4Candidate("eth0", "192.168.1.22", isUp = true, isLoopback = false),
        )

        assertEquals("192.168.1.22", selectPrimaryIpv4(candidates))
    }

    @Test
    fun `returns null when no usable address exists`() {
        val candidates = listOf(
            Ipv4Candidate("lo", "127.0.0.1", isUp = true, isLoopback = true),
        )

        assertNull(selectPrimaryIpv4(candidates))
    }

    @Test
    fun `falls back to any usable interface`() {
        val candidates = listOf(
            Ipv4Candidate("usb0", "192.168.42.2", isUp = true, isLoopback = false),
        )

        assertEquals("192.168.42.2", selectPrimaryIpv4(candidates))
    }
}
