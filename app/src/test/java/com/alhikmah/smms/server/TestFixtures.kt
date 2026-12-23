package com.alhikmah.smms.server

import com.alhikmah.smms.domain.DomainError
import com.alhikmah.smms.domain.backup.BackupInfo
import com.alhikmah.smms.domain.backup.BackupService
import com.alhikmah.smms.domain.backup.RestoreResult
import com.alhikmah.smms.domain.Outcome
import com.alhikmah.smms.domain.display.FocusPreviewController
import com.alhikmah.smms.domain.display.NoopFocusPreviewController
import com.alhikmah.smms.domain.media.AudioPreviewPlayer
import com.alhikmah.smms.domain.model.FocusBackground
import com.alhikmah.smms.domain.repository.FocusBackgroundRepository
import com.alhikmah.smms.domain.repository.NoopFocusBackgroundRepository
import com.alhikmah.smms.domain.media.NoopAudioPreviewPlayer
import com.alhikmah.smms.domain.model.AdminAccount
import com.alhikmah.smms.domain.model.AdminSession
import com.alhikmah.smms.domain.model.Announcement
import com.alhikmah.smms.domain.model.AudioEvent
import com.alhikmah.smms.domain.model.AudioMarker
import com.alhikmah.smms.domain.model.AudioMarkerSlot
import com.alhikmah.smms.domain.model.AudioPriorityEvent
import com.alhikmah.smms.domain.model.AuxiliaryTime
import com.alhikmah.smms.domain.model.InspirationItem
import com.alhikmah.smms.domain.model.MediaAsset
import com.alhikmah.smms.domain.model.MediaCategory
import com.alhikmah.smms.domain.model.MediaKind
import com.alhikmah.smms.domain.model.MediaSlide
import com.alhikmah.smms.domain.model.MediaSourceType
import com.alhikmah.smms.domain.model.PrayerName
import com.alhikmah.smms.domain.model.AuditEntry
import com.alhikmah.smms.domain.model.BackgroundMode
import com.alhikmah.smms.domain.model.DisplayBackground
import com.alhikmah.smms.domain.model.DisplayConfig
import com.alhikmah.smms.domain.model.FridayAssignment
import com.alhikmah.smms.domain.model.FridayConfig
import com.alhikmah.smms.domain.model.FridayService
import com.alhikmah.smms.domain.model.IqamahOverride
import com.alhikmah.smms.domain.model.IqamahRule
import com.alhikmah.smms.domain.model.MosqueProfile
import com.alhikmah.smms.domain.model.Officer
import com.alhikmah.smms.domain.model.OfficerAssignment
import com.alhikmah.smms.domain.model.PengajianEvent
import com.alhikmah.smms.domain.model.PrayerSchedule
import com.alhikmah.smms.domain.model.DisplayResolution
import com.alhikmah.smms.domain.model.RamadhanConfig
import com.alhikmah.smms.domain.model.RamadhanOfficerAssignment
import com.alhikmah.smms.domain.model.RamadhanRole
import com.alhikmah.smms.domain.model.SlideType
import com.alhikmah.smms.domain.power.PowerConfig
import com.alhikmah.smms.domain.power.PowerDeviceClient
import com.alhikmah.smms.domain.power.PowerDeviceStatus
import com.alhikmah.smms.domain.power.PowerDeviceTime
import com.alhikmah.smms.domain.power.PowerSwitchService
import com.alhikmah.smms.domain.repository.AdminRepository
import com.alhikmah.smms.domain.repository.AnnouncementRepository
import com.alhikmah.smms.domain.repository.AssignmentRepository
import com.alhikmah.smms.domain.repository.AuditRepository
import com.alhikmah.smms.domain.repository.DisplayBackgroundRepository
import com.alhikmah.smms.domain.repository.DisplayConfigRepository
import com.alhikmah.smms.domain.repository.FridayRepository
import com.alhikmah.smms.domain.repository.InspirationRepository
import com.alhikmah.smms.domain.repository.MediaRepository
import com.alhikmah.smms.domain.repository.IqamahRepository
import com.alhikmah.smms.domain.repository.MosqueRepository
import com.alhikmah.smms.domain.repository.OfficerRepository
import com.alhikmah.smms.domain.repository.PrayerRepository
import com.alhikmah.smms.domain.repository.PengajianRepository
import com.alhikmah.smms.domain.repository.RamadhanRepository
import com.alhikmah.smms.domain.repository.SessionRepository
import com.alhikmah.smms.domain.repository.SettingsRepository
import com.alhikmah.smms.domain.time.TimeSync
import com.alhikmah.smms.domain.settings.AppSettingKeys
import com.alhikmah.smms.domain.validation.Validators
import com.alhikmah.smms.platform.AppClock
import com.alhikmah.smms.security.PasswordHasher
import com.alhikmah.smms.server.security.AuthService
import com.alhikmah.smms.server.security.CsrfService
import com.alhikmah.smms.server.security.IpAllowlist
import com.alhikmah.smms.server.security.LoginRateLimiter
import com.alhikmah.smms.server.security.SetupPinManager
import com.alhikmah.smms.sync.SyncService
import com.alhikmah.smms.sync.model.SyncApplyResult
import com.alhikmah.smms.sync.model.SyncCandidate
import com.alhikmah.smms.sync.model.SyncConfig
import com.alhikmah.smms.sync.model.SyncFetchResult
import com.alhikmah.smms.sync.model.SyncStatus
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

class TestClock(var current: Instant) : AppClock {
    var info: com.alhikmah.smms.domain.time.TimeInfo =
        com.alhikmah.smms.domain.time.TimeInfo()

    override fun now(): Instant = current

    override fun zone(): ZoneId = ZoneId.of("Asia/Makassar")

    override val timeInfo: com.alhikmah.smms.domain.time.TimeInfo get() = info

    fun advanceMillis(millis: Long) {
        current = current.plusMillis(millis)
    }
}

class FakeStore {
    var mosque: MosqueProfile? = MosqueProfile(
        name = "Masjid Uji",
        latitude = -5.1477,
        longitude = 119.4327,
        timezone = "Asia/Makassar",
    )
    val prayers = mutableListOf<PrayerSchedule>()
    val auxiliaryTimes = mutableListOf<AuxiliaryTime>()
    val officers = mutableListOf<Officer>()
    val assignments = mutableListOf<OfficerAssignment>()
    val iqamahRules = mutableListOf<IqamahRule>()
    val iqamahOverrides = mutableListOf<IqamahOverride>()
    val fridayServices = mutableListOf<FridayService>()
    val fridayAssignments = mutableListOf<FridayAssignment>()
    val announcements = mutableListOf<Announcement>()
    val displayConfigs = mutableListOf(
        DisplayConfig(SlideType.PRAYER, 30, true, 0),
        DisplayConfig(SlideType.OFFICERS, 15, true, 1),
        DisplayConfig(SlideType.FRIDAY, 15, true, 2),
        DisplayConfig(SlideType.ANNOUNCEMENTS, 20, true, 3),
    )
    val admins = mutableListOf<AdminAccount>()
    val sessions = mutableListOf<AdminSession>()
    val audit = mutableListOf<AuditEntry>()
    val audioMarkers = mutableListOf<AudioMarker>().apply {
        addAll(AudioMarkerSlot.entries.map { AudioMarker(slot = it) })
    }
    var fridayConfig = FridayConfig()
    var homeLauncher = false
    var tvResolution: DisplayResolution? = DisplayResolution(1920, 1080, 1L)
    val settings = mutableMapOf<String, String>()

