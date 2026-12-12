package com.alhikmah.smms.platform

import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import com.alhikmah.smms.BuildConfig
import com.alhikmah.smms.data.db.AppDatabase
import com.alhikmah.smms.data.db.DatabaseGate
import com.alhikmah.smms.data.backup.BackupServiceImpl
import com.alhikmah.smms.data.repository.AuditWriter
import com.alhikmah.smms.data.repository.DatabaseSeeder
import com.alhikmah.smms.data.repository.DisplayBackgroundRepositoryImpl
import com.alhikmah.smms.data.repository.FocusBackgroundRepositoryImpl
import com.alhikmah.smms.data.repository.MediaFileStore
import com.alhikmah.smms.data.repository.RoomAdminRepository
import com.alhikmah.smms.data.repository.RoomAnnouncementRepository
import com.alhikmah.smms.data.repository.RoomAssignmentRepository
import com.alhikmah.smms.data.repository.RoomAuditRepository
import com.alhikmah.smms.data.repository.RoomDisplayConfigRepository
import com.alhikmah.smms.data.repository.RoomInspirationRepository
import com.alhikmah.smms.data.repository.RoomMediaRepository
import com.alhikmah.smms.data.repository.RoomFridayRepository
import com.alhikmah.smms.data.repository.RoomIqamahRepository
import com.alhikmah.smms.data.repository.RoomMosqueRepository
import com.alhikmah.smms.data.repository.RoomOfficerRepository
import com.alhikmah.smms.data.repository.RoomPrayerRepository
import com.alhikmah.smms.data.repository.RoomRamadhanRepository
import com.alhikmah.smms.data.repository.RoomSessionRepository
import com.alhikmah.smms.data.repository.RoomSettingsRepository
import com.alhikmah.smms.data.remote.Esp32PowerClient
import com.alhikmah.smms.domain.power.PowerDeviceClient
import com.alhikmah.smms.domain.power.PowerSwitchService
import com.alhikmah.smms.security.PasswordHasher
import com.alhikmah.smms.server.SmmsApi
import com.alhikmah.smms.server.WebServer
import com.alhikmah.smms.server.security.AuthService
import com.alhikmah.smms.server.security.CsrfService
import com.alhikmah.smms.server.security.IpAllowlist
import com.alhikmah.smms.server.security.LoginRateLimiter
import com.alhikmah.smms.platform.display.FocusPreviewControllerImpl
import com.alhikmah.smms.platform.media.TvMediaController
import com.alhikmah.smms.server.security.SetupPinManager
import com.alhikmah.smms.sync.EquranSyncService
import com.alhikmah.smms.sync.SyncScheduler
import com.alhikmah.smms.sync.WorkManagerSyncScheduler
import com.alhikmah.smms.sync.provider.equran.EquranScheduleProvider
import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import io.ktor.client.plugins.HttpTimeout
import java.io.File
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

    private val startedAtMillis: Long = clock.nowMillis()

    val database: AppDatabase by lazy { AppDatabase.create(appContext) }

    val databaseGate: DatabaseGate = DatabaseGate()

    val auditWriter: AuditWriter by lazy { AuditWriter(database.auditLogDao(), clock) }

    val mosqueRepository: RoomMosqueRepository by lazy {
        RoomMosqueRepository(
            database = database,
            clock = clock,
            audit = auditWriter,
            logoDirectory = File(appContext.filesDir, "logo"),
        )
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
    val ramadhanRepository: RoomRamadhanRepository by lazy {
        RoomRamadhanRepository(database, clock, auditWriter)
    }
    val announcementRepository: RoomAnnouncementRepository by lazy {
        RoomAnnouncementRepository(database, clock, auditWriter)
    }
    val displayConfigRepository: RoomDisplayConfigRepository by lazy {
        RoomDisplayConfigRepository(database, clock, auditWriter)
    }
    val inspirationRepository: RoomInspirationRepository by lazy {
        RoomInspirationRepository(database, clock, auditWriter)
    }
    val mediaFileStore: MediaFileStore by lazy {
        MediaFileStore(File(appContext.filesDir, "media"))
    }
    val mediaRepository: RoomMediaRepository by lazy {
        RoomMediaRepository(database, mediaFileStore, clock, auditWriter)
    }
    val displayBackgroundRepository: DisplayBackgroundRepositoryImpl by lazy {
        DisplayBackgroundRepositoryImpl(
            database = database,
            directory = File(appContext.filesDir, "display"),
            clock = clock,
            audit = auditWriter,
        )
    }
    val focusBackgroundRepository: FocusBackgroundRepositoryImpl by lazy {
        FocusBackgroundRepositoryImpl(
            database = database,
            directory = File(appContext.filesDir, "display"),
            clock = clock,
            audit = auditWriter,
        )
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

    val passwordHasher: PasswordHasher = PasswordHasher()

    val setupPinManager: SetupPinManager by lazy {
        SetupPinManager(settingsRepository, passwordHasher)
    }

    val authService: AuthService by lazy {
        AuthService(
            admins = adminRepository,
            sessions = sessionRepository,
            settings = settingsRepository,
            setupPin = setupPinManager,
            hasher = passwordHasher,
            audit = auditRepository,
            clock = clock,
            rateLimiter = LoginRateLimiter(clock),
        )
    }

    val csrfService: CsrfService = CsrfService()

    val ipAllowlist: IpAllowlist = IpAllowlist()

    val httpClient: HttpClient by lazy {
        HttpClient(CIO) {
            expectSuccess = false
            install(HttpTimeout) {
                requestTimeoutMillis = 20_000
                connectTimeoutMillis = 10_000
                socketTimeoutMillis = 20_000
            }
        }
    }

    val scheduleProvider: EquranScheduleProvider by lazy {
        EquranScheduleProvider(httpClient)
    }

    val syncScheduler: SyncScheduler by lazy {
        WorkManagerSyncScheduler(appContext)
    }

    val backupService: BackupServiceImpl by lazy {
        BackupServiceImpl(
            database = database,
            filesDir = appContext.filesDir,
            cacheDir = appContext.cacheDir,
            clock = clock,
            audit = auditWriter,
            databaseGate = databaseGate,
            appVersion = BuildConfig.VERSION_NAME,
        )
    }

    val syncService: EquranSyncService by lazy {
        EquranSyncService(
            database = database,
            provider = scheduleProvider,
            settings = settingsRepository,
            mosques = mosqueRepository,
            clock = clock,
            audit = auditRepository,
            scheduler = syncScheduler,
        )
    }


    val mediaController: TvMediaController by lazy { TvMediaController(appContext) }

    val powerDeviceClient: PowerDeviceClient by lazy { Esp32PowerClient(httpClient) }

    val powerSwitchService: PowerSwitchService by lazy {
        PowerSwitchService(
            settings = settingsRepository,
            client = powerDeviceClient,
            clock = clock,
        )
    }

    val focusPreviewController: FocusPreviewControllerImpl by lazy {
        FocusPreviewControllerImpl(clock = clock, scope = appScope)
    }

    val smmsApi: SmmsApi by lazy {
        SmmsApi(
            version = BuildConfig.VERSION_NAME,
            networkUrl = { networkAddressProvider.state.value.url },
            networkIp = { networkAddressProvider.state.value.ipAddress },
            networkPort = { networkAddressProvider.state.value.port },
            networkConnected = { networkAddressProvider.state.value.connected },
            homeLauncher = { isHomeLauncher() },
            qrPng = { url -> com.alhikmah.smms.platform.QrCodeGenerator.png(url) },
            auth = authService,
            setupPin = setupPinManager,
            csrf = csrfService,
            ipAllowlist = ipAllowlist,
            mosques = mosqueRepository,
            prayers = prayerRepository,
            iqamah = iqamahRepository,
            officers = officerRepository,
            assignments = assignmentRepository,
            friday = fridayRepository,
            ramadhan = ramadhanRepository,
            announcements = announcementRepository,
            display = displayConfigRepository,
            background = displayBackgroundRepository,
            focusBackground = focusBackgroundRepository,
            focusPreview = focusPreviewController,
            inspirations = inspirationRepository,
            media = mediaRepository,
            audioPreview = mediaController,
            backup = backupService,
            settings = settingsRepository,
            sync = syncService,
            power = powerSwitchService,
            admins = adminRepository,
            audit = auditRepository,
            clock = clock,
            startedAtMillis = startedAtMillis,
        )
    }


    val networkAddressProvider: NetworkAddressProvider =
        NetworkAddressProvider(appContext, BuildConfig.DEFAULT_SERVER_PORT)

    val webServer: WebServer by lazy {
        WebServer(appContext, networkAddressProvider, smmsApi)
    }

    private fun isHomeLauncher(): Boolean = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roleManager = appContext.getSystemService(RoleManager::class.java)
            if (roleManager?.isRoleAvailable(RoleManager.ROLE_HOME) == true) {
                return@runCatching roleManager.isRoleHeld(RoleManager.ROLE_HOME)
            }
        }
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val resolved = appContext.packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
        resolved?.activityInfo?.packageName == appContext.packageName
    }.getOrDefault(false)

    fun warmUp() {
        appScope.launch(Dispatchers.IO) {
            runCatching {
                // Force Room to open, run migrations, and seed first-run defaults early so
                // failures are visible in logcat instead of during the first dashboard request.
                database.openHelper.writableDatabase
                seeder.seedIfNeeded()
                seeder.ensureContentDefaults()
                setupPinManager.initialize()
                val syncConfig = syncService.config()
                syncScheduler.update(syncConfig.isEquran && syncConfig.autoSync)
                database.appSettingDao().get("setup.completed")
            }.onFailure {
                Log.e(TAG, "Database warm-up failed", it)
            }
        }
    }

    fun close() {
        networkAddressProvider.close()
        webServer.stop()
        mediaController.close()
        httpClient.close()
        database.close()
        appScope.cancel()
    }

    private companion object {
        const val TAG = "AppContainer"
    }
}
