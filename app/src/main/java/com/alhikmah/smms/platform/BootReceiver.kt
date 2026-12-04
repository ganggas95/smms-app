package com.alhikmah.smms.platform

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.alhikmah.smms.server.WebServerService

/**
 * Best-effort server restart after reboot. Android TV OEMs differ in whether background
 * foreground-service starts are allowed at boot, so failure is logged and ignored.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_BOOT_COMPLETED) return
        Log.i(TAG, "Boot completed, starting SMMS server")
        WebServerService.start(context)
    }

    private companion object {
        const val TAG = "BootReceiver"
    }
}
