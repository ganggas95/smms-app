package com.alhikmah.smms.data.repository

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.alhikmah.smms.data.db.AppDatabase
import com.alhikmah.smms.domain.Outcome
import com.alhikmah.smms.domain.model.AdminAccount
import com.alhikmah.smms.domain.model.AdminSession
import com.alhikmah.smms.domain.model.Announcement
import com.alhikmah.smms.domain.model.FridayRole
import com.alhikmah.smms.domain.model.FridayService
import com.alhikmah.smms.domain.model.IqamahRule
import com.alhikmah.smms.domain.model.Officer
import com.alhikmah.smms.domain.model.OfficerAssignment
import com.alhikmah.smms.domain.model.OfficerCategory
import com.alhikmah.smms.domain.model.PrayerName
import com.alhikmah.smms.domain.model.PrayerSchedule
import com.alhikmah.smms.domain.model.PrayerSource
import com.alhikmah.smms.domain.model.RamadhanConfig
import com.alhikmah.smms.domain.model.RamadhanRole
import com.alhikmah.smms.domain.settings.AppSettingKeys
import com.alhikmah.smms.platform.AppClock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RepositoryTest {
    private lateinit var database: AppDatabase
    private lateinit var clock: AppClock
    private lateinit var audit: AuditWriter
    private lateinit var officers: RoomOfficerRepository
    private lateinit var prayers: RoomPrayerRepository
    private lateinit var assignments: RoomAssignmentRepository
    private lateinit var announcements: RoomAnnouncementRepository
    private lateinit var friday: RoomFridayRepository
    private lateinit var ramadhan: RoomRamadhanRepository
    private lateinit var displayConfigs: RoomDisplayConfigRepository
    private lateinit var settings: RoomSettingsRepository
    private lateinit var admins: RoomAdminRepository
    private lateinit var sessions: RoomSessionRepository

    private val date = LocalDate.of(2026, 12, 5)
    private val nowMillis = 1_800_000_000_000L

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        clock = FixedClock(Instant.ofEpochMilli(nowMillis))
        audit = AuditWriter(database.auditLogDao(), clock)
        officers = RoomOfficerRepository(database, clock, audit)
        prayers = RoomPrayerRepository(database, clock, audit)
        assignments = RoomAssignmentRepository(database, clock, audit)
        announcements = RoomAnnouncementRepository(database, clock, audit)
        friday = RoomFridayRepository(database, clock, audit)
        ramadhan = RoomRamadhanRepository(database, clock, audit)
        displayConfigs = RoomDisplayConfigRepository(database, clock, audit)
        settings = RoomSettingsRepository(database, clock)
        admins = RoomAdminRepository(database, clock, audit)
        sessions = RoomSessionRepository(database)
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun seederIsIdempotentAndCreatesDefaults() = runBlocking {
        val seeder = DatabaseSeeder(database, clock, "Asia/Makassar")
        seeder.seedIfNeeded()
        seeder.seedIfNeeded()

        assertEquals(5, database.iqamahDao().getRules().size)
        assertEquals(4, database.displayConfigDao().getAll().size)
        assertNotNull(database.mosqueDao().get("default"))
        assertEquals("false", settings.get(AppSettingKeys.SETUP_COMPLETED))
        assertTrue(database.prayerScheduleDao().getByDate("2026-12-05").isEmpty())
        assertEquals(0, database.auditLogDao().count())
    }

    @Test
    fun duplicatePrayerForSameDateIsRejected() = runBlocking {
        val first = PrayerSchedule(
            id = "p1",
            date = date,
            prayer = PrayerName.SUBUH,
            time = LocalTime.parse("04:45"),
            source = PrayerSource.MANUAL,
        )
        val second = first.copy(id = "p2", time = LocalTime.parse("04:50"))

        assertIs<Outcome.Success<PrayerSchedule>>(prayers.upsert(first))
        val failure = assertIs<Outcome.Failure>(prayers.upsert(second))

        assertEquals("DUPLICATE", failure.error.code)
        assertTrue(database.auditLogDao().count() >= 1)
    }

    @Test
    fun inactiveOfficerCannotBeAssigned() = runBlocking {
        val officer = createOfficer("Ustaz Ahmad")
        officers.archive(officer.id)

        val result = assignments.save(
            OfficerAssignment(
                id = "",
                date = date,
                prayer = PrayerName.SUBUH,
                imamId = officer.id,
            ),
        )

        val failure = assertIs<Outcome.Failure>(result)
        assertEquals("INACTIVE_OFFICER", failure.error.code)
    }

    @Test
    fun assignmentRequiresAtLeastOneOfficer() = runBlocking {
        val failure = assertIs<Outcome.Failure>(
            assignments.save(
                OfficerAssignment(id = "", date = date, prayer = PrayerName.ZUHUR),
            ),
        )

        assertEquals("VALIDATION_ERROR", failure.error.code)
    }

    @Test
    fun duplicateAssignmentIsRejected() = runBlocking {
        val imam = createOfficer("Imam Satu")
        val muazin = createOfficer("Muazin Satu")
        val first = OfficerAssignment(
            id = "as1",
            date = date,
            prayer = PrayerName.SUBUH,
            imamId = imam.id,
            muazinId = muazin.id,
        )
        assertIs<Outcome.Success<OfficerAssignment>>(assignments.save(first))

        val second = first.copy(id = "as2", imamId = muazin.id)
        val failure = assertIs<Outcome.Failure>(assignments.save(second))

        assertEquals("DUPLICATE", failure.error.code)
    }

    @Test
    fun announcementVisibilityUsesHalfOpenWindow() = runBlocking {
        val active = announcement("Aktif", startAt = nowMillis - 1_000, endAt = nowMillis + 1_000)
        val expired = announcement("Kedaluwarsa", startAt = nowMillis - 2_000, endAt = nowMillis)
        val future = announcement("Mendatang", startAt = nowMillis + 1_000)
        val inactive = announcement("Nonaktif", startAt = nowMillis - 1_000).copy(isActive = false)

        listOf(active, expired, future, inactive).forEach { announcement ->
            assertIs<Outcome.Success<Announcement>>(announcements.create(announcement))
        }

        val visible = announcements.activeNow(nowMillis)

        assertEquals(listOf("Aktif"), visible.map { it.title })
    }

    @Test
    fun fridayServiceStoresRolesAndRejectsInactiveOfficers() = runBlocking {
        val khatib = createOfficer("Khatib Satu")
        val imam = createOfficer("Imam Satu")
        val service = FridayService(id = "", date = date, khutbahTopic = "Sabar")
        val saved = assertIs<Outcome.Success<FridayService>>(
            friday.save(
                service,
                mapOf(FridayRole.KHATIB to khatib.id, FridayRole.IMAM to imam.id),
            ),
        )

        val stored = friday.getAssignments(saved.value.id)
        assertEquals(2, stored.size)
        assertEquals(setOf(FridayRole.KHATIB, FridayRole.IMAM), stored.map { it.role }.toSet())

        officers.archive(imam.id)
        val failure = assertIs<Outcome.Failure>(
            friday.save(
                saved.value.copy(notes = "Revisi"),
                mapOf(FridayRole.IMAM to imam.id),
            ),
        )
        assertEquals("INACTIVE_OFFICER", failure.error.code)
    }

    @Test
    fun displayConfigAndIqamahUpdatesArePersisted() = runBlocking {
        val seeder = DatabaseSeeder(database, clock, "Asia/Makassar")
        seeder.seedIfNeeded()
        val configs = displayConfigs.getAll()
        assertEquals(4, configs.size)
        val updated = assertIs<Outcome.Success<List<com.alhikmah.smms.domain.model.DisplayConfig>>>(
            displayConfigs.updateAll(configs.map { it.copy(durationSeconds = 25) }),
        )
        assertEquals(4, updated.value.size)
        assertTrue(updated.value.all { it.durationSeconds == 25 })

        val iqamah = RoomIqamahRepository(database, clock, audit)
        assertIs<Outcome.Success<IqamahRule>>(
            iqamah.updateRule(IqamahRule(PrayerName.SUBUH, 25)),
        )
        assertEquals(25, iqamah.getRules().first { it.prayer == PrayerName.SUBUH }.intervalMinutes)
    }

    @Test
    fun adminAndSessionLifecycle() = runBlocking {
        val admin = assertIs<Outcome.Success<AdminAccount>>(
            admins.create(
                AdminAccount(
                    id = "admin-1",
                    username = "takmir",
                    passwordHash = "hash",
                    isActive = true,
                    createdAt = 0,
                    updatedAt = 0,
                    lastLoginAt = null,
                ),
            ),
        )
        assertEquals(1, admins.count())
        assertNotNull(admins.findByUsername("takmir"))

        val session = AdminSession(
            tokenHash = "token-hash",
            adminId = admin.value.id,
            createdAt = nowMillis,
            expiresAt = nowMillis + 60_000,
            lastSeenAt = nowMillis,
            ip = "192.168.1.10",
            userAgent = "test",
        )
        assertIs<Outcome.Success<AdminSession>>(sessions.insert(session))
        assertNotNull(sessions.findByHash("token-hash"))
        sessions.deleteExpired(nowMillis + 120_000)
        assertTrue(sessions.findByHash("token-hash") == null)
    }

    @Test
    fun ramadhanConfigAndMonthlyOfficersRoundTrip() = runBlocking {
        val officer = createOfficer("Ustaz Ramadhan")
        val firstNight = LocalDate.of(2027, 2, 17)
        val config = RamadhanConfig(
            firstNightDate = firstNight,
            nights = 30,
            imsakOffsetMinutes = 10,
        )
        assertIs<Outcome.Success<RamadhanConfig>>(ramadhan.updateConfig(config))
        assertEquals(firstNight, ramadhan.getConfig().firstNightDate)

        val saved = ramadhan.replaceOfficers(
            mapOf((firstNight to RamadhanRole.IMAM) to officer.id),
        )
        assertIs<Outcome.Success<*>>(saved)
        val officersForNight = ramadhan.getOfficers()
        assertEquals(1, officersForNight.size)
        assertEquals(RamadhanRole.IMAM, officersForNight.single().role)
        assertEquals(officer.id, officersForNight.single().officerId)

        val outsideRange = ramadhan.replaceOfficers(
            mapOf((firstNight.plusDays(40) to RamadhanRole.IMAM) to officer.id),
        )
        assertIs<Outcome.Failure>(outsideRange)
        assertEquals(1, ramadhan.getOfficers().size)
    }

    private suspend fun createOfficer(name: String): Officer {
        val result = officers.create(
            Officer(id = "", name = name, category = OfficerCategory.IMAM),
        )
        return assertIs<Outcome.Success<Officer>>(result).value
    }

    private fun announcement(title: String, startAt: Long, endAt: Long? = null): Announcement =
        Announcement(
            id = "",
            title = title,
            content = "Isi pengumuman",
            priority = 10,
            startAt = startAt,
            endAt = endAt,
        )

    private class FixedClock(private val fixed: Instant) : AppClock {
        override fun now(): Instant = fixed
        override fun zone(): ZoneId = ZoneId.of("Asia/Makassar")
    }
}
