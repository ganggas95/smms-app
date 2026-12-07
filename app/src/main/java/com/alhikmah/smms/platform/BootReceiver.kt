package com.alhikmah.smms.platform

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Settings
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
        // A user-granted "Display over other apps" permission exempts the app from the
        // background-activity-start restriction, which is what lets this fallback open the
        // display on devices that enforce that restriction.
        val overlayGranted = Settings.canDrawOverlays(appContext)
        Log.i(TAG, "Overlay permission granted=$overlayGranted action=$action")
        val display = Intent(appContext, MainActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP,
            )
        }
        val launchAttempt = runCatching { appContext.startActivity(display) }
        launchAttempt.onFailure {
            Log.w(TAG, "System blocked automatic display launch (overlayGranted=$overlayGranted)", it)
        }

        // Also start the server as a fallback. When the display launch succeeds, MainActivity
        // starts it from the foreground; the service start is idempotent either way.
        WebServerService.start(appContext)
    }

    private companion object {
        const val TAG = "BootReceiver"
    }
}
