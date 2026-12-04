package com.alhikmah.smms.platform

import android.content.Context
import android.util.Log
import com.alhikmah.smms.BuildConfig
import com.alhikmah.smms.data.db.AppDatabase
import com.alhikmah.smms.server.WebServer
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Manual dependency graph for the single-process SMMS application.
 */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val clock: AppClock = SystemAppClock(ZoneId.of(BuildConfig.DEFAULT_TIMEZONE))

    val database: AppDatabase by lazy { AppDatabase.create(appContext) }

    val networkAddressProvider: NetworkAddressProvider =
        NetworkAddressProvider(appContext, BuildConfig.DEFAULT_SERVER_PORT)

    val webServer: WebServer by lazy { WebServer(appContext, networkAddressProvider) }

    fun warmUp() {
        appScope.launch(Dispatchers.IO) {
            runCatching {
                // Force Room to open and validate the schema early so failures are visible in logcat.
                database.openHelper.writableDatabase
                database.appSettingDao().get("setup.completed")
            }.onFailure {
                Log.e(TAG, "Database warm-up failed", it)
            }
        }
    }

    fun close() {
        networkAddressProvider.close()
        webServer.stop()
        database.close()
        appScope.cancel()
    }

    private companion object {
        const val TAG = "AppContainer"
    }
}