    private var sequence = 0

    fun id(prefix: String): String = "$prefix-${++sequence}"

    init {
        iqamahRules += listOf(
            IqamahRule(PrayerName.SUBUH, 20),
            IqamahRule(PrayerName.ZUHUR, 10),
            IqamahRule(PrayerName.ASAR, 10),
            IqamahRule(PrayerName.MAGRIB, 5),
            IqamahRule(PrayerName.ISYA, 10),
        )
        settings[AppSettingKeys.SETUP_COMPLETED] = "false"
        settings[AppSettingKeys.SYNC_PROVIDER] = "NONE"
    }
}

class FakeMosqueRepository(
    private val store: FakeStore,
    private val clock: AppClock,
    private val audit: AuditRepository? = null,
) : MosqueRepository {
    override fun observeProfile(): Flow<MosqueProfile?> = flowOf(store.mosque)

    override suspend fun getProfile(): MosqueProfile? = store.mosque

    override suspend fun updateProfile(
        profile: MosqueProfile,
        adminId: String?,
        ip: String?,
    ): Outcome<MosqueProfile> {
        Validators.mosque(profile)?.let { return Outcome.Failure(it) }
        val saved = profile.copy(
            logoPath = store.mosque?.logoPath,
            updatedAt = clock.nowMillis(),
        )
        store.mosque = saved
        audit?.record(
            adminId = adminId,
            action = "MOSQUE_UPDATE",
            entityType = "mosque",
            entityId = saved.id,
            summary = mapOf("name" to saved.name),
            ip = ip,
        )
        return Outcome.Success(saved)
    }

    override suspend fun saveLogo(
        bytes: ByteArray,
        adminId: String?,
        ip: String?,
    ): Outcome<MosqueProfile> {
        if (bytes.isEmpty()) {
            return Outcome.Failure(DomainError.Validation("file", "File logo wajib diunggah"))
        }
        val existing = store.mosque
            ?: return Outcome.Failure(DomainError.NotFound("Profil masjid belum tersedia"))
        val saved = existing.copy(
            logoPath = "logo-test.png",
            updatedAt = clock.nowMillis(),
        )
        store.mosque = saved
        audit?.record(
            adminId = adminId,
            action = "MOSQUE_LOGO_UPLOAD",
            entityType = "mosque",
            entityId = saved.id,
            ip = ip,
        )
        return Outcome.Success(saved)
    }

    override suspend fun deleteLogo(
        adminId: String?,
        ip: String?,
    ): Outcome<MosqueProfile> {
        val existing = store.mosque
            ?: return Outcome.Failure(DomainError.NotFound("Profil masjid belum tersedia"))
        val saved = existing.copy(logoPath = null, updatedAt = clock.nowMillis())
        store.mosque = saved
        audit?.record(
            adminId = adminId,
            action = "MOSQUE_LOGO_DELETE",
            entityType = "mosque",
            entityId = saved.id,
            ip = ip,
        )
        return Outcome.Success(saved)
    }
}

class FakePrayerRepository(private val store: FakeStore, private val clock: AppClock) : PrayerRepository {
    override fun observeDay(date: LocalDate): Flow<List<PrayerSchedule>> = flowOf(getDaySync(date))

    override fun observeRange(start: LocalDate, end: LocalDate): Flow<List<PrayerSchedule>> =
        flowOf(store.prayers.filter { it.date in start..end })

    override suspend fun getDay(date: LocalDate): List<PrayerSchedule> = getDaySync(date)

    override suspend fun getRange(start: LocalDate, end: LocalDate): List<PrayerSchedule> =
        store.prayers.filter { it.date in start..end }

    override suspend fun upsert(
        schedule: PrayerSchedule,
        adminId: String?,
        ip: String?,
    ): Outcome<PrayerSchedule> {
        Validators.prayerSchedule(schedule)?.let { return Outcome.Failure(it) }
        val existing = store.prayers.firstOrNull { it.date == schedule.date && it.prayer == schedule.prayer }
        if (existing != null && existing.id != schedule.id) {
            return Outcome.Failure(DomainError.Duplicate("Jadwal sudah ada"))
        }
        val saved = schedule.copy(
            id = schedule.id.ifBlank { store.id("prayer") },
            createdAt = existing?.createdAt ?: clock.nowMillis(),
            updatedAt = clock.nowMillis(),
        )
        store.prayers.removeAll { it.id == saved.id }
        store.prayers += saved
        return Outcome.Success(saved)
    }

    override suspend fun upsertAll(
        schedules: List<PrayerSchedule>,
        adminId: String?,
        ip: String?,
    ): Outcome<List<PrayerSchedule>> {
        val saved = mutableListOf<PrayerSchedule>()
        for (schedule in schedules) {
            when (val result = upsert(schedule, adminId, ip)) {
                is Outcome.Failure -> return result
                is Outcome.Success -> saved += result.value
            }
        }
        return Outcome.Success(saved)
    }

    override suspend fun delete(id: String, adminId: String?, ip: String?): Outcome<Unit> {
        val removed = store.prayers.removeAll { it.id == id }
        return if (removed) Outcome.Success(Unit) else Outcome.Failure(DomainError.NotFound("Jadwal tidak ditemukan"))
    }

    override fun observeAuxiliaryRange(
        start: LocalDate,
        end: LocalDate,
    ): Flow<List<AuxiliaryTime>> = flowOf(
        store.auxiliaryTimes.filter { it.date in start..end }.sortedWith(
            compareBy<AuxiliaryTime> { it.date }.thenBy { it.name.ordinal },
        ),
    )

    override suspend fun getAuxiliaryRange(start: LocalDate, end: LocalDate): List<AuxiliaryTime> =
        store.auxiliaryTimes.filter { it.date in start..end }

    override suspend fun upsertAuxiliary(
        time: AuxiliaryTime,
        adminId: String?,
        ip: String?,
    ): Outcome<AuxiliaryTime> {
        val existing = store.auxiliaryTimes.firstOrNull { it.date == time.date && it.name == time.name }
        if (existing != null && existing.id != time.id) {
            return Outcome.Failure(DomainError.Duplicate("Waktu tambahan sudah ada"))
        }
        val saved = time.copy(
            id = time.id.ifBlank { store.id("aux") },
            createdAt = existing?.createdAt ?: clock.nowMillis(),
            updatedAt = clock.nowMillis(),
        )
        store.auxiliaryTimes.removeAll { it.id == saved.id }
        store.auxiliaryTimes += saved
        return Outcome.Success(saved)
    }

