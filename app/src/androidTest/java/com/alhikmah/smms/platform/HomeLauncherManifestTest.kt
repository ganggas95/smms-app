package com.alhikmah.smms.platform

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlin.test.Test
import kotlin.test.assertTrue
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class HomeLauncherManifestTest {
    @Test
    fun `main activity is a home launcher candidate`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val candidates = context.packageManager.queryIntentActivities(
            homeIntent,
            PackageManager.MATCH_ALL,
        )

        assertTrue(candidates.any { it.activityInfo.packageName == context.packageName })
    }
}
