package com.alhikmah.smms.platform

import android.content.Context
import android.util.Log
import com.alhikmah.smms.BuildConfig
import com.alhikmah.smms.data.db.AppDatabase
import com.alhikmah.smms.data.db.DatabaseGate
import com.alhikmah.smms.data.repository.AuditWriter
import com.alhikmah.smms.data.repository.DatabaseSeeder
import com.alhikmah.smms.data.repository.RoomAdminRepository
import com.alhikmah.smms.data.repository.RoomAnnouncementRepository
import com.alhikmah.smms.data.repository.RoomAssignmentRepository
import com.alhikmah.smms.data.repository.RoomAuditRepository
import com.alhikmah.smms.data.repository.RoomDisplayConfigRepository
import com.alhikmah.smms.data.repository.RoomFridayRepository
import com.alhikmah.smms.data.repository.RoomIqamahRepository
import com.alhikmah.smms.data.repository.RoomMosqueRepository
import com.alhikmah.smms.data.repository.RoomOfficerRepository
import com.alhikmah.smms.data.repository.RoomPrayerRepository
import com.alhikmah.smms.data.repository.RoomSessionRepository
import com.alhikmah.smms.data.repository.RoomSettingsRepository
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

    val databaseGate: DatabaseGate = DatabaseGate()

    val auditWriter: AuditWriter by lazy { AuditWriter(database.auditLogDao(), clock) }

    val mosqueRepository: RoomMosqueRepository by lazy {
        RoomMosqueRepository(database, clock, auditWriter)
    }
    val prayerRepository: RoomPrayerRepository by lazy {
        RoomPrayerRepository(database, clock, auditWriter)
    }
    val iqamahRepository: RoomIqamahRepository by lazy {
        RoomIqamahRepository(database, clock, auditWriter)
    }
    val officerRepository: RoomOfficerRepository by lazy {
        RoomOfficerRepository(database, clock, auditWriter)
    }
    val assignmentRepository: RoomAssignmentRepository by lazy {
        RoomAssignmentRepository(database, clock, auditWriter)
    }
    val fridayRepository: RoomFridayRepository by lazy {
        RoomFridayRepository(database, clock, auditWriter)
    }
    val announcementRepository: RoomAnnouncementRepository by lazy {
        RoomAnnouncementRepository(database, clock, auditWriter)
    }
    val displayConfigRepository: RoomDisplayConfigRepository by lazy {
        RoomDisplayConfigRepository(database, clock, auditWriter)
    }
    val settingsRepository: RoomSettingsRepository by lazy {
        RoomSettingsRepository(database, clock)
    }
    val adminRepository: RoomAdminRepository by lazy {
        RoomAdminRepository(database, clock, auditWriter)
    }
    val sessionRepository: RoomSessionRepository by lazy {
        RoomSessionRepository(database)
    }
    val auditRepository: RoomAuditRepository by lazy {
        RoomAuditRepository(database, clock)
    }

    private val seeder: DatabaseSeeder by lazy {
        DatabaseSeeder(database, clock, BuildConfig.DEFAULT_TIMEZONE)
    }

    val networkAddressProvider: NetworkAddressProvider =
        NetworkAddressProvider(appContext, BuildConfig.DEFAULT_SERVER_PORT)

    val webServer: WebServer by lazy { WebServer(appContext, networkAddressProvider) }

    fun warmUp() {
        appScope.launch(Dispatchers.IO) {
            runCatching {
                // Force Room to open, run migrations, and seed first-run defaults early so
                // failures are visible in logcat instead of during the first dashboard request.
                database.openHelper.writableDatabase
                seeder.seedIfNeeded()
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