    override suspend fun deleteAuxiliary(id: String, adminId: String?, ip: String?): Outcome<Unit> {
        val removed = store.auxiliaryTimes.removeAll { it.id == id }
        return if (removed) Outcome.Success(Unit) else Outcome.Failure(DomainError.NotFound("Waktu tambahan tidak ditemukan"))
    }

    private fun getDaySync(date: LocalDate): List<PrayerSchedule> =
        store.prayers.filter { it.date == date }.sortedBy { it.time }
}

class FakeIqamahRepository(private val store: FakeStore) : IqamahRepository {
    override fun observeRules(): Flow<List<IqamahRule>> = flowOf(store.iqamahRules)

    override fun observeOverrides(date: LocalDate): Flow<List<IqamahOverride>> =
        flowOf(store.iqamahOverrides.filter { it.date == date })

    override suspend fun getRules(): List<IqamahRule> = store.iqamahRules.toList()

    override suspend fun getOverrides(date: LocalDate): List<IqamahOverride> =
        store.iqamahOverrides.filter { it.date == date }

    override suspend fun updateRule(
        rule: IqamahRule,
        adminId: String?,
        ip: String?,
    ): Outcome<IqamahRule> {
        Validators.iqamah(rule)?.let { return Outcome.Failure(it) }
        store.iqamahRules.removeAll { it.prayer == rule.prayer }
        store.iqamahRules += rule
        return Outcome.Success(rule)
    }

    override suspend fun setOverride(
        override: IqamahOverride,
        adminId: String?,
        ip: String?,
    ): Outcome<IqamahOverride> {
        val saved = override.copy(id = override.id.ifBlank { store.id("override") })
        store.iqamahOverrides.removeAll { it.date == saved.date && it.prayer == saved.prayer }
        store.iqamahOverrides += saved
        return Outcome.Success(saved)
    }

    override suspend fun deleteOverride(id: String, adminId: String?, ip: String?): Outcome<Unit> {
        val removed = store.iqamahOverrides.removeAll { it.id == id }
        return if (removed) Outcome.Success(Unit) else Outcome.Failure(DomainError.NotFound("Override tidak ditemukan"))
    }
}

class FakeOfficerRepository(private val store: FakeStore, private val clock: AppClock) : OfficerRepository {
    override fun observeAll(): Flow<List<Officer>> = flowOf(store.officers.toList())

    override fun observeActive(): Flow<List<Officer>> = flowOf(store.officers.filter { it.isActive })

    override suspend fun get(id: String): Officer? = store.officers.firstOrNull { it.id == id }

    override suspend fun create(officer: Officer, adminId: String?, ip: String?): Outcome<Officer> {
        Validators.officer(officer)?.let { return Outcome.Failure(it) }
        val saved = officer.copy(
            id = officer.id.ifBlank { store.id("officer") },
            isActive = true,
            archivedAt = null,
            createdAt = clock.nowMillis(),
            updatedAt = clock.nowMillis(),
        )
        store.officers += saved
        return Outcome.Success(saved)
    }

    override suspend fun update(officer: Officer, adminId: String?, ip: String?): Outcome<Officer> {
        val index = store.officers.indexOfFirst { it.id == officer.id }
        if (index < 0) return Outcome.Failure(DomainError.NotFound("Petugas tidak ditemukan"))
        Validators.officer(officer)?.let { return Outcome.Failure(it) }
        val saved = officer.copy(
            createdAt = store.officers[index].createdAt,
            updatedAt = clock.nowMillis(),
            archivedAt = store.officers[index].archivedAt,
        )
        store.officers[index] = saved
        return Outcome.Success(saved)
    }

    override suspend fun archive(id: String, adminId: String?, ip: String?): Outcome<Unit> {
        val index = store.officers.indexOfFirst { it.id == id }
        if (index < 0) return Outcome.Failure(DomainError.NotFound("Petugas tidak ditemukan"))
        store.officers[index] = store.officers[index].copy(
            isActive = false,
            archivedAt = clock.nowMillis(),
            updatedAt = clock.nowMillis(),
        )
        return Outcome.Success(Unit)
    }
}

class FakeAssignmentRepository(
    private val store: FakeStore,
    private val clock: AppClock,
) : AssignmentRepository {
    override fun observeDay(date: LocalDate): Flow<List<OfficerAssignment>> =
        flowOf(store.assignments.filter { it.date == date })

    override suspend fun getDay(date: LocalDate): List<OfficerAssignment> =
        store.assignments.filter { it.date == date }

    override suspend fun find(date: LocalDate, prayer: PrayerName): OfficerAssignment? =
        store.assignments.firstOrNull { it.date == date && it.prayer == prayer }

    override suspend fun save(
        assignment: OfficerAssignment,
        adminId: String?,
        ip: String?,
    ): Outcome<OfficerAssignment> {
        if (assignment.imamId == null && assignment.muazinId == null) {
            return Outcome.Failure(DomainError.Validation("officer", "Pilih minimal satu petugas"))
        }
        val existing = find(assignment.date, assignment.prayer)
        if (existing != null && existing.id != assignment.id) {
            return Outcome.Failure(DomainError.Duplicate("Penugasan sudah ada"))
        }
        listOfNotNull(assignment.imamId, assignment.muazinId).forEach { officerId ->
            val officer = store.officers.firstOrNull { it.id == officerId }
                ?: return Outcome.Failure(DomainError.NotFound("Petugas tidak ditemukan"))
            if (!officer.isActive) {
                return Outcome.Failure(DomainError.InactiveOfficer("Petugas tidak aktif"))
            }
        }
        val saved = assignment.copy(
            id = assignment.id.ifBlank { store.id("assignment") },
            createdAt = existing?.createdAt ?: clock.nowMillis(),
            updatedAt = clock.nowMillis(),
        )
        store.assignments.removeAll { it.id == saved.id }
        store.assignments += saved
        return Outcome.Success(saved)
    }

    override suspend fun remove(id: String, adminId: String?, ip: String?): Outcome<Unit> {
        val removed = store.assignments.removeAll { it.id == id }
        return if (removed) Outcome.Success(Unit) else Outcome.Failure(DomainError.NotFound("Penugasan tidak ditemukan"))
    }
}

class FakeFridayRepository(private val store: FakeStore, private val clock: AppClock) : FridayRepository {
    override fun observeUpcoming(fromDate: LocalDate, limit: Int): Flow<List<FridayService>> =
        flowOf(store.fridayServices.filter { it.date >= fromDate }.sortedBy { it.date }.take(limit))

    override fun observeAssignments(serviceId: String): Flow<List<FridayAssignment>> =
        flowOf(store.fridayAssignments.filter { it.serviceId == serviceId })

    override suspend fun getByDate(date: LocalDate): FridayService? =
        store.fridayServices.firstOrNull { it.date == date }

    override suspend fun getById(id: String): FridayService? =
        store.fridayServices.firstOrNull { it.id == id }

