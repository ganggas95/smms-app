package com.alhikmah.smms.sync

import androidx.room.withTransaction
import com.alhikmah.smms.data.db.AppDatabase
import com.alhikmah.smms.data.db.DbFormats
import com.alhikmah.smms.data.db.entity.AuxiliaryTimeEntity
import com.alhikmah.smms.data.db.entity.PrayerScheduleEntity
import com.alhikmah.smms.data.db.entity.SyncCandidateEntity
import com.alhikmah.smms.data.db.entity.SyncMetadataEntity
import com.alhikmah.smms.data.db.entity.SyncMonthCacheEntity
import com.alhikmah.smms.domain.DomainError
import com.alhikmah.smms.domain.Outcome
import com.alhikmah.smms.domain.model.AuxiliaryTimeName
import com.alhikmah.smms.domain.model.PrayerName
import com.alhikmah.smms.domain.repository.AuditRepository
import com.alhikmah.smms.domain.repository.MosqueRepository
import com.alhikmah.smms.domain.repository.SettingsRepository
import com.alhikmah.smms.domain.settings.AppSettingKeys
import com.alhikmah.smms.platform.AppClock
import com.alhikmah.smms.sync.model.ProviderMonth
import com.alhikmah.smms.sync.model.SyncApplyResult
import com.alhikmah.smms.sync.model.SyncCandidate
import com.alhikmah.smms.sync.model.SyncCandidateKind
import com.alhikmah.smms.sync.model.SyncConfig
import com.alhikmah.smms.sync.model.SyncFetchResult
import com.alhikmah.smms.sync.model.SyncLocation
import com.alhikmah.smms.sync.model.SyncStatus
import com.alhikmah.smms.sync.provider.PrayerScheduleProvider
import com.alhikmah.smms.sync.provider.equran.EquranTimezones
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.util.UUID
import kotlinx.coroutines.sync.Mutex

/**
 * Orchestrates fetching, caching, previewing, and applying EQuran.id schedules. It never writes
 * prayer times directly from a provider response: admin approval (or explicit auto-approve for new
 * rows) is always required.
 */
