package com.alhikmah.smms.sync

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.alhikmah.smms.data.db.AppDatabase
import com.alhikmah.smms.data.db.entity.MosqueEntity
import com.alhikmah.smms.data.db.entity.PrayerScheduleEntity
import com.alhikmah.smms.data.repository.AuditWriter
import com.alhikmah.smms.data.repository.RoomAuditRepository
import com.alhikmah.smms.data.repository.RoomMosqueRepository
import com.alhikmah.smms.data.repository.RoomSettingsRepository
import com.alhikmah.smms.domain.Outcome
import com.alhikmah.smms.domain.model.AuxiliaryTimeName
import com.alhikmah.smms.domain.model.PrayerName
import com.alhikmah.smms.platform.AppClock
import com.alhikmah.smms.sync.model.ProviderDay
import com.alhikmah.smms.sync.model.ProviderMonth
import com.alhikmah.smms.sync.model.SyncCandidateKind
import com.alhikmah.smms.sync.model.SyncConfig
import com.alhikmah.smms.sync.provider.PrayerScheduleProvider
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class EquranSyncServiceTest {
    private lateinit var database: AppDatabase
    private lateinit var provider: FakeProvider
    private lateinit var service: EquranSyncService
    private lateinit var clock: FixedClock

    private val zone = ZoneId.of("Asia/Makassar")
    private val date = LocalDate.of(2026, 12, 5)

    @Before
    fun setUp() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        clock = FixedClock(Instant.parse("2026-12-05T00:00:00Z"))
        val auditWriter = AuditWriter(database.auditLogDao(), clock)
        val mosques = RoomMosqueRepository(
            database,
            clock,
            auditWriter,
            logoDirectory = File(context.filesDir, "logo"),
        )
        val settings = RoomSettingsRepository(database, clock)
        val audit = RoomAuditRepository(database, clock)
        database.mosqueDao().upsert(
            MosqueEntity(name = "Masjid Uji", timezone = "Asia/Makassar", createdAt = 1, updatedAt = 1),
        )
        provider = FakeProvider(month(2026, 12))
        service = EquranSyncService(
            database = database,
            provider = provider,
            settings = settings,
            mosques = mosques,
            clock = clock,
            audit = audit,
            scheduler = null,
        )
        val saved = service.saveConfig(
            SyncConfig(
                provider = SyncConfig.PROVIDER_EQURAN,
                province = "Sulawesi Selatan",
                kabkota = "Kota Makassar",
                autoSync = false,
                autoApproveNew = false,
            ),
            acceptSource = true,
        )
        assertTrue(saved is Outcome.Success)
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun fetchStagesPreviewAndApprove() = runBlocking {
        val fetch = assertIs<Outcome.Success<com.alhikmah.smms.sync.model.SyncFetchResult>>(
            service.fetchAndStage(forceRefresh = false, monthsAhead = 0),
        )
        assertEquals(16, fetch.value.newCount)
        assertEquals(0, fetch.value.conflictCount)
        assertEquals(16, fetch.value.pendingCount)

        val preview = service.preview()
        assertEquals(16, preview.size)
        assertTrue(preview.all { it.kind == SyncCandidateKind.NEW })

        val apply = assertIs<Outcome.Success<com.alhikmah.smms.sync.model.SyncApplyResult>>(
            service.approve(preview.map { it.id }, confirmConflicts = false),
        )
        assertEquals(16, apply.value.applied)
        assertEquals(0, apply.value.pending)

        val rows = database.prayerScheduleDao().getBetween(
            date.toString(),
            date.plusDays(1).toString(),
        )
        assertEquals(10, rows.size)
        assertTrue(rows.all { it.source == "SYNC" })
        val auxiliaryRows = database.auxiliaryTimeDao().getBetween(
            date.toString(),
            date.plusDays(1).toString(),
        )
        assertEquals(6, auxiliaryRows.size)
        assertTrue(auxiliaryRows.all { it.source == "SYNC" })
        assertTrue(database.auditLogDao().count() >= 17)
    }

    @Test
    fun manualConflictRequiresConfirmation() = runBlocking {
        database.prayerScheduleDao().upsert(
            PrayerScheduleEntity(
                id = "manual-subuh",
                prayerDate = date.toString(),
                prayerName = PrayerName.SUBUH.id,
                prayerTime = "04:40",
                source = "MANUAL",
                isApproved = true,
                createdAt = 1,
                updatedAt = 1,
            ),
        )

        val fetch = assertIs<Outcome.Success<com.alhikmah.smms.sync.model.SyncFetchResult>>(
            service.fetchAndStage(forceRefresh = true, monthsAhead = 0),
        )
        assertEquals(1, fetch.value.conflictCount)
        assertEquals(15, fetch.value.newCount)

        val conflict = service.preview().first { it.kind == SyncCandidateKind.CONFLICT }
        val refused = assertIs<Outcome.Failure>(
            service.approve(listOf(conflict.id), confirmConflicts = false),
        )
        assertEquals("CONFLICT_REQUIRES_CONFIRMATION", refused.error.code)

        val accepted = assertIs<Outcome.Success<com.alhikmah.smms.sync.model.SyncApplyResult>>(
            service.approve(listOf(conflict.id), confirmConflicts = true),
        )
        assertEquals(1, accepted.value.applied)

        val row = database.prayerScheduleDao().find(date.toString(), PrayerName.SUBUH.id)
        assertEquals("04:45", row?.prayerTime)
        assertEquals("SYNC", row?.source)
        assertTrue(database.auditLogDao().count() > 2)
    }

    @Test
    fun secondFetchUsesCacheAndDoesNotDuplicateLocalRows() = runBlocking {
        service.fetchAndStage(forceRefresh = false, monthsAhead = 0)
        val firstCallCount = provider.monthCalls
        val second = assertIs<Outcome.Success<com.alhikmah.smms.sync.model.SyncFetchResult>>(
            service.fetchAndStage(forceRefresh = false, monthsAhead = 0),
        )

        assertEquals(firstCallCount, provider.monthCalls)
        assertEquals(1, second.value.usedCacheCount)
        assertEquals(0, database.prayerScheduleDao().getBetween(
            date.toString(),
            date.plusDays(1).toString(),
        ).size) // belum di-approve
        assertEquals(16, second.value.pendingCount)
    }

    @Test
    fun timezoneMismatchIsRejected() = runBlocking {
        val mismatch = assertIs<Outcome.Failure>(
            service.saveConfig(
                SyncConfig(
                    provider = SyncConfig.PROVIDER_EQURAN,
                    province = "DKI Jakarta",
                    kabkota = "Kota Jakarta",
                    autoSync = false,
                ),
                acceptSource = true,
            ),
        )

        assertEquals("TIMEZONE_MISMATCH", mismatch.error.code)
    }

    private fun month(year: Int, month: Int): ProviderMonth {
        val yearMonth = YearMonth.of(year, month)
        val start = yearMonth.atDay(5)
        val days = (0L..1L).map { offset ->
            val day = start.plusDays(offset)
            ProviderDay(
                date = day,
                times = mapOf(
                    PrayerName.SUBUH to LocalTime.parse("04:45"),
                    PrayerName.ZUHUR to LocalTime.parse("12:05"),
                    PrayerName.ASAR to LocalTime.parse("15:20"),
                    PrayerName.MAGRIB to LocalTime.parse("18:05"),
                    PrayerName.ISYA to LocalTime.parse("19:15"),
                ),
                auxiliaryTimes = mapOf(
                    AuxiliaryTimeName.IMSAK to LocalTime.parse("04:08"),
                    AuxiliaryTimeName.TERBIT to LocalTime.parse("05:36"),
                    AuxiliaryTimeName.DHUHA to LocalTime.parse("06:05"),
                ),
            )
        }
        return ProviderMonth(
            province = "Sulawesi Selatan",
            kabkota = "Kota Makassar",
            yearMonth = yearMonth,
            days = days,
            rawJson = """{"code":200}""",
        )
    }

    private class FakeProvider(private val month: ProviderMonth) : PrayerScheduleProvider {
        override val id = "equran"
        override val displayName = "EQuran.id"
        override val attribution = "Sumber data: EQuran.id"
        var monthCalls = 0

        override suspend fun provinces(): Outcome<List<String>> =
            Outcome.Success(listOf("Sulawesi Selatan"))

        override suspend fun cities(province: String): Outcome<List<String>> =
            Outcome.Success(listOf("Kota Makassar"))

        override suspend fun month(
            province: String,
            kabkota: String,
            yearMonth: YearMonth,
        ): Outcome<ProviderMonth> {
            monthCalls++
            return Outcome.Success(month)
        }

        override fun parseMonth(
            payload: String,
            province: String,
            kabkota: String,
            yearMonth: YearMonth,
        ): Outcome<ProviderMonth> = Outcome.Success(month)
    }

    private class FixedClock(private val instant: Instant) : AppClock {
        override fun now(): Instant = instant
        override fun zone(): ZoneId = ZoneId.of("Asia/Makassar")
    }
}