    override suspend fun getAssignments(serviceId: String): List<FridayAssignment> =
        store.fridayAssignments.filter { it.serviceId == serviceId }

    override suspend fun save(
        service: FridayService,
        assignments: Map<com.alhikmah.smms.domain.model.FridayRole, String?>,
        adminId: String?,
        ip: String?,
    ): Outcome<FridayService> {
        val existing = getByDate(service.date)
        if (existing != null && existing.id != service.id) {
            return Outcome.Failure(DomainError.Duplicate("Jadwal Jumat sudah ada"))
        }
        assignments.values.filterNotNull().distinct().forEach { officerId ->
            val officer = store.officers.firstOrNull { it.id == officerId }
                ?: return Outcome.Failure(DomainError.NotFound("Petugas tidak ditemukan"))
            if (!officer.isActive) {
                return Outcome.Failure(DomainError.InactiveOfficer("Petugas tidak aktif"))
            }
        }
        val saved = service.copy(
            id = service.id.ifBlank { store.id("friday") },
            createdAt = existing?.createdAt ?: clock.nowMillis(),
            updatedAt = clock.nowMillis(),
        )
        store.fridayServices.removeAll { it.id == saved.id }
        store.fridayServices += saved
        assignments.forEach { (role, officerId) ->
            store.fridayAssignments.removeAll { it.serviceId == saved.id && it.role == role }
            if (officerId != null) {
                store.fridayAssignments += FridayAssignment(
                    id = store.id("friday-assignment"),
                    serviceId = saved.id,
                    officerId = officerId,
                    role = role,
                )
            }
        }
        return Outcome.Success(saved)
    }

    override suspend fun delete(id: String, adminId: String?, ip: String?): Outcome<Unit> {
        store.fridayServices.removeAll { it.id == id }
        store.fridayAssignments.removeAll { it.serviceId == id }
        return Outcome.Success(Unit)
    }

    override fun observeConfig(): Flow<FridayConfig> = flowOf(store.fridayConfig)

    override suspend fun getConfig(): FridayConfig = store.fridayConfig

    override suspend fun updateConfig(
        config: FridayConfig,
        adminId: String?,
        ip: String?,
    ): Outcome<FridayConfig> {
        Validators.fridayConfig(config)?.let { return Outcome.Failure(it) }
        store.fridayConfig = config.copy(updatedAt = clock.nowMillis())
        return Outcome.Success(store.fridayConfig)
    }
}

class FakeAnnouncementRepository(private val store: FakeStore, private val clock: AppClock) :
    AnnouncementRepository {
    override fun observeActive(nowMillis: Long): Flow<List<Announcement>> =
        flowOf(
            store.announcements.filter { it.isVisibleAt(nowMillis) }
                .sortedWith(
                    compareByDescending<Announcement> { it.priority }
                        .thenByDescending { it.startAt },
                ),
        )

    override fun observeAll(): Flow<List<Announcement>> = flowOf(store.announcements.toList())

    override suspend fun activeNow(nowMillis: Long): List<Announcement> =
        store.announcements.filter { it.isVisibleAt(nowMillis) }
            .sortedWith(compareByDescending<Announcement> { it.priority }.thenByDescending { it.startAt })

    override suspend fun create(announcement: Announcement, adminId: String?, ip: String?): Outcome<Announcement> {
        Validators.announcement(announcement)?.let { return Outcome.Failure(it) }
        val saved = announcement.copy(
            id = announcement.id.ifBlank { store.id("announcement") },
            createdAt = clock.nowMillis(),
            updatedAt = clock.nowMillis(),
        )
        store.announcements += saved
        return Outcome.Success(saved)
    }

    override suspend fun update(announcement: Announcement, adminId: String?, ip: String?): Outcome<Announcement> {
        val index = store.announcements.indexOfFirst { it.id == announcement.id }
        if (index < 0) return Outcome.Failure(DomainError.NotFound("Pengumuman tidak ditemukan"))
        Validators.announcement(announcement)?.let { return Outcome.Failure(it) }
        val saved = announcement.copy(
            createdAt = store.announcements[index].createdAt,
            updatedAt = clock.nowMillis(),
            archivedAt = store.announcements[index].archivedAt,
        )
        store.announcements[index] = saved
        return Outcome.Success(saved)
    }

    override suspend fun archive(id: String, adminId: String?, ip: String?): Outcome<Unit> {
        val index = store.announcements.indexOfFirst { it.id == id }
        if (index < 0) return Outcome.Failure(DomainError.NotFound("Pengumuman tidak ditemukan"))
        store.announcements[index] = store.announcements[index].copy(
            isActive = false,
            archivedAt = clock.nowMillis(),
            updatedAt = clock.nowMillis(),
        )
        return Outcome.Success(Unit)
    }
}

class FakeInspirationRepository : InspirationRepository {
    private val state = kotlinx.coroutines.flow.MutableStateFlow<List<InspirationItem>>(emptyList())

    override fun observeActive() = state.map { rows -> rows.filter { it.isActive } }
    override fun observeAll() = state
    override suspend fun getAll() = state.value

    override suspend fun create(item: InspirationItem, adminId: String?, ip: String?): Outcome<InspirationItem> {
        if (item.text.isBlank()) return Outcome.Failure(DomainError.Validation("text", "Teks wajib diisi"))
        val saved = item.copy(id = item.id.ifBlank { "i-${state.value.size + 1}" })
        state.value = state.value + saved
        return Outcome.Success(saved)
    }

    override suspend fun update(item: InspirationItem, adminId: String?, ip: String?): Outcome<InspirationItem> {
        if (state.value.none { it.id == item.id }) return Outcome.Failure(DomainError.NotFound("Tidak ditemukan"))
        state.value = state.value.map { if (it.id == item.id) item else it }
        return Outcome.Success(item)
    }

    override suspend fun delete(id: String, adminId: String?, ip: String?): Outcome<Unit> {
        if (state.value.none { it.id == id }) return Outcome.Failure(DomainError.NotFound("Tidak ditemukan"))
        state.value = state.value.filterNot { it.id == id }
        return Outcome.Success(Unit)
    }
}

class FakeMediaRepository : MediaRepository {
    private val assets = kotlinx.coroutines.flow.MutableStateFlow<List<MediaAsset>>(emptyList())
    private val audio = kotlinx.coroutines.flow.MutableStateFlow<List<AudioEvent>>(emptyList())
    private val priorityAudio = kotlinx.coroutines.flow.MutableStateFlow<List<AudioPriorityEvent>>(emptyList())
    private val markers = kotlinx.coroutines.flow.MutableStateFlow<List<AudioMarker>>(
        AudioMarkerSlot.entries.map { AudioMarker(slot = it) },
    )
    private val slides = kotlinx.coroutines.flow.MutableStateFlow<List<MediaSlide>>(emptyList())

