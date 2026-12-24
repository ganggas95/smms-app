package com.alhikmah.smms.domain.repository

import com.alhikmah.smms.domain.Outcome
import com.alhikmah.smms.domain.model.AdminAccount
import com.alhikmah.smms.domain.model.AdminSession
import com.alhikmah.smms.domain.model.Announcement
import com.alhikmah.smms.domain.model.AuditEntry
import com.alhikmah.smms.domain.model.AudioMarker
import com.alhikmah.smms.domain.model.AuxiliaryTime
import com.alhikmah.smms.domain.model.DisplayConfig
import com.alhikmah.smms.domain.model.FridayConfig
import com.alhikmah.smms.domain.model.FridayAssignment
import com.alhikmah.smms.domain.model.FridayRole
import com.alhikmah.smms.domain.model.FridayService
import com.alhikmah.smms.domain.model.IqamahOverride
import com.alhikmah.smms.domain.model.IqamahRule
import com.alhikmah.smms.domain.model.MosqueProfile
import com.alhikmah.smms.domain.model.Officer
import com.alhikmah.smms.domain.model.OfficerAssignment
import com.alhikmah.smms.domain.model.PengajianEvent
import com.alhikmah.smms.domain.model.PrayerName
import com.alhikmah.smms.domain.model.PrayerSchedule
import com.alhikmah.smms.domain.model.RamadhanConfig
import com.alhikmah.smms.domain.model.RamadhanOfficerAssignment
import com.alhikmah.smms.domain.model.RamadhanRole
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow

interface MosqueRepository {
    fun observeProfile(): Flow<MosqueProfile?>
    suspend fun getProfile(): MosqueProfile?
    suspend fun updateProfile(
        profile: MosqueProfile,
        adminId: String? = null,
        ip: String? = null,
    ): Outcome<MosqueProfile>

    suspend fun saveLogo(
        bytes: ByteArray,
        adminId: String? = null,
        ip: String? = null,
    ): Outcome<MosqueProfile>

    suspend fun deleteLogo(
        adminId: String? = null,
        ip: String? = null,
    ): Outcome<MosqueProfile>
}

interface PrayerRepository {
    fun observeDay(date: LocalDate): Flow<List<PrayerSchedule>>
    fun observeRange(start: LocalDate, end: LocalDate): Flow<List<PrayerSchedule>>
    suspend fun getDay(date: LocalDate): List<PrayerSchedule>
    suspend fun getRange(start: LocalDate, end: LocalDate): List<PrayerSchedule>
    suspend fun upsert(
        schedule: PrayerSchedule,
        adminId: String? = null,
        ip: String? = null,
    ): Outcome<PrayerSchedule>
    suspend fun upsertAll(
        schedules: List<PrayerSchedule>,
        adminId: String? = null,
        ip: String? = null,
    ): Outcome<List<PrayerSchedule>>
    suspend fun delete(
        id: String,
        adminId: String? = null,
        ip: String? = null,
    ): Outcome<Unit>

    fun observeAuxiliaryRange(start: LocalDate, end: LocalDate): Flow<List<AuxiliaryTime>>
    suspend fun getAuxiliaryRange(start: LocalDate, end: LocalDate): List<AuxiliaryTime>
    suspend fun upsertAuxiliary(
        time: AuxiliaryTime,
        adminId: String? = null,
        ip: String? = null,
    ): Outcome<AuxiliaryTime>
    suspend fun deleteAuxiliary(
        id: String,
        adminId: String? = null,
        ip: String? = null,
    ): Outcome<Unit>
}

interface IqamahRepository {
    fun observeRules(): Flow<List<IqamahRule>>
    fun observeOverrides(date: LocalDate): Flow<List<IqamahOverride>>
    suspend fun getRules(): List<IqamahRule>
    suspend fun getOverrides(date: LocalDate): List<IqamahOverride>
    suspend fun updateRule(
        rule: IqamahRule,
        adminId: String? = null,
        ip: String? = null,
    ): Outcome<IqamahRule>
    suspend fun setOverride(
        override: IqamahOverride,
        adminId: String? = null,
        ip: String? = null,
    ): Outcome<IqamahOverride>
    suspend fun deleteOverride(
        id: String,
        adminId: String? = null,
        ip: String? = null,
    ): Outcome<Unit>
}

