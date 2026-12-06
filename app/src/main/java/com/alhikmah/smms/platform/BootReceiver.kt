package com.alhikmah.smms.platform

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.alhikmah.smms.MainActivity
import com.alhikmah.smms.server.WebServerService

/**
 * Best-effort fallback after reboot or app update. Android 10+ restricts background activity
 * starts, so the reliable signage path is SMMS as the TV's Home app; this receiver keeps the
 * server and display attempt alive for devices where the OEM still allows it.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action
        if (!BootActionPolicy.isBootAction(action)) return
        Log.i(TAG, "Boot action received: $action")

        val appContext = context.applicationContext
        val display = Intent(appContext, MainActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP,
            )
        }
        val launchAttempt = runCatching { appContext.startActivity(display) }
        launchAttempt.onFailure {
            Log.w(TAG, "System blocked automatic display launch", it)
        }

        // Also start the server as a fallback. When the display launch succeeds, MainActivity
        // starts it from the foreground; the service start is idempotent either way.
        WebServerService.start(appContext)
    }

    private companion object {
        const val TAG = "BootReceiver"
    }
}