    override fun observeAssets() = assets
    override fun observeAudioEvents() = audio
    override fun observeAudioPriorityEvents() = priorityAudio
    override fun observeAudioMarkers() = markers
    override fun observeMediaSlides() = slides
    override suspend fun getAssets() = assets.value
    override suspend fun getAsset(id: String) = assets.value.firstOrNull { it.id == id }

    fun seedAsset(asset: MediaAsset) {
        assets.value = assets.value + asset
    }
    override suspend fun getAudioEvents() = audio.value
    override suspend fun getAudioPriorityEvents() = priorityAudio.value
    override suspend fun getAudioMarkers() = markers.value
    override suspend fun getMediaSlides() = slides.value

    override suspend fun createAsset(
        kind: MediaKind,
        category: MediaCategory?,
        title: String,
        extension: String,
        bytes: ByteArray,
        adminId: String?,
        ip: String?,
    ): Outcome<MediaAsset> {
        if (title.isBlank()) return Outcome.Failure(DomainError.Validation("title", "Judul wajib diisi"))
        if (bytes.isEmpty()) return Outcome.Failure(DomainError.Validation("file", "File kosong"))
        val asset = MediaAsset(
            id = "asset-${assets.value.size + 1}",
            kind = kind,
            category = category,
            title = title,
            sourceType = MediaSourceType.FILE,
            filePath = null,
            sizeBytes = bytes.size.toLong(),
            durationMs = 1000,
        )
        assets.value = assets.value + asset
        return Outcome.Success(asset)
    }

    override suspend fun deleteAsset(id: String, adminId: String?, ip: String?): Outcome<Unit> {
        if (assets.value.none { it.id == id }) return Outcome.Failure(DomainError.NotFound("Tidak ditemukan"))
        if (audio.value.any { it.assetId == id || it.assetIds.contains(id) } ||
            priorityAudio.value.any { it.assetId == id || it.assetIds.contains(id) } ||
            markers.value.any { it.assetId == id } ||
            slides.value.any { it.assetId == id }
        ) {
            return Outcome.Failure(DomainError.Conflict("Media masih dipakai"))
        }
        assets.value = assets.value.filterNot { it.id == id }
        return Outcome.Success(Unit)
    }

    override suspend fun replaceAudioEvents(
        events: List<AudioEvent>,
        adminId: String?,
        ip: String?,
    ): Outcome<List<AudioEvent>> {
        if (events.map { it.prayer }.distinct().size != events.size) {
            return Outcome.Failure(DomainError.Validation("events", "Duplikat"))
        }
        if (events.map { it.prayer }.toSet() != PrayerName.entries.toSet()) {
            return Outcome.Failure(DomainError.Validation("events", "Semua shalat wajib diisi"))
        }
        if (events.any { it.leadMinutes !in 1..60 }) {
            return Outcome.Failure(DomainError.Validation("leadMinutes", "Offset harus 1–60 menit"))
        }
        if (events.any {
                it.enabled && it.assetIds.ifEmpty { listOfNotNull(it.assetId) }.isEmpty()
            }
        ) {
            return Outcome.Failure(DomainError.Validation("assetIds", "Pilih audio"))
        }
        audio.value = events
        return Outcome.Success(events)
    }

    override suspend fun replaceAudioPriorityEvents(
        events: List<AudioPriorityEvent>,
        adminId: String?,
        ip: String?,
    ): Outcome<List<AudioPriorityEvent>> {
        if (events.map { it.prayer }.distinct().size != events.size) {
            return Outcome.Failure(DomainError.Validation("events", "Duplikat"))
        }
        if (events.map { it.prayer }.toSet() != PrayerName.entries.toSet()) {
            return Outcome.Failure(DomainError.Validation("events", "Semua shalat wajib diisi"))
        }
        if (events.any { it.leadMinutes !in 1..60 }) {
            return Outcome.Failure(DomainError.Validation("leadMinutes", "Offset harus 1–60 menit"))
        }
        if (events.any {
                it.enabled && it.assetIds.ifEmpty { listOfNotNull(it.assetId) }.isEmpty()
            }
        ) {
            return Outcome.Failure(DomainError.Validation("assetIds", "Pilih audio prioritas"))
        }
        priorityAudio.value = events
        return Outcome.Success(events)
    }

    override suspend fun replaceAudioMarkers(
        markers: List<AudioMarker>,
        adminId: String?,
        ip: String?,
    ): Outcome<List<AudioMarker>> {
        if (markers.size != AudioMarkerSlot.entries.size ||
            markers.map { it.slot }.distinct().size != AudioMarkerSlot.entries.size
        ) {
            return Outcome.Failure(DomainError.Validation("markers", "Semua slot wajib diisi"))
        }
        if (markers.any { it.enabled && it.assetId == null }) {
            return Outcome.Failure(DomainError.Validation("assetId", "Pilih audio penanda"))
        }
        this.markers.value = markers
        return Outcome.Success(markers)
    }

    override suspend fun saveMediaSlide(slide: MediaSlide, adminId: String?, ip: String?): Outcome<MediaSlide> {
        if (slide.title.isBlank()) return Outcome.Failure(DomainError.Validation("title", "Judul wajib diisi"))
        val saved = slide.copy(id = slide.id.ifBlank { "slide-${slides.value.size + 1}" })
        slides.value = slides.value.filterNot { it.id == saved.id } + saved
        return Outcome.Success(saved)
    }

    override suspend fun deleteMediaSlide(id: String, adminId: String?, ip: String?): Outcome<Unit> {
        if (slides.value.none { it.id == id }) return Outcome.Failure(DomainError.NotFound("Tidak ditemukan"))
        slides.value = slides.value.filterNot { it.id == id }
        return Outcome.Success(Unit)
    }
}

class FakeBackupService : BackupService {
    var created: BackupInfo? = null

    override suspend fun create(
        passphrase: String?,
        adminId: String?,
        ip: String?,
    ): Outcome<BackupInfo> {
        val info = BackupInfo(
            name = "smms-test.smmsbackup",
            sizeBytes = 1024,
            createdAt = 1_800_000_000_000L,
            encrypted = !passphrase.isNullOrBlank(),
            schemaVersion = 3,
        )
        created = info
        return Outcome.Success(info)
    }

    override suspend fun list(): List<BackupInfo> = listOfNotNull(created)

    override suspend fun restore(
        bytes: ByteArray,
        passphrase: String?,
        adminId: String?,
        ip: String?,
    ): Outcome<RestoreResult> = Outcome.Success(
        RestoreResult(tablesRestored = 16, safetyBackup = "safety.smmsbackup", filesRestored = 1),
    )

    override fun file(name: String): java.io.File? = null
}

class FakeDisplayBackgroundRepository : DisplayBackgroundRepository {
    private val state = kotlinx.coroutines.flow.MutableStateFlow(DisplayBackground())

    override fun observe() = state

    override suspend fun get(): DisplayBackground = state.value