class EquranSyncService(
    private val database: AppDatabase,
    private val provider: PrayerScheduleProvider,
    private val settings: SettingsRepository,
    private val mosques: MosqueRepository,
    private val clock: AppClock,
    private val audit: AuditRepository,
    private val scheduler: SyncScheduler? = null,
    private val cacheTtlMillis: Long = CACHE_TTL_MILLIS,
) : SyncService {
    private val syncDao = database.syncDao()
    private val prayerDao = database.prayerScheduleDao()
    private val auxiliaryDao = database.auxiliaryTimeDao()
    private val mutex = Mutex()

    private var provinceCache: CacheEntry<List<String>>? = null
    private val cityCache = mutableMapOf<String, CacheEntry<List<String>>>()

    override suspend fun config(): SyncConfig = readConfig()

    override suspend fun saveConfig(
        config: SyncConfig,
        acceptSource: Boolean,
        adminId: String?,
        ip: String?,
    ): Outcome<SyncConfig> {
        val providerId = config.provider.trim().uppercase()
        if (providerId != SyncConfig.PROVIDER_NONE && providerId != SyncConfig.PROVIDER_EQURAN) {
            return Outcome.Failure(DomainError.Validation("provider", "Provider tidak dikenal"))
        }
        if (providerId == SyncConfig.PROVIDER_NONE) {
            val saved = config.copy(
                provider = providerId,
                autoSync = false,
                termsAcceptedAt = config.termsAcceptedAt,
                termsVersion = config.termsVersion,
            )
            return writeConfig(saved, clearPending = true, adminId = adminId, ip = ip)
        }

        val province = config.province?.trim().orEmpty()
        val kabkota = config.kabkota?.trim().orEmpty()
        if (province.isBlank() || kabkota.isBlank()) {
            return Outcome.Failure(
                DomainError.Validation("location", "Provinsi dan kabupaten/kota wajib dipilih"),
            )
        }
        val timezone = EquranTimezones.forProvince(province)
            ?: return Outcome.Failure(
                DomainError.Validation(
                    "province",
                    "Provinsi belum didukung EQuran.id. Gunakan input manual/CSV.",
                ),
            )
        val profile = mosques.getProfile()
            ?: return Outcome.Failure(DomainError.Validation("mosque", "Profil masjid belum tersedia"))
        val profileZone = runCatching { ZoneId.of(profile.timezone) }.getOrNull()
            ?: return Outcome.Failure(DomainError.Validation("timezone", "Timezone profil tidak valid"))
        if (profileZone != ZoneId.of(timezone)) {
            return Outcome.Failure(
                DomainError.TimezoneMismatch(
                    "Timezone kota $timezone tidak sama dengan profil masjid ${profile.timezone}",
                ),
            )
        }

        val existing = readConfig()
        val acceptedAt = when {
            acceptSource -> clock.nowMillis()
            existing.termsAcceptedAt != null -> existing.termsAcceptedAt
            config.termsAcceptedAt != null -> config.termsAcceptedAt
            else -> null
        } ?: return Outcome.Failure(
            DomainError.SourceAckRequired(
                "Setujui sumber data EQuran.id/Bimas Islam Kemenag sebelum mengaktifkan sync",
            ),
        )

        val saved = config.copy(
            provider = SyncConfig.PROVIDER_EQURAN,
            province = province,
            kabkota = kabkota,
            timezone = timezone,
            autoSync = config.autoSync,
            autoApproveNew = config.autoApproveNew,
            termsAcceptedAt = acceptedAt,
            termsVersion = SyncConfig.TERMS_VERSION,
        )
        return writeConfig(saved, clearPending = true, adminId = adminId, ip = ip)
    }

    override suspend fun status(): SyncStatus {
        val config = readConfig()
        val profile = mosques.getProfile()
        val location = if (config.province != null && config.kabkota != null) {
            SyncLocation(
                province = config.province,
                kabkota = config.kabkota,
                timezone = config.timezone
                    ?: EquranTimezones.forProvince(config.province).orEmpty(),
            )
        } else {
            null
        }
        val timezoneMatches = location != null &&
            profile?.timezone != null &&
            runCatching {
                ZoneId.of(location.timezone) == ZoneId.of(profile.timezone)
            }.getOrDefault(false)
        val metadata = syncDao.getMetadata(provider.id)
        val pending = syncDao.countPendingCandidates()
        val fallbackLastSuccess = settings.get(AppSettingKeys.SYNC_LAST_SUCCESS_AT)?.toLongOrNull()
        return SyncStatus(
            provider = config.provider,
            enabled = config.isEquran,
            location = location,
            mosqueTimezone = profile?.timezone,
            timezoneMatches = timezoneMatches,
            autoSync = config.autoSync,
            autoApproveNew = config.autoApproveNew,
            lastAttemptAt = metadata?.lastAttemptAt,
            lastSuccessAt = metadata?.lastSuccessAt ?: fallbackLastSuccess,
            status = metadata?.status ?: if (config.isEquran) "IDLE" else "DISABLED",
            error = metadata?.errorMessage,
            pendingCount = pending,
        )
    }

    override suspend fun provinces(): Outcome<List<String>> {
        val cached = provinceCache
        if (cached != null && cached.expiresAt > clock.nowMillis()) {
            return Outcome.Success(cached.value)
        }
        return when (val result = provider.provinces()) {
            is Outcome.Failure -> result
            is Outcome.Success -> {
                provinceCache = CacheEntry(
                    result.value,
                    clock.nowMillis() + LOCATION_CACHE_MILLIS,
                )
                result
            }
        }
    }

    override suspend fun cities(province: String): Outcome<List<String>> {
        val key = province.trim().lowercase()
        val cached = cityCache[key]
        if (cached != null && cached.expiresAt > clock.nowMillis()) {
            return Outcome.Success(cached.value)
        }
        return when (val result = provider.cities(province)) {
            is Outcome.Failure -> result
            is Outcome.Success -> {
                cityCache[key] = CacheEntry(
                    result.value,
                    clock.nowMillis() + LOCATION_CACHE_MILLIS,
                )
                result
            }
        }
    }

    override suspend fun fetchAndStage(
        forceRefresh: Boolean,
        monthsAhead: Int,
        autoApproveNew: Boolean,
        adminId: String?,
        ip: String?,
    ): Outcome<SyncFetchResult> {
        if (!mutex.tryLock()) {
            return Outcome.Failure(DomainError.SyncInProgress("Sinkronisasi sedang berjalan"))
        }
        return try {
            fetchLocked(forceRefresh, monthsAhead, autoApproveNew, adminId, ip)
        } catch (error: DomainError) {
            markError(error)
            Outcome.Failure(error)
        } catch (error: Exception) {
            val storage = DomainError.Storage("Sinkronisasi gagal", error)
            markError(storage)
            Outcome.Failure(storage)
        } finally {
            mutex.unlock()
        }
    }

    override suspend fun preview(): List<SyncCandidate> =
        syncDao.getPendingCandidates().mapNotNull { it.toDomainOrNull() }

    override suspend fun approve(
        candidateIds: List<String>,
        confirmConflicts: Boolean,
        adminId: String?,
        ip: String?,
    ): Outcome<SyncApplyResult> {
        if (!mutex.tryLock()) {
            return Outcome.Failure(DomainError.SyncInProgress("Sinkronisasi sedang berjalan"))
        }
        return try {
            applyLocked(candidateIds, confirmConflicts, adminId, ip)
        } catch (error: DomainError) {
            Outcome.Failure(error)
        } catch (error: Exception) {
            Outcome.Failure(DomainError.Storage("Gagal menerapkan jadwal", error))
        } finally {
            mutex.unlock()
        }
    }

    override suspend fun reject(
        candidateIds: List<String>,
        adminId: String?,
        ip: String?,
    ): Outcome<Unit> {
        if (!mutex.tryLock()) {
            return Outcome.Failure(DomainError.SyncInProgress("Sinkronisasi sedang berjalan"))
        }
        return try {
            if (candidateIds.isEmpty()) {
                return Outcome.Failure(DomainError.Validation("candidateIds", "Pilih kandidat"))
            }
            val requested = candidateIds.toSet()
            val pending = syncDao.getPendingCandidates()
            val found = pending.filter { it.id in requested }
            if (found.size != requested.size) {
                return Outcome.Failure(DomainError.CandidateNotFound("Sebagian kandidat sudah tidak ada"))
            }
            val now = clock.nowMillis()
            database.withTransaction {
                found.forEach { syncDao.updateCandidateStatus(it.id, "REJECTED", null) }
                updateMetadataAfterResolution(now, adminId, ip)
                audit.record(
                    adminId = adminId,
                    action = "SYNC_REJECT",
                    entityType = "sync",
                    entityId = provider.id,
                    summary = mapOf("count" to found.size.toString()),
                    ip = ip,
                )
            }
            Outcome.Success(Unit)
        } catch (error: DomainError) {
            Outcome.Failure(error)
        } catch (error: Exception) {
            Outcome.Failure(DomainError.Storage("Gagal menolak kandidat", error))
        } finally {
            mutex.unlock()
        }
    }

    private suspend fun fetchLocked(
        forceRefresh: Boolean,
        monthsAhead: Int,
        autoApproveNew: Boolean,
        adminId: String?,
        ip: String?,
    ): Outcome<SyncFetchResult> {
        val config = readConfig()
        val prefix = ensureConfigured(config)
        val ahead = monthsAhead.coerceIn(0, 2)
        val now = clock.nowMillis()
        val profile = mosques.getProfile()
        val zone = runCatching { ZoneId.of(config.timezone ?: profile?.timezone.orEmpty()) }
            .getOrDefault(clock.zone())
        val current = YearMonth.from(clock.now().atZone(zone))
        val months = (0..ahead).map { current.plusMonths(it.toLong()) }

        val fetched = mutableListOf<ProviderMonth>()
        var usedCache = 0
        for (month in months) {
            val cache = syncDao.getMonthCache(
                provider = provider.id,
                province = prefix.first,
                kabkota = prefix.second,
                yearMonth = month.toString(),
            )
            if (!forceRefresh && cache != null && cache.expiresAt > now) {
                when (val parsed = provider.parseMonth(cache.payload, prefix.first, prefix.second, month)) {
                    is Outcome.Success -> {
                        fetched += parsed.value
                        usedCache++
                        continue
                    }
                    is Outcome.Failure -> Unit // ignore stale/invalid cache and fetch live
                }
            }
            val result = provider.month(prefix.first, prefix.second, month)
            when (result) {
                is Outcome.Failure -> throw result.error
                is Outcome.Success -> {
                    fetched += result.value
                    syncDao.upsertMonthCache(
                        SyncMonthCacheEntity(
                            provider = provider.id,
                            province = prefix.first,
                            kabkota = prefix.second,
                            yearMonth = month.toString(),
                            payload = result.value.rawJson,
                            fetchedAt = now,
                            expiresAt = now + cacheTtlMillis,
                        ),
                    )
                }
            }
        }

        val candidates = buildCandidates(fetched, now)
        val counts = candidates.groupingBy { it.kind() }.eachCount()
        var pendingCount = 0
        database.withTransaction {
            syncDao.deletePendingCandidates()
            if (candidates.isNotEmpty()) syncDao.upsertCandidates(candidates)
            pendingCount = syncDao.countPendingCandidates()
            val lastDate = fetched.flatMap { it.days }.maxOfOrNull { it.date }?.toString()
            syncDao.upsertMetadata(
                SyncMetadataEntity(
                    provider = provider.id,
                    lastAttemptAt = now,
                    lastSuccessAt = now,
                    lastImportedDate = lastDate,
                    status = if (pendingCount > 0) "PENDING_REVIEW" else "IDLE",
                    errorMessage = null,
                    providerVersion = PROVIDER_VERSION,
                    updatedAt = now,
                ),
            )
            settings.put(AppSettingKeys.SYNC_LAST_SUCCESS_AT, now.toString())
            settings.put(AppSettingKeys.SYNC_EQURAN_LAST_FETCH_AT, now.toString())
            audit.record(
                adminId = adminId,
                action = "SYNC_FETCH",
                entityType = "sync",
                entityId = provider.id,
                summary = mapOf(
                    "months" to months.joinToString(","),
                    "new" to (counts[SyncCandidateKind.NEW] ?: 0).toString(),
                    "update" to (counts[SyncCandidateKind.UPDATE] ?: 0).toString(),
                    "conflict" to (counts[SyncCandidateKind.CONFLICT] ?: 0).toString(),
                ),
                ip = ip,
            )
        }

        var applied = 0
        if (autoApproveNew) {
            val newIds = syncDao.getPendingCandidates()
                .filter { it.oldTime == null }
                .map { it.id }
            if (newIds.isNotEmpty()) {
                when (val appliedResult = applyLocked(newIds, confirmConflicts = false, adminId, ip)) {
                    is Outcome.Failure -> return appliedResult
                    is Outcome.Success -> applied = appliedResult.value.applied
                }
            }
            pendingCount = syncDao.countPendingCandidates()
        }

        return Outcome.Success(
            SyncFetchResult(
                months = months.map { it.toString() },
                newCount = counts[SyncCandidateKind.NEW] ?: 0,
                updateCount = counts[SyncCandidateKind.UPDATE] ?: 0,
                conflictCount = counts[SyncCandidateKind.CONFLICT] ?: 0,
                pendingCount = pendingCount,
                usedCacheCount = usedCache,
            ),
        )
    }

    private suspend fun applyLocked(
        candidateIds: List<String>,
        confirmConflicts: Boolean,
        adminId: String?,
        ip: String?,
    ): Outcome<SyncApplyResult> {
        if (candidateIds.isEmpty()) {
            return Outcome.Failure(DomainError.Validation("candidateIds", "Pilih kandidat"))
        }
        val requested = candidateIds.toSet()
        val pending = syncDao.getPendingCandidates()
        val found = pending.filter { it.id in requested }
        if (found.size != requested.size) {
            return Outcome.Failure(DomainError.CandidateNotFound("Sebagian kandidat sudah tidak ada"))
        }

        val conflicts = found.count { candidate ->
            if (AuxiliaryTimeName.fromId(candidate.prayerName) != null) {
                val existing = auxiliaryDao.find(candidate.prayerDate, candidate.prayerName)
                existing != null && existing.source != "SYNC"
            } else {
                val existing = prayerDao.find(candidate.prayerDate, candidate.prayerName)
                existing != null && existing.source != "SYNC"
            }
        }
        if (conflicts > 0 && !confirmConflicts) {
            return Outcome.Failure(
                DomainError.ConflictRequiresConfirmation(
                    "$conflicts jadwal lokal manual/CSV akan ditimpa. Konfirmasi diperlukan.",
                ),
            )
        }

        val now = clock.nowMillis()
        var applied = 0
        var remaining = 0
        database.withTransaction {
            for (candidate in found) {
                val auxiliary = AuxiliaryTimeName.fromId(candidate.prayerName)
                if (auxiliary != null) {
                    val existing = auxiliaryDao.find(candidate.prayerDate, auxiliary.id)
                    val entity = AuxiliaryTimeEntity(
                        id = existing?.id ?: UUID.randomUUID().toString(),
                        prayerDate = candidate.prayerDate,
                        timeName = auxiliary.id,
                        prayerTime = candidate.newTime,
                        source = "SYNC",
                        createdAt = existing?.createdAt ?: now,
                        updatedAt = now,
                        updatedBy = provider.id,
                    )
                    auxiliaryDao.upsert(entity)
                    syncDao.updateCandidateStatus(candidate.id, "APPROVED", now)
                    audit.record(
                        adminId = adminId,
                        action = "SYNC_APPLY",
                        entityType = "auxiliary_time",
                        entityId = entity.id,
                        summary = mapOf(
                            "date" to candidate.prayerDate,
                            "name" to auxiliary.id,
                            "oldTime" to existing?.prayerTime,
                            "newTime" to candidate.newTime,
                            "oldSource" to existing?.source,
                        ),
                        ip = ip,
                    )
                    applied++
                    continue
                }
                val existing = prayerDao.find(candidate.prayerDate, candidate.prayerName)
                val entity = PrayerScheduleEntity(
                    id = existing?.id ?: UUID.randomUUID().toString(),
                    prayerDate = candidate.prayerDate,
                    prayerName = candidate.prayerName,
                    prayerTime = candidate.newTime,
                    source = "SYNC",
                    isApproved = true,
                    createdAt = existing?.createdAt ?: now,
                    updatedAt = now,
                    updatedBy = provider.id,
                )
                prayerDao.upsert(entity)
                syncDao.updateCandidateStatus(candidate.id, "APPROVED", now)
                audit.record(
                    adminId = adminId,
                    action = "SYNC_APPLY",
                    entityType = "prayer_schedule",
                    entityId = entity.id,
                    summary = mapOf(
                        "date" to candidate.prayerDate,
                        "prayer" to candidate.prayerName,
                        "oldTime" to existing?.prayerTime,
                        "newTime" to candidate.newTime,
                        "oldSource" to existing?.source,
                    ),
                    ip = ip,
                )
                applied++
            }
            remaining = syncDao.countPendingCandidates()
            val maxApplied = found.maxOfOrNull { it.prayerDate }
            val metadata = syncDao.getMetadata(provider.id)
            syncDao.upsertMetadata(
                (metadata ?: SyncMetadataEntity(provider = provider.id)).copy(
                    lastAttemptAt = metadata?.lastAttemptAt ?: now,
                    lastSuccessAt = now,
                    lastImportedDate = maxApplied ?: metadata?.lastImportedDate,
                    status = if (remaining > 0) "PENDING_REVIEW" else "IDLE",
                    errorMessage = null,
                    providerVersion = PROVIDER_VERSION,
                    updatedAt = now,
                ),
            )
            settings.put(AppSettingKeys.SYNC_LAST_SUCCESS_AT, now.toString())
        }

        return Outcome.Success(SyncApplyResult(applied = applied, pending = remaining))
    }

    private suspend fun writeConfig(
        config: SyncConfig,
        clearPending: Boolean,
        adminId: String?,
        ip: String?,
    ): Outcome<SyncConfig> {
        val now = clock.nowMillis()
        database.withTransaction {
            settings.put(AppSettingKeys.SYNC_PROVIDER, config.provider)
            settings.put(AppSettingKeys.SYNC_EQURAN_PROVINCE, config.province.orEmpty())
            settings.put(AppSettingKeys.SYNC_EQURAN_KABKOTA, config.kabkota.orEmpty())
            settings.put(AppSettingKeys.SYNC_EQURAN_TIMEZONE, config.timezone.orEmpty())
            settings.put(AppSettingKeys.SYNC_EQURAN_AUTO_SYNC, config.autoSync.toString())
            settings.put(AppSettingKeys.SYNC_EQURAN_AUTO_APPROVE_NEW, config.autoApproveNew.toString())
            config.termsAcceptedAt?.let {
                settings.put(AppSettingKeys.SYNC_EQURAN_TERMS_ACCEPTED_AT, it.toString())
            }
            config.termsVersion?.let {
                settings.put(AppSettingKeys.SYNC_EQURAN_TERMS_VERSION, it)
            }
            if (clearPending) syncDao.deletePendingCandidates()
            syncDao.upsertMetadata(
                (syncDao.getMetadata(provider.id) ?: SyncMetadataEntity(provider = provider.id)).copy(
                    status = if (config.isEquran) "IDLE" else "DISABLED",
                    errorMessage = null,
                    lastAttemptAt = null,
                    providerVersion = PROVIDER_VERSION,
                    updatedAt = now,
                ),
            )
            audit.record(
                adminId = adminId,
                action = "SYNC_CONFIG_UPDATE",
                entityType = "sync",
                entityId = provider.id,
                summary = mapOf(
                    "provider" to config.provider,
                    "province" to config.province,
                    "kabkota" to config.kabkota,
                    "timezone" to config.timezone,
                    "autoSync" to config.autoSync.toString(),
                    "autoApproveNew" to config.autoApproveNew.toString(),
                ),
                ip = ip,
            )
        }
        scheduler?.update(config.autoSync && config.isEquran)
        return Outcome.Success(config)
    }

    private suspend fun ensureConfigured(config: SyncConfig): Pair<String, String> {
        if (!config.isEquran) {
            throw DomainError.SyncNotConfigured("Provider EQuran belum diaktifkan")
        }
        if (config.termsAcceptedAt == null) {
            throw DomainError.SourceAckRequired("Sumber data belum disetujui")
        }
        val province = config.province?.trim().orEmpty()
        val kabkota = config.kabkota?.trim().orEmpty()
        if (province.isBlank() || kabkota.isBlank()) {
            throw DomainError.SyncNotConfigured("Provinsi dan kota belum dipilih")
        }
        val zone = config.timezone ?: EquranTimezones.forProvince(province)
            ?: throw DomainError.SyncNotConfigured("Timezone provinsi belum didukung")
        val profile = mosques.getProfile()
            ?: throw DomainError.SyncNotConfigured("Profil masjid belum tersedia")
        if (runCatching { ZoneId.of(zone) != ZoneId.of(profile.timezone) }.getOrDefault(true)) {
            throw DomainError.TimezoneMismatch(
                "Timezone $zone tidak sama dengan profil masjid ${profile.timezone}",
            )
        }
        return province to kabkota
    }

    private suspend fun buildCandidates(
        months: List<ProviderMonth>,
        fetchedAt: Long,
    ): List<SyncCandidateEntity> {
        if (months.isEmpty()) return emptyList()
        val minDate = months.flatMap { it.days }.minOf { it.date }
        val maxDate = months.flatMap { it.days }.maxOf { it.date }
        val existing = prayerDao.getBetween(minDate.toString(), maxDate.toString())
            .associateBy { it.prayerDate to it.prayerName }
        val existingAuxiliary = auxiliaryDao.getBetween(minDate.toString(), maxDate.toString())
            .associateBy { it.prayerDate to it.timeName }
        val candidates = mutableListOf<SyncCandidateEntity>()
        for (month in months) {
            for (day in month.days) {
                for ((prayer, time) in day.times) {
                    val newTime = DbFormats.formatTime(time)
                    val existingRow = existing[day.date.toString() to prayer.id]
                    if (existingRow?.prayerTime == newTime) continue
                    candidates += SyncCandidateEntity(
                        id = UUID.randomUUID().toString(),
                        prayerDate = day.date.toString(),
                        prayerName = prayer.id,
                        oldTime = existingRow?.prayerTime,
                        oldSource = existingRow?.source,
                        newTime = newTime,
                        provider = provider.id,
                        status = "PENDING",
                        fetchedAt = fetchedAt,
                    )
                }
                for ((name, time) in day.auxiliaryTimes) {
                    val newTime = DbFormats.formatTime(time)
                    val existingRow = existingAuxiliary[day.date.toString() to name.id]
                    if (existingRow?.prayerTime == newTime) continue
                    candidates += SyncCandidateEntity(
                        id = UUID.randomUUID().toString(),
                        prayerDate = day.date.toString(),
                        prayerName = name.id,
                        oldTime = existingRow?.prayerTime,
                        oldSource = existingRow?.source,
                        newTime = newTime,
                        provider = provider.id,
                        status = "PENDING",
                        fetchedAt = fetchedAt,
                    )
                }
            }
        }
        return candidates
    }

    private suspend fun updateMetadataAfterResolution(now: Long, adminId: String?, ip: String?) {
        val remaining = syncDao.countPendingCandidates()
        val metadata = syncDao.getMetadata(provider.id)
        syncDao.upsertMetadata(
            (metadata ?: SyncMetadataEntity(provider = provider.id)).copy(
                status = if (remaining > 0) "PENDING_REVIEW" else "IDLE",
                updatedAt = now,
            ),
        )
        audit.record(
            adminId = adminId,
            action = "SYNC_RESOLVE",
            entityType = "sync",
            entityId = provider.id,
            summary = mapOf("pending" to remaining.toString()),
            ip = ip,
        )
    }

    private suspend fun markError(error: DomainError) {
        val now = clock.nowMillis()
        runCatching {
            syncDao.upsertMetadata(
                (syncDao.getMetadata(provider.id) ?: SyncMetadataEntity(provider = provider.id)).copy(
                    lastAttemptAt = now,
                    status = "ERROR",
                    errorMessage = error.message,
                    providerVersion = PROVIDER_VERSION,
                    updatedAt = now,
                ),
            )
            audit.record(
                adminId = null,
                action = "SYNC_ERROR",
                entityType = "sync",
                entityId = provider.id,
                summary = mapOf("code" to error.code, "message" to error.message),
                ip = null,
            )
        }
    }

    private suspend fun readConfig(): SyncConfig {
        val providerId = settings.get(AppSettingKeys.SYNC_PROVIDER) ?: SyncConfig.PROVIDER_NONE
        return SyncConfig(
            provider = providerId,
            province = settings.get(AppSettingKeys.SYNC_EQURAN_PROVINCE)?.takeIf { it.isNotBlank() },
            kabkota = settings.get(AppSettingKeys.SYNC_EQURAN_KABKOTA)?.takeIf { it.isNotBlank() },
            timezone = settings.get(AppSettingKeys.SYNC_EQURAN_TIMEZONE)?.takeIf { it.isNotBlank() },
            autoSync = settings.get(AppSettingKeys.SYNC_EQURAN_AUTO_SYNC) == "true",
            autoApproveNew = settings.get(AppSettingKeys.SYNC_EQURAN_AUTO_APPROVE_NEW) == "true",
            termsAcceptedAt = settings.get(AppSettingKeys.SYNC_EQURAN_TERMS_ACCEPTED_AT)
                ?.toLongOrNull(),
            termsVersion = settings.get(AppSettingKeys.SYNC_EQURAN_TERMS_VERSION),
        )
    }

    private fun SyncCandidateEntity.toDomainOrNull(): SyncCandidate? {
        val prayer = PrayerName.fromId(prayerName)
        val auxiliary = AuxiliaryTimeName.fromId(prayerName)
        if (prayer == null && auxiliary == null) return null
        val date = runCatching { DbFormats.parseDate(prayerDate) }.getOrNull() ?: return null
        val newTime = runCatching { DbFormats.parseTime(newTime) }.getOrNull() ?: return null
        val old = oldTime?.let { runCatching { DbFormats.parseTime(it) }.getOrNull() }
        val kind = when {
            oldTime == null -> SyncCandidateKind.NEW
            oldSource == "SYNC" -> SyncCandidateKind.UPDATE
            else -> SyncCandidateKind.CONFLICT
        }
        return SyncCandidate(
            id = id,
            date = date,
            prayer = prayer,
            auxiliaryTime = auxiliary,
            oldTime = old,
            newTime = newTime,
            oldSource = oldSource,
            kind = kind,
        )
    }

    private fun SyncCandidateEntity.kind(): SyncCandidateKind = when {
        oldTime == null -> SyncCandidateKind.NEW
        oldSource == "SYNC" -> SyncCandidateKind.UPDATE
        else -> SyncCandidateKind.CONFLICT
    }

    private data class CacheEntry<T>(
        val value: T,
        val expiresAt: Long,
    )

    private companion object {
        const val PROVIDER_VERSION = "equran-v2"
        const val CACHE_TTL_MILLIS = 30L * 24 * 60 * 60 * 1000
        const val LOCATION_CACHE_MILLIS = 24L * 60 * 60 * 1000
    }
}
