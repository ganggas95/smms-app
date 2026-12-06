package com.alhikmah.smms.data.repository

import androidx.room.withTransaction
import com.alhikmah.smms.data.db.AppDatabase
import com.alhikmah.smms.data.db.DbFormats
import com.alhikmah.smms.data.db.entity.IqamahOverrideEntity
import com.alhikmah.smms.data.db.entity.IqamahRuleEntity
import com.alhikmah.smms.data.db.entity.PrayerScheduleEntity
import com.alhikmah.smms.data.db.toDomain
import com.alhikmah.smms.data.db.toEntity
import com.alhikmah.smms.domain.DomainError
import com.alhikmah.smms.domain.Outcome
import com.alhikmah.smms.domain.model.AuxiliaryTime
import com.alhikmah.smms.domain.model.IqamahOverride
import com.alhikmah.smms.domain.model.IqamahRule
import com.alhikmah.smms.domain.model.PrayerName
import com.alhikmah.smms.domain.model.PrayerSchedule
import com.alhikmah.smms.domain.repository.IqamahRepository
import com.alhikmah.smms.domain.repository.PrayerRepository
import com.alhikmah.smms.domain.validation.Validators
import com.alhikmah.smms.platform.AppClock
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class RoomPrayerRepository(
    private val database: AppDatabase,
    private val clock: AppClock,
    private val audit: AuditWriter,
) : PrayerRepository {
    private val dao = database.prayerScheduleDao()
    private val auxiliaryDao = database.auxiliaryTimeDao()

    override fun observeDay(date: LocalDate): Flow<List<PrayerSchedule>> =
        dao.observeByDate(DbFormats.formatDate(date)).map { rows -> rows.map { it.toDomain() } }

    override fun observeRange(
        start: LocalDate,
        end: LocalDate,
    ): Flow<List<PrayerSchedule>> =
        dao.observeBetween(DbFormats.formatDate(start), DbFormats.formatDate(end))
            .map { rows -> rows.map { it.toDomain() } }

    override suspend fun getDay(date: LocalDate): List<PrayerSchedule> =
        dao.getByDate(DbFormats.formatDate(date)).map { it.toDomain() }

    override suspend fun getRange(
        start: LocalDate,
        end: LocalDate,
    ): List<PrayerSchedule> = dao.getBetween(DbFormats.formatDate(start), DbFormats.formatDate(end))
        .map { it.toDomain() }

    override suspend fun upsert(
        schedule: PrayerSchedule,
        adminId: String?,
        ip: String?,
    ): Outcome<PrayerSchedule> {
        Validators.prayerSchedule(schedule)?.let { return Outcome.Failure(it) }
        return dbOutcome {
            val now = clock.nowMillis()
            database.withTransaction {
                val date = DbFormats.formatDate(schedule.date)
                val existing = dao.find(date, schedule.prayer.id)
                if (existing != null && existing.id != schedule.id) {
                    throw DomainError.Duplicate("Jadwal ${schedule.prayer.label} tanggal $date sudah ada")
                }
                val entity = schedule.copy(
                    createdAt = existing?.createdAt
                        ?: schedule.createdAt.takeIf { it > 0 }
                        ?: now,
                    updatedAt = now,
                ).toEntity()
                dao.upsert(entity)
                audit.record(
                    adminId = adminId,
                    action = if (existing == null) "PRAYER_CREATE" else "PRAYER_UPDATE",
                    entityType = "prayer_schedule",
                    entityId = entity.id,
                    summary = mapOf(
                        "date" to date,
                        "prayer" to schedule.prayer.id,
                        "oldTime" to existing?.prayerTime,
                        "newTime" to entity.prayerTime,
                        "source" to entity.source,
                    ),
                    ip = ip,
                )
                entity.toDomain()
            }
        }
    }

    override suspend fun upsertAll(
        schedules: List<PrayerSchedule>,
        adminId: String?,
        ip: String?,
    ): Outcome<List<PrayerSchedule>> {
        if (schedules.isEmpty()) {
            return Outcome.Failure(DomainError.Validation("rows", "Tidak ada jadwal untuk diimpor"))
        }
        if (schedules.map { it.date to it.prayer }.distinct().size != schedules.size) {
            return Outcome.Failure(DomainError.Validation("rows", "Baris CSV duplikat"))
        }
        schedules.forEach { schedule ->
            Validators.prayerSchedule(schedule)?.let { return Outcome.Failure(it) }
        }
        return dbOutcome {
            val now = clock.nowMillis()
            database.withTransaction {
                val saved = schedules.map { schedule ->
                    val date = DbFormats.formatDate(schedule.date)
                    val existing = dao.find(date, schedule.prayer.id)
                    val entity = schedule.copy(
                        id = existing?.id ?: schedule.id.ifBlank { newId() },
                        source = com.alhikmah.smms.domain.model.PrayerSource.CSV,
                        createdAt = existing?.createdAt
                            ?: schedule.createdAt.takeIf { it > 0 }
                            ?: now,
                        updatedAt = now,
                    ).toEntity()
                    dao.upsert(entity)
                    entity.toDomain()
                }
                audit.record(
                    adminId = adminId,
                    action = "PRAYER_CSV_IMPORT",
                    entityType = "prayer_schedule",
                    entityId = null,
                    summary = mapOf(
                        "rows" to saved.size.toString(),
                        "from" to schedules.minOfOrNull { it.date }?.toString(),
                        "to" to schedules.maxOfOrNull { it.date }?.toString(),
                    ),
                    ip = ip,
                )
                saved
            }
        }
    }

    override suspend fun delete(
        id: String,
        adminId: String?,
        ip: String?,
    ): Outcome<Unit> = dbOutcome {
        database.withTransaction {
            val existing = dao.getById(id) ?: throw DomainError.NotFound("Jadwal tidak ditemukan")
            dao.deleteById(id)
            audit.record(
                adminId = adminId,
                action = "PRAYER_DELETE",
                entityType = "prayer_schedule",
                entityId = id,
                summary = mapOf(
                    "date" to existing.prayerDate,
                    "prayer" to existing.prayerName,
                    "time" to existing.prayerTime,
                ),
                ip = ip,
            )
        }
    }

    override fun observeAuxiliaryRange(
        start: LocalDate,
        end: LocalDate,
    ): Flow<List<AuxiliaryTime>> =
        auxiliaryDao.observeBetween(DbFormats.formatDate(start), DbFormats.formatDate(end))
            .map { rows -> rows.map { it.toDomain() } }

    override suspend fun getAuxiliaryRange(
        start: LocalDate,
        end: LocalDate,
    ): List<AuxiliaryTime> =
        auxiliaryDao.getBetween(DbFormats.formatDate(start), DbFormats.formatDate(end))
            .map { it.toDomain() }

    override suspend fun upsertAuxiliary(
        time: AuxiliaryTime,
        adminId: String?,
        ip: String?,
    ): Outcome<AuxiliaryTime> {
        Validators.auxiliaryTime(time)?.let { return Outcome.Failure(it) }
        return dbOutcome {
            val now = clock.nowMillis()
            database.withTransaction {
                val date = DbFormats.formatDate(time.date)
                val existing = auxiliaryDao.find(date, time.name.id)
                if (existing != null && existing.id != time.id) {
                    throw DomainError.Duplicate(
                        "Waktu ${time.name.label} tanggal $date sudah ada",
                    )
                }
                val entity = time.copy(
                    id = time.id.ifBlank { newId() },
                    createdAt = existing?.createdAt
                        ?: time.createdAt.takeIf { it > 0 }
                        ?: now,
                    updatedAt = now,
                ).toEntity()
                auxiliaryDao.upsert(entity)
                audit.record(
                    adminId = adminId,
                    action = if (existing == null) {
                        "AUXILIARY_TIME_CREATE"
                    } else {
                        "AUXILIARY_TIME_UPDATE"
                    },
                    entityType = "auxiliary_time",
                    entityId = entity.id,
                    summary = mapOf(
                        "date" to date,
                        "name" to time.name.id,
                        "oldTime" to existing?.prayerTime,
                        "newTime" to entity.prayerTime,
                    ),
                    ip = ip,
                )
                entity.toDomain()
            }
        }
    }

    override suspend fun deleteAuxiliary(
        id: String,
        adminId: String?,
        ip: String?,
    ): Outcome<Unit> = dbOutcome {
        database.withTransaction {
            val existing = auxiliaryDao.getById(id)
                ?: throw DomainError.NotFound("Waktu tambahan tidak ditemukan")
            auxiliaryDao.delete(id)
            audit.record(
                adminId = adminId,
                action = "AUXILIARY_TIME_DELETE",
                entityType = "auxiliary_time",
                entityId = id,
                summary = mapOf(
                    "date" to existing.prayerDate,
                    "name" to existing.timeName,
                    "time" to existing.prayerTime,
                ),
                ip = ip,
            )
        }
    }
}