    override suspend fun update(
        config: DisplayBackground,
        adminId: String?,
        ip: String?,
    ): Outcome<DisplayBackground> {
        if (!DisplayBackground.COLOR_PATTERN.matches(config.colorHex.uppercase())) {
            return Outcome.Failure(DomainError.Validation("color", "Warna harus berformat #RRGGBB."))
        }
        if (config.dimPercent !in DisplayBackground.MIN_DIM..DisplayBackground.MAX_DIM) {
            return Outcome.Failure(
                DomainError.Validation("dimPercent", "Peredup harus antara 0 dan 80 persen."),
            )
        }
        val current = state.value
        if (config.mode == BackgroundMode.IMAGE && current.imagePath == null) {
            return Outcome.Failure(
                DomainError.Validation("image", "Unggah gambar terlebih dahulu."),
            )
        }
        state.value = config.copy(
            imageVersion = current.imageVersion,
            imagePath = current.imagePath,
        )
        return Outcome.Success(state.value)
    }

    override suspend fun saveImage(
        bytes: ByteArray,
        adminId: String?,
        ip: String?,
    ): Outcome<DisplayBackground> {
        state.value = state.value.copy(
            mode = BackgroundMode.IMAGE,
            imageVersion = (state.value.imageVersion ?: 0L) + 1L,
            imagePath = "/tmp/fake-background.jpg",
        )
        return Outcome.Success(state.value)
    }

    override suspend fun deleteImage(
        adminId: String?,
        ip: String?,
    ): Outcome<DisplayBackground> {
        state.value = DisplayBackground()
        return Outcome.Success(state.value)
    }
}

class FakeDisplayConfigRepository(private val store: FakeStore) : DisplayConfigRepository {
    override fun observeAll(): Flow<List<DisplayConfig>> = flowOf(store.displayConfigs.sortedBy { it.order })

    override suspend fun getAll(): List<DisplayConfig> = store.displayConfigs.sortedBy { it.order }

    override suspend fun updateAll(
        configs: List<DisplayConfig>,
        adminId: String?,
        ip: String?,
    ): Outcome<List<DisplayConfig>> {
        if (configs.isEmpty()) return Outcome.Failure(DomainError.Validation("configs", "Kosong"))
        if (configs.map { it.slide }.distinct().size != configs.size) {
            return Outcome.Failure(DomainError.Validation("configs", "Slide duplikat"))
        }
        configs.forEach { Validators.displayConfig(it)?.let { error -> return Outcome.Failure(error) } }
        store.displayConfigs.clear()
        store.displayConfigs += configs
        return Outcome.Success(configs)
    }
}

class FakeSettingsRepository(private val store: FakeStore) : SettingsRepository {
    private val changes = kotlinx.coroutines.flow.MutableStateFlow(0)

    override fun observe(key: String): Flow<String?> =
        changes.map { store.settings[key] }

    override suspend fun get(key: String): String? = store.settings[key]

    override suspend fun put(key: String, value: String) {
        store.settings[key] = value
        changes.value += 1
    }

    override suspend fun isSetupCompleted(): Boolean =
        store.settings[AppSettingKeys.SETUP_COMPLETED] == "true"
}

class FakeAdminRepository(private val store: FakeStore, private val clock: AppClock) : AdminRepository {
    override suspend fun count(): Int = store.admins.size

    override suspend fun findById(id: String): AdminAccount? =
        store.admins.firstOrNull { it.id == id }

    override suspend fun findByUsername(username: String): AdminAccount? =
        store.admins.firstOrNull { it.username == username }

    override suspend fun create(
        admin: AdminAccount,
        adminId: String?,
        ip: String?,
    ): Outcome<AdminAccount> {
        if (store.admins.any { it.username == admin.username }) {
            return Outcome.Failure(DomainError.Duplicate("Username sudah digunakan"))
        }
        val saved = admin.copy(
            id = admin.id.ifBlank { store.id("admin") },
            createdAt = clock.nowMillis(),
            updatedAt = clock.nowMillis(),
        )
        store.admins += saved
        return Outcome.Success(saved)
    }

    override suspend fun updateLastLogin(id: String, atMillis: Long) {
        val index = store.admins.indexOfFirst { it.id == id }
        if (index >= 0) {
            store.admins[index] = store.admins[index].copy(lastLoginAt = atMillis, updatedAt = atMillis)
        }
    }

    override suspend fun updatePassword(id: String, passwordHash: String, atMillis: Long) {
        val index = store.admins.indexOfFirst { it.id == id }
        if (index >= 0) {
            store.admins[index] = store.admins[index].copy(passwordHash = passwordHash, updatedAt = atMillis)
        }
    }
}

class FakeSessionRepository(private val store: FakeStore) : SessionRepository {
    override suspend fun insert(session: AdminSession): Outcome<AdminSession> {
        if (store.sessions.any { it.tokenHash == session.tokenHash }) {
            return Outcome.Failure(DomainError.Duplicate("Sesi sudah ada"))
        }
        store.sessions += session
        return Outcome.Success(session)
    }

    override suspend fun findByHash(tokenHash: String): AdminSession? =
        store.sessions.firstOrNull { it.tokenHash == tokenHash }

    override suspend fun touch(tokenHash: String, atMillis: Long) {
        val index = store.sessions.indexOfFirst { it.tokenHash == tokenHash }
        if (index >= 0) {
            store.sessions[index] = store.sessions[index].copy(lastSeenAt = atMillis)
        }
    }

    override suspend fun delete(tokenHash: String) {
        store.sessions.removeAll { it.tokenHash == tokenHash }
    }

    override suspend fun deleteForAdmin(adminId: String) {
        store.sessions.removeAll { it.adminId == adminId }
    }

    override suspend fun deleteExpired(nowMillis: Long) {
        store.sessions.removeAll { it.expiresAt <= nowMillis }
    }
}

class FakeAuditRepository(private val store: FakeStore, private val clock: AppClock) : AuditRepository {
    override suspend fun record(
        adminId: String?,
        action: String,
        entityType: String,
        entityId: String?,
        summary: Map<String, String?>,
        ip: String?,
    ): Outcome<Unit> {
        store.audit += AuditEntry(
            id = UUID.randomUUID().toString(),
            adminId = adminId,
            action = action,
            entityType = entityType,
            entityId = entityId,
            changeSummary = summary.toString(),
            ip = ip,
            createdAt = clock.nowMillis(),
        )
        return Outcome.Success(Unit)
    }

    override fun observePage(limit: Int, offset: Int): Flow<List<AuditEntry>> =
        flowOf(store.audit.sortedByDescending { it.createdAt }.drop(offset).take(limit))

    override suspend fun count(): Int = store.audit.size
}

