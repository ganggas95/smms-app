package com.alhikmah.smms.platform

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlin.test.Test
import kotlin.test.assertTrue
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class OverlayPermissionManifestTest {
    @Test
    fun declaresSystemAlertWindowForSpecialAppAccess() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val requested = context.packageManager.getPackageInfo(
            context.packageName,
            PackageManager.GET_PERMISSIONS,
        ).requestedPermissions.orEmpty()

        assertTrue(
            Manifest.permission.SYSTEM_ALERT_WINDOW in requested,
            "SMMS must declare SYSTEM_ALERT_WINDOW to appear in Special app access",
        )
    }
}