interface OfficerRepository {
    fun observeAll(): Flow<List<Officer>>
    fun observeActive(): Flow<List<Officer>>
    suspend fun get(id: String): Officer?
    suspend fun create(
        officer: Officer,
        adminId: String? = null,
        ip: String? = null,
    ): Outcome<Officer>
    suspend fun update(
        officer: Officer,
        adminId: String? = null,
        ip: String? = null,
    ): Outcome<Officer>
    suspend fun archive(
        id: String,
        adminId: String? = null,
        ip: String? = null,
    ): Outcome<Unit>
}

interface AssignmentRepository {
    fun observeDay(date: LocalDate): Flow<List<OfficerAssignment>>
    suspend fun getDay(date: LocalDate): List<OfficerAssignment>
    suspend fun find(date: LocalDate, prayer: PrayerName): OfficerAssignment?
    suspend fun save(
        assignment: OfficerAssignment,
        adminId: String? = null,
        ip: String? = null,
    ): Outcome<OfficerAssignment>
    suspend fun remove(
        id: String,
        adminId: String? = null,
        ip: String? = null,
    ): Outcome<Unit>
}

interface RamadhanRepository {
    fun observeConfig(): Flow<RamadhanConfig>
    fun observeOfficers(): Flow<List<RamadhanOfficerAssignment>>
    suspend fun getConfig(): RamadhanConfig
    suspend fun getOfficers(): List<RamadhanOfficerAssignment>
    suspend fun updateConfig(
        config: RamadhanConfig,
        adminId: String? = null,
        ip: String? = null,
    ): Outcome<RamadhanConfig>
    suspend fun replaceOfficers(
        assignments: Map<Pair<LocalDate, RamadhanRole>, String>,
        adminId: String? = null,
        ip: String? = null,
    ): Outcome<List<RamadhanOfficerAssignment>>
}

interface PengajianRepository {
    fun observeAll(): Flow<List<PengajianEvent>>
    suspend fun get(id: String): PengajianEvent?
    suspend fun create(
        event: PengajianEvent,
        adminId: String? = null,
        ip: String? = null,
    ): Outcome<PengajianEvent>
    suspend fun update(
        event: PengajianEvent,
        adminId: String? = null,
        ip: String? = null,
    ): Outcome<PengajianEvent>
    suspend fun delete(
        id: String,
        adminId: String? = null,
        ip: String? = null,
    ): Outcome<Unit>
    suspend fun saveImage(
        id: String,
        bytes: ByteArray,
        // Optional: only used to downscale a banner that is larger than the TV panel.
        target: com.alhikmah.smms.domain.model.DisplayResolution =
            com.alhikmah.smms.domain.model.DisplayResolution.UNKNOWN,
        adminId: String? = null,
        ip: String? = null,
    ): Outcome<PengajianEvent>
    suspend fun deleteImage(
        id: String,
        adminId: String? = null,
        ip: String? = null,
    ): Outcome<PengajianEvent>
}

interface FridayRepository {
    fun observeUpcoming(fromDate: LocalDate, limit: Int = 10): Flow<List<FridayService>>
    fun observeAssignments(serviceId: String): Flow<List<FridayAssignment>>
    suspend fun getByDate(date: LocalDate): FridayService?
    suspend fun getById(id: String): FridayService?
    suspend fun getAssignments(serviceId: String): List<FridayAssignment>
    suspend fun save(
        service: FridayService,
        assignments: Map<FridayRole, String?>,
        adminId: String? = null,
        ip: String? = null,
    ): Outcome<FridayService>
    suspend fun delete(
        id: String,
        adminId: String? = null,
        ip: String? = null,
    ): Outcome<Unit>