class FakeSyncService(
    var currentConfig: SyncConfig = SyncConfig(),
    var previewItems: MutableList<SyncCandidate> = mutableListOf(),
) : SyncService {
    var lastFetch: SyncFetchResult = SyncFetchResult(
        months = emptyList(),
        newCount = 0,
        updateCount = 0,
        conflictCount = 0,
        pendingCount = 0,
        usedCacheCount = 0,
    )

    override suspend fun config(): SyncConfig = currentConfig

    override suspend fun saveConfig(
        config: SyncConfig,
        acceptSource: Boolean,
        adminId: String?,
        ip: String?,
    ): Outcome<SyncConfig> {
        currentConfig = config.copy(
            timezone = if (config.isEquran) "Asia/Makassar" else config.timezone,
            termsAcceptedAt = if (acceptSource) 1L else config.termsAcceptedAt,
        )
        return Outcome.Success(currentConfig)
    }

    override suspend fun status(): SyncStatus = SyncStatus(
        provider = currentConfig.provider,
        enabled = currentConfig.isEquran,
        location = null,
        mosqueTimezone = "Asia/Makassar",
        timezoneMatches = currentConfig.isEquran,
        autoSync = currentConfig.autoSync,
        autoApproveNew = currentConfig.autoApproveNew,
        status = if (currentConfig.isEquran) "IDLE" else "DISABLED",
        pendingCount = previewItems.size,
        attribution = SyncConfig.ATTRIBUTION,
    )

    override suspend fun provinces(): Outcome<List<String>> =
        Outcome.Success(listOf("Sulawesi Selatan"))

    override suspend fun cities(province: String): Outcome<List<String>> =
        Outcome.Success(listOf("Kota Makassar"))

    override suspend fun fetchAndStage(
        forceRefresh: Boolean,
        monthsAhead: Int,
        autoApproveNew: Boolean,
        adminId: String?,
        ip: String?,
    ): Outcome<SyncFetchResult> = Outcome.Success(lastFetch)

    override suspend fun preview(): List<SyncCandidate> = previewItems

    override suspend fun approve(
        candidateIds: List<String>,
        confirmConflicts: Boolean,
        adminId: String?,
        ip: String?,
    ): Outcome<SyncApplyResult> = Outcome.Success(
        SyncApplyResult(applied = candidateIds.size, pending = 0),
    )

    override suspend fun reject(
        candidateIds: List<String>,
        adminId: String?,
        ip: String?,
    ): Outcome<Unit> = Outcome.Success(Unit)
}

class FakeRamadhanRepository : RamadhanRepository {
    private val configState = kotlinx.coroutines.flow.MutableStateFlow(RamadhanConfig())
    private val officersState =
        kotlinx.coroutines.flow.MutableStateFlow<List<RamadhanOfficerAssignment>>(emptyList())

    override fun observeConfig() = configState
    override fun observeOfficers() = officersState
    override suspend fun getConfig() = configState.value
    override suspend fun getOfficers() = officersState.value

    override suspend fun updateConfig(
        config: RamadhanConfig,
        adminId: String?,
        ip: String?,
    ): Outcome<RamadhanConfig> {
        if (config.nights !in RamadhanConfig.MIN_NIGHTS..RamadhanConfig.MAX_NIGHTS) {
            return Outcome.Failure(DomainError.Validation("nights", "Jumlah malam harus 29 atau 30"))
        }
        if (config.imsakOffsetMinutes !in
            RamadhanConfig.MIN_IMSAK_OFFSET_MINUTES..RamadhanConfig.MAX_IMSAK_OFFSET_MINUTES
        ) {
            return Outcome.Failure(
                DomainError.Validation("imsakOffsetMinutes", "Offset Imsak tidak valid"),
            )
        }
        val saved = config.copy(updatedAt = 1L)
        configState.value = saved
        return Outcome.Success(saved)
    }

    override suspend fun replaceOfficers(
        assignments: Map<Pair<LocalDate, RamadhanRole>, String>,
        adminId: String?,
        ip: String?,
    ): Outcome<List<RamadhanOfficerAssignment>> {
        val firstNight = configState.value.firstNightDate
            ?: return Outcome.Failure(
                DomainError.Validation("firstNightDate", "Atur tanggal malam pertama Tarawih."),
            )
        val lastNight = firstNight.plusDays(configState.value.effectiveNights.toLong() - 1)
        if (assignments.keys.any { (date, _) -> date.isBefore(firstNight) || date.isAfter(lastNight) }) {
            return Outcome.Failure(DomainError.Validation("date", "Tanggal di luar rentang Ramadhan"))
        }
        val saved = assignments.entries.mapIndexed { index, (key, officerId) ->
            RamadhanOfficerAssignment(
                id = "ro-${index + 1}",
                date = key.first,
                role = key.second,
                officerId = officerId,
            )
        }
        officersState.value = saved
        return Outcome.Success(saved)
    }
}

class FakePowerDeviceClient(
    var statusResult: Outcome<PowerDeviceStatus> = Outcome.Success(
        PowerDeviceStatus(
            relayOn = false,
            deviceName = "Sound System Uji",
            firmware = "1.0.0-test",
            ip = "192.168.1.50",
            rssiDbm = -55,
            uptimeSeconds = 120,
        ),
    ),
) : PowerDeviceClient {
    val calls = mutableListOf<String>()
    var timeResult: Outcome<PowerDeviceTime> = Outcome.Success(
        PowerDeviceTime(
            epochSeconds = 1_797_595_200L,
            chip = "DS3231",
            valid = true,
        ),
    )
    var setTimeResult: Outcome<Unit> = Outcome.Success(Unit)
    var lastSetEpochSeconds: Long? = null

    override suspend fun status(config: PowerConfig): Outcome<PowerDeviceStatus> {
        calls += "status"
        return statusResult
    }

    override suspend fun setRelay(config: PowerConfig, on: Boolean): Outcome<PowerDeviceStatus> {
        calls += if (on) "on" else "off"
        return when (val current = statusResult) {
            is Outcome.Failure -> current
            is Outcome.Success -> {
                val next = current.value.copy(relayOn = on)
                statusResult = Outcome.Success(next)
                Outcome.Success(next)
            }
        }
    }

    override suspend fun time(config: PowerConfig): Outcome<PowerDeviceTime> {
        calls += "time"
        return timeResult
    }

    override suspend fun setTime(config: PowerConfig, epochSeconds: Long): Outcome<Unit> {
        calls += "setTime"
        lastSetEpochSeconds = epochSeconds
        return setTimeResult
    }
}

