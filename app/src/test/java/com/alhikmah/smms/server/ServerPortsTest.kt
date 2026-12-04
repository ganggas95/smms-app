package com.alhikmah.smms.server

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ServerPortsTest {
    @Test
    fun `picks the first free port in the range`() {
        val selected = ServerPorts.firstFreePort(8080..8090) { it >= 8081 }

        assertEquals(8081, selected)
    }

    @Test
    fun `returns null when every port is busy`() {
        assertNull(ServerPorts.firstFreePort(8080..8082) { false })
    }

    @Test
    fun `does not consider ports outside the range`() {
        val selected = ServerPorts.firstFreePort(8080..8081) { it == 8085 }

        assertNull(selected)
    }
}