    fun observeConfig(): Flow<FridayConfig>
    suspend fun getConfig(): FridayConfig
    suspend fun updateConfig(
        config: FridayConfig,
        adminId: String? = null,
        ip: String? = null,
    ): Outcome<FridayConfig>
}

interface AnnouncementRepository {
    fun observeActive(nowMillis: Long): Flow<List<Announcement>>
    fun observeAll(): Flow<List<Announcement>>
    suspend fun activeNow(nowMillis: Long): List<Announcement>
    suspend fun create(
        announcement: Announcement,
        adminId: String? = null,
        ip: String? = null,
    ): Outcome<Announcement>
    suspend fun update(
        announcement: Announcement,
        adminId: String? = null,
        ip: String? = null,
    ): Outcome<Announcement>
    suspend fun archive(
        id: String,
        adminId: String? = null,
        ip: String? = null,
    ): Outcome<Unit>
}

interface DisplayConfigRepository {
    fun observeAll(): Flow<List<DisplayConfig>>
    suspend fun getAll(): List<DisplayConfig>
    suspend fun updateAll(
        configs: List<DisplayConfig>,
        adminId: String? = null,
        ip: String? = null,
    ): Outcome<List<DisplayConfig>>
}

interface DisplayBackgroundRepository {
    fun observe(): Flow<com.alhikmah.smms.domain.model.DisplayBackground>
    suspend fun get(): com.alhikmah.smms.domain.model.DisplayBackground
    suspend fun update(
        config: com.alhikmah.smms.domain.model.DisplayBackground,
        adminId: String? = null,
        ip: String? = null,
    ): Outcome<com.alhikmah.smms.domain.model.DisplayBackground>
    suspend fun saveImage(
        bytes: ByteArray,
        adminId: String? = null,
        ip: String? = null,
    ): Outcome<com.alhikmah.smms.domain.model.DisplayBackground>
    suspend fun deleteImage(
        adminId: String? = null,
        ip: String? = null,
    ): Outcome<com.alhikmah.smms.domain.model.DisplayBackground>
}

interface FocusBackgroundRepository {
    fun observe(): Flow<com.alhikmah.smms.domain.model.FocusBackground>
    suspend fun get(): com.alhikmah.smms.domain.model.FocusBackground
    suspend fun update(
        opacityPercent: Int,
        panelOpacityPercent: Int,
        adminId: String? = null,
        ip: String? = null,
    ): Outcome<com.alhikmah.smms.domain.model.FocusBackground>
    suspend fun saveImage(
        bytes: ByteArray,
        adminId: String? = null,
        ip: String? = null,
    ): Outcome<com.alhikmah.smms.domain.model.FocusBackground>
    suspend fun deleteImage(
        adminId: String? = null,
        ip: String? = null,
    ): Outcome<com.alhikmah.smms.domain.model.FocusBackground>
}

interface InspirationRepository {
    fun observeActive(): Flow<List<com.alhikmah.smms.domain.model.InspirationItem>>
    fun observeAll(): Flow<List<com.alhikmah.smms.domain.model.InspirationItem>>
    suspend fun getAll(): List<com.alhikmah.smms.domain.model.InspirationItem>
    suspend fun create(
        item: com.alhikmah.smms.domain.model.InspirationItem,
        adminId: String? = null,
        ip: String? = null,
    ): Outcome<com.alhikmah.smms.domain.model.InspirationItem>
    suspend fun update(
        item: com.alhikmah.smms.domain.model.InspirationItem,
        adminId: String? = null,
        ip: String? = null,
    ): Outcome<com.alhikmah.smms.domain.model.InspirationItem>
    suspend fun delete(
        id: String,
        adminId: String? = null,
        ip: String? = null,
    ): Outcome<Unit>
}