class FakePengajianRepository(
    private val directory: File = File(
        System.getProperty("java.io.tmpdir"),
        "smms-pengajian-${UUID.randomUUID()}",
    ),
) : PengajianRepository {
    private val state = kotlinx.coroutines.flow.MutableStateFlow<List<PengajianEvent>>(emptyList())

    /** Set this to simulate an image-processor rejection in route tests. */
    var rejectImage: DomainError? = null

    override fun observeAll(): Flow<List<PengajianEvent>> = state

    override suspend fun get(id: String): PengajianEvent? =
        state.value.firstOrNull { it.id == id }

    override suspend fun create(
        event: PengajianEvent,
        adminId: String?,
        ip: String?,
    ): Outcome<PengajianEvent> {
        Validators.pengajianEvent(event)?.let { return Outcome.Failure(it) }
        val saved = event.copy(
            id = event.id.ifBlank { UUID.randomUUID().toString() },
            title = event.title.trim(),
            createdAt = 1L,
            updatedAt = 1L,
        )
        if (state.value.any { it.id == saved.id }) {
            return Outcome.Failure(DomainError.Duplicate("Pengajian dengan ID tersebut sudah ada"))
        }
        state.value = state.value + saved
        return Outcome.Success(saved)
    }

    override suspend fun update(
        event: PengajianEvent,
        adminId: String?,
        ip: String?,
    ): Outcome<PengajianEvent> {
        Validators.pengajianEvent(event)?.let { return Outcome.Failure(it) }
        val existing = state.value.firstOrNull { it.id == event.id }
            ?: return Outcome.Failure(DomainError.NotFound("Pengajian tidak ditemukan"))
        val saved = event.copy(
            title = event.title.trim(),
            updatedAt = 2L,
            imageVersion = existing.imageVersion,
            imagePath = existing.imagePath,
        )
        state.value = state.value.map { if (it.id == saved.id) saved else it }
        return Outcome.Success(saved)
    }

    override suspend fun delete(
        id: String,
        adminId: String?,
        ip: String?,
    ): Outcome<Unit> {
        if (state.value.none { it.id == id }) {
            return Outcome.Failure(DomainError.NotFound("Pengajian tidak ditemukan"))
        }
        state.value = state.value.filterNot { it.id == id }
        deleteFiles(id)
        return Outcome.Success(Unit)
    }

    override suspend fun saveImage(
        id: String,
        bytes: ByteArray,
        target: DisplayResolution,
        adminId: String?,
        ip: String?,
    ): Outcome<PengajianEvent> {
        if (!target.detected) {
            return Outcome.Failure(DomainError.Conflict("Resolusi TV belum terdeteksi"))
        }
        rejectImage?.let { return Outcome.Failure(it) }
        if (bytes.isEmpty()) {
            return Outcome.Failure(DomainError.Validation("file", "File gambar wajib diunggah"))
        }
        val existing = state.value.firstOrNull { it.id == id }
            ?: return Outcome.Failure(DomainError.NotFound("Pengajian tidak ditemukan"))
        directory.mkdirs()
        val version = (existing.imageVersion ?: 0L) + 1L
        val file = File(directory, "pengajian-$id-$version.jpg")
        file.writeBytes(bytes)
        val saved = existing.copy(imageVersion = version, imagePath = file.absolutePath, updatedAt = 3L)
        state.value = state.value.map { if (it.id == saved.id) saved else it }
        return Outcome.Success(saved)
    }

    override suspend fun deleteImage(
        id: String,
        adminId: String?,
        ip: String?,
    ): Outcome<PengajianEvent> {
        val existing = state.value.firstOrNull { it.id == id }
            ?: return Outcome.Failure(DomainError.NotFound("Pengajian tidak ditemukan"))
        deleteFiles(id)
        val saved = existing.copy(imageVersion = null, imagePath = null, updatedAt = 4L)
        state.value = state.value.map { if (it.id == saved.id) saved else it }
        return Outcome.Success(saved)
    }

    fun seed(event: PengajianEvent) {
        state.value = state.value + event
    }

    private fun deleteFiles(id: String) {
        directory.listFiles { file -> file.name.startsWith("pengajian-$id-") }
            ?.forEach { it.delete() }
    }
}

class TestFixture(
    val clock: TestClock = TestClock(Instant.parse("2026-12-05T00:00:00Z")),
    val audioPreview: AudioPreviewPlayer = NoopAudioPreviewPlayer,
    val focusBackground: FocusBackgroundRepository = NoopFocusBackgroundRepository,
    val focusPreview: FocusPreviewController = NoopFocusPreviewController,
    val timeSync: TimeSync? = null,
) {
    val store = FakeStore()
    val hasher = PasswordHasher(cost = 4)
    val settings = FakeSettingsRepository(store)
    val powerClient = FakePowerDeviceClient()
    val power = PowerSwitchService(settings, powerClient, clock)
    val background = FakeDisplayBackgroundRepository()
    val backup = FakeBackupService()
    val inspirations = FakeInspirationRepository()
    val media = FakeMediaRepository()
    val adminRepository = FakeAdminRepository(store, clock)
    val sessionRepository = FakeSessionRepository(store)
    val auditRepository = FakeAuditRepository(store, clock)
    val mosqueRepository = FakeMosqueRepository(store, clock, auditRepository)
    val prayerRepository = FakePrayerRepository(store, clock)
    val iqamahRepository = FakeIqamahRepository(store)
    val officerRepository = FakeOfficerRepository(store, clock)
    val assignmentRepository = FakeAssignmentRepository(store, clock)
    val fridayRepository = FakeFridayRepository(store, clock)
    val ramadhanRepository = FakeRamadhanRepository()
    val pengajianRepository = FakePengajianRepository()
    val announcementRepository = FakeAnnouncementRepository(store, clock)
    val displayConfigRepository = FakeDisplayConfigRepository(store)
    val sync = FakeSyncService()
    val setupPin = SetupPinManager(settings, hasher)
    val auth = AuthService(
        admins = adminRepository,
        sessions = sessionRepository,
        settings = settings,
        setupPin = setupPin,
        hasher = hasher,
        audit = auditRepository,
        clock = clock,
        rateLimiter = LoginRateLimiter(clock),
    )
    val api = SmmsApi(
        version = "1.0.0-test",
        networkUrl = { "http://192.168.1.20:8080" },
        networkIp = { "192.168.1.20" },
        networkPort = { 8080 },
        networkConnected = { true },
        homeLauncher = { store.homeLauncher },
        qrPng = { byteArrayOf(1, 2, 3) },
        auth = auth,
        setupPin = setupPin,
        csrf = CsrfService(),
        ipAllowlist = IpAllowlist(),
        mosques = mosqueRepository,
        prayers = prayerRepository,
        iqamah = iqamahRepository,
        officers = officerRepository,
        assignments = assignmentRepository,
        friday = fridayRepository,
        ramadhan = ramadhanRepository,
        pengajian = pengajianRepository,
        announcements = announcementRepository,
        display = displayConfigRepository,
        background = background,
        focusBackground = focusBackground,
        focusPreview = focusPreview,
        inspirations = inspirations,
        media = media,
        audioPreview = audioPreview,
        backup = backup,
        settings = settings,
        sync = sync,
        power = power,
        admins = adminRepository,
        audit = auditRepository,
        clock = clock,
        timeSync = timeSync,
        uptimeMillis = { 120_000L },
        tvResolution = { store.tvResolution },
    )

    suspend fun seedAdmin(
        username: String = "admin",
        password: String = "password123",
    ) {
        adminRepository.create(
            AdminAccount(
                id = "",
                username = username,
                passwordHash = hasher.hash(password),
                isActive = true,
                createdAt = clock.nowMillis(),
                updatedAt = clock.nowMillis(),
                lastLoginAt = null,
            ),
        )
        settings.put(AppSettingKeys.SETUP_COMPLETED, "true")
    }
}