class RoomIqamahRepository(
    private val database: AppDatabase,
    private val clock: AppClock,
    private val audit: AuditWriter,
) : IqamahRepository {
    private val dao = database.iqamahDao()

    override fun observeRules(): Flow<List<IqamahRule>> =
        dao.observeRules().map { rows -> rows.map { it.toDomain() } }

    override fun observeOverrides(date: LocalDate): Flow<List<IqamahOverride>> =
        dao.observeOverrides(DbFormats.formatDate(date))
            .map { rows -> rows.map { it.toDomain() } }

    override suspend fun getRules(): List<IqamahRule> =
        dao.getRules().map { it.toDomain() }

    override suspend fun getOverrides(date: LocalDate): List<IqamahOverride> =
        dao.getOverrides(DbFormats.formatDate(date)).map { it.toDomain() }

    override suspend fun updateRule(
        rule: IqamahRule,
        adminId: String?,
        ip: String?,
    ): Outcome<IqamahRule> {
        Validators.iqamah(rule)?.let { return Outcome.Failure(it) }
        return dbOutcome {
            val now = clock.nowMillis()
            val entity = IqamahRuleEntity(
                prayerName = rule.prayer.id,
                intervalMinutes = rule.intervalMinutes,
                updatedAt = now,
            )
            database.withTransaction {
                val previous = dao.getRules().firstOrNull { it.prayerName == rule.prayer.id }
                dao.upsertRule(entity)
                audit.record(
                    adminId = adminId,
                    action = "IQAMAH_RULE_UPDATE",
                    entityType = "iqamah_rule",
                    entityId = rule.prayer.id,
                    summary = mapOf(
                        "prayer" to rule.prayer.id,
                        "oldMinutes" to previous?.intervalMinutes?.toString(),
                        "newMinutes" to rule.intervalMinutes.toString(),
                    ),
                    ip = ip,
                )
            }
            entity.toDomain()
        }
    }

    override suspend fun setOverride(
        override: IqamahOverride,
        adminId: String?,
        ip: String?,
    ): Outcome<IqamahOverride> {
        Validators.iqamah(IqamahRule(override.prayer, override.intervalMinutes))
            ?.let { return Outcome.Failure(it) }
        return dbOutcome {
            val now = clock.nowMillis()
            val date = DbFormats.formatDate(override.date)
            val id = override.id.ifBlank { newId() }
            database.withTransaction {
                val existing = dao.findOverride(date, override.prayer.id)
                if (existing != null && existing.id != id) {
                    throw DomainError.Duplicate(
                        "Override iqamah ${override.prayer.label} tanggal $date sudah ada",
                    )
                }
                val entity = IqamahOverrideEntity(
                    id = id,
                    prayerDate = date,
                    prayerName = override.prayer.id,
                    intervalMinutes = override.intervalMinutes,
                    note = override.note,
                    updatedAt = now,
                )
                dao.upsertOverride(entity)
                audit.record(
                    adminId = adminId,
                    action = "IQAMAH_OVERRIDE_SET",
                    entityType = "iqamah_override",
                    entityId = id,
                    summary = mapOf(
                        "date" to date,
                        "prayer" to override.prayer.id,
                        "minutes" to override.intervalMinutes.toString(),
                    ),
                    ip = ip,
                )
                entity.toDomain()
            }
        }
    }

    override suspend fun deleteOverride(
        id: String,
        adminId: String?,
        ip: String?,
    ): Outcome<Unit> = dbOutcome {
        database.withTransaction {
            val existing = dao.getOverrideById(id)
                ?: throw DomainError.NotFound("Override iqamah tidak ditemukan")
            dao.deleteOverride(id)
            audit.record(
                adminId = adminId,
                action = "IQAMAH_OVERRIDE_DELETE",
                entityType = "iqamah_override",
                entityId = id,
                summary = mapOf(
                    "date" to existing.prayerDate,
                    "prayer" to existing.prayerName,
                    "minutes" to existing.intervalMinutes.toString(),
                ),
                ip = ip,
            )
        }
    }
}
