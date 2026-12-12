package com.alhikmah.smms.domain.power

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class PowerDeviceUrlTest {
    @Test
    fun `adds http to bare ipv4`() {
        assertEquals("http://192.168.1.50", PowerDeviceUrl.normalize("192.168.1.50"))
    }

    @Test
    fun `keeps non default port`() {
        assertEquals("http://192.168.1.50:8000", PowerDeviceUrl.normalize("192.168.1.50:8000"))
    }

    @Test
    fun `drops default port 80`() {
        assertEquals("http://192.168.1.50", PowerDeviceUrl.normalize("http://192.168.1.50:80"))
    }

    @Test
    fun `accepts trailing slash and upper case scheme`() {
        assertEquals("http://192.168.1.50", PowerDeviceUrl.normalize("HTTP://192.168.1.50/"))
    }

    @Test
    fun `accepts local hostname`() {
        assertEquals("http://esp32.local", PowerDeviceUrl.normalize("esp32.local"))
    }

    @Test
    fun `accepts single label hostname`() {
        assertEquals("http://smms-amp", PowerDeviceUrl.normalize("smms-amp"))
    }

    @Test
    fun `accepts private ranges`() {
        assertEquals("http://10.0.0.2", PowerDeviceUrl.normalize("10.0.0.2"))
        assertEquals("http://172.16.5.4", PowerDeviceUrl.normalize("172.16.5.4"))
        assertEquals("http://172.31.5.4", PowerDeviceUrl.normalize("172.31.5.4"))
        assertEquals("http://169.254.10.20", PowerDeviceUrl.normalize("169.254.10.20"))
    }

    @Test
    fun `rejects https`() {
        assertFailsWith<IllegalArgumentException> {
            PowerDeviceUrl.normalize("https://192.168.1.50")
        }
    }

    @Test
    fun `rejects public ipv4`() {
        assertFailsWith<IllegalArgumentException> {
            PowerDeviceUrl.normalize("8.8.8.8")
        }
        assertFailsWith<IllegalArgumentException> {
            PowerDeviceUrl.normalize("172.32.0.1")
        }
    }

    @Test
    fun `rejects public domain`() {
        assertFailsWith<IllegalArgumentException> {
            PowerDeviceUrl.normalize("evil.example.com")
        }
    }

    @Test
    fun `rejects ipv6`() {
        assertFailsWith<IllegalArgumentException> {
            PowerDeviceUrl.normalize("http://[::1]")
        }
    }

    @Test
    fun `rejects path query and user info`() {
        assertFailsWith<IllegalArgumentException> {
            PowerDeviceUrl.normalize("192.168.1.50/admin")
        }
        assertFailsWith<IllegalArgumentException> {
            PowerDeviceUrl.normalize("http://192.168.1.50/?x=1")
        }
        assertFailsWith<IllegalArgumentException> {
            PowerDeviceUrl.normalize("http://user:pass@192.168.1.50")
        }
    }

    @Test
    fun `rejects invalid port`() {
        assertFailsWith<IllegalArgumentException> {
            PowerDeviceUrl.normalize("192.168.1.50:0")
        }
        assertFailsWith<IllegalArgumentException> {
            PowerDeviceUrl.normalize("192.168.1.50:70000")
        }
    }

    @Test
    fun `rejects blank url`() {
        assertFailsWith<IllegalArgumentException> { PowerDeviceUrl.normalize("   ") }
    }
}
