package com.alhikmah.smms.platform

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BootActionPolicyTest {
    @Test
    fun `all supported boot actions are recognized`() {
        assertTrue(BootActionPolicy.isBootAction(BootActionPolicy.ACTION_BOOT_COMPLETED))
        assertTrue(BootActionPolicy.isBootAction(BootActionPolicy.ACTION_MY_PACKAGE_REPLACED))
        assertTrue(BootActionPolicy.isBootAction(BootActionPolicy.ACTION_QUICKBOOT_POWERON))
        assertTrue(BootActionPolicy.isBootAction(BootActionPolicy.ACTION_HTC_QUICKBOOT_POWERON))
    }

    @Test
    fun `unrelated actions are ignored`() {
        assertFalse(BootActionPolicy.isBootAction(null))
        assertFalse(BootActionPolicy.isBootAction("android.intent.action.TIME_SET"))
    }
}