interface MediaRepository {
    fun observeAssets(): Flow<List<com.alhikmah.smms.domain.model.MediaAsset>>
    fun observeAudioEvents(): Flow<List<com.alhikmah.smms.domain.model.AudioEvent>>
    fun observeAudioPriorityEvents(): Flow<List<com.alhikmah.smms.domain.model.AudioPriorityEvent>>
    fun observeAudioMarkers(): Flow<List<AudioMarker>>
    fun observeMediaSlides(): Flow<List<com.alhikmah.smms.domain.model.MediaSlide>>
    suspend fun getAssets(): List<com.alhikmah.smms.domain.model.MediaAsset>
    suspend fun getAsset(id: String): com.alhikmah.smms.domain.model.MediaAsset?
    suspend fun getAudioEvents(): List<com.alhikmah.smms.domain.model.AudioEvent>
    suspend fun getAudioPriorityEvents(): List<com.alhikmah.smms.domain.model.AudioPriorityEvent>
    suspend fun getAudioMarkers(): List<AudioMarker>
    suspend fun getMediaSlides(): List<com.alhikmah.smms.domain.model.MediaSlide>
    suspend fun createAsset(
        kind: com.alhikmah.smms.domain.model.MediaKind,
        category: com.alhikmah.smms.domain.model.MediaCategory?,
        title: String,
        extension: String,
        bytes: ByteArray,
        adminId: String? = null,
        ip: String? = null,
    ): Outcome<com.alhikmah.smms.domain.model.MediaAsset>
    suspend fun deleteAsset(
        id: String,
        adminId: String? = null,
        ip: String? = null,
    ): Outcome<Unit>
    suspend fun replaceAudioEvents(
        events: List<com.alhikmah.smms.domain.model.AudioEvent>,
        adminId: String? = null,
        ip: String? = null,
    ): Outcome<List<com.alhikmah.smms.domain.model.AudioEvent>>
    suspend fun replaceAudioPriorityEvents(
        events: List<com.alhikmah.smms.domain.model.AudioPriorityEvent>,
        adminId: String? = null,
        ip: String? = null,
    ): Outcome<List<com.alhikmah.smms.domain.model.AudioPriorityEvent>>
    suspend fun replaceAudioMarkers(
        markers: List<AudioMarker>,
        adminId: String? = null,
        ip: String? = null,
    ): Outcome<List<AudioMarker>>
    suspend fun saveMediaSlide(
        slide: com.alhikmah.smms.domain.model.MediaSlide,
        adminId: String? = null,
        ip: String? = null,
    ): Outcome<com.alhikmah.smms.domain.model.MediaSlide>
    suspend fun deleteMediaSlide(
        id: String,
        adminId: String? = null,
        ip: String? = null,
    ): Outcome<Unit>
}

interface SettingsRepository {
    fun observe(key: String): Flow<String?>
    suspend fun get(key: String): String?
    suspend fun put(key: String, value: String)
    suspend fun isSetupCompleted(): Boolean
}

interface AdminRepository {
    suspend fun count(): Int
    suspend fun findById(id: String): AdminAccount?
    suspend fun findByUsername(username: String): AdminAccount?
    suspend fun create(
        admin: AdminAccount,
        adminId: String? = null,
        ip: String? = null,
    ): Outcome<AdminAccount>
    suspend fun updateLastLogin(id: String, atMillis: Long)
    suspend fun updatePassword(id: String, passwordHash: String, atMillis: Long)
}

interface SessionRepository {
    suspend fun insert(session: AdminSession): Outcome<AdminSession>
    suspend fun findByHash(tokenHash: String): AdminSession?
    suspend fun touch(tokenHash: String, atMillis: Long)
    suspend fun delete(tokenHash: String)
    suspend fun deleteForAdmin(adminId: String)
    suspend fun deleteExpired(nowMillis: Long)
}

interface AuditRepository {
    suspend fun record(
        adminId: String?,
        action: String,
        entityType: String,
        entityId: String?,
        summary: Map<String, String?> = emptyMap(),
        ip: String? = null,
    ): Outcome<Unit>
    fun observePage(limit: Int, offset: Int): Flow<List<AuditEntry>>
    suspend fun count(): Int
}
