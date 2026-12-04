package com.alhikmah.smms.data.repository

import androidx.room.withTransaction
import com.alhikmah.smms.data.db.AppDatabase
import com.alhikmah.smms.data.db.DbFormats
import com.alhikmah.smms.data.db.entity.OfficerAssignmentEntity
import com.alhikmah.smms.data.db.entity.OfficerEntity
import com.alhikmah.smms.data.db.toDomain
import com.alhikmah.smms.data.db.toEntity
import com.alhikmah.smms.domain.DomainError
import com.alhikmah.smms.domain.Outcome
import com.alhikmah.smms.domain.model.Officer
import com.alhikmah.smms.domain.model.OfficerAssignment
import com.alhikmah.smms.domain.model.PrayerName
import com.alhikmah.smms.domain.repository.AssignmentRepository
import com.alhikmah.smms.domain.repository.OfficerRepository
import com.alhikmah.smms.domain.validation.Validators
import com.alhikmah.smms.platform.AppClock
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class RoomOfficerRepository(
    private val database: AppDatabase,
    private val clock: AppClock,
    private val audit: AuditWriter,
) : OfficerRepository {
    private val dao = database.officerDao()

    override fun observeAll(): Flow<List<Officer>> =
        dao.observeAll().map { rows -> rows.map { it.toDomain() } }

    override fun observeActive(): Flow<List<Officer>> =
        dao.observeActive().map { rows -> rows.map { it.toDomain() } }

    override suspend fun get(id: String): Officer? = dao.getById(id)?.toDomain()

    override suspend fun create(
        officer: Officer,
        adminId: String?,
        ip: String?,
    ): Outcome<Officer> {
        Validators.officer(officer)?.let { return Outcome.Failure(it) }
        return dbOutcome {
            val now = clock.nowMillis()
            val id = officer.id.ifBlank { newId() }
            val entity = officer.copy(
                id = id,
                createdAt = officer.createdAt.takeIf { it > 0 } ?: now,
                updatedAt = now,
                isActive = true,
                archivedAt = null,
            ).toEntity()
            database.withTransaction {
                if (dao.getById(id) != null) {
                    throw DomainError.Duplicate("Petugas dengan ID tersebut sudah ada")
                }
                dao.upsert(entity)
                audit.record(
                    adminId = adminId,
                    action = "OFFICER_CREATE",
                    entityType = "officer",
                    entityId = id,
                    summary = mapOf(
                        "name" to officer.name,
                        "category" to officer.category.id,
                    ),
                    ip = ip,
                )
            }
            entity.toDomain()
        }
    }

    override suspend fun update(
        officer: Officer,
        adminId: String?,
        ip: String?,
    ): Outcome<Officer> {
        Validators.officer(officer)?.let { return Outcome.Failure(it) }
        return dbOutcome {
            val now = clock.nowMillis()
            database.withTransaction {
                val existing = dao.getById(officer.id)
                    ?: throw DomainError.NotFound("Petugas tidak ditemukan")
                val entity = officer.copy(
                    createdAt = existing.createdAt,
                    updatedAt = now,
                    archivedAt = existing.archivedAt,
                ).toEntity()
                dao.upsert(entity)
                audit.record(
                    adminId = adminId,
                    action = "OFFICER_UPDATE",
                    entityType = "officer",
                    entityId = entity.id,
                    summary = mapOf(
                        "name" to officer.name,
                        "category" to officer.category.id,
                        "active" to officer.isActive.toString(),
                    ),
                    ip = ip,
                )
                entity.toDomain()
            }
        }
    }

    override suspend fun archive(
        id: String,
        adminId: String?,
        ip: String?,
    ): Outcome<Unit> = dbOutcome {
        val now = clock.nowMillis()
        database.withTransaction {
            val existing = dao.getById(id)
                ?: throw DomainError.NotFound("Petugas tidak ditemukan")
            val entity = existing.copy(
                isActive = false,
                archivedAt = now,
                updatedAt = now,
            )
            dao.upsert(entity)
            audit.record(
                adminId = adminId,
                action = "OFFICER_ARCHIVE",
                entityType = "officer",
                entityId = id,
                summary = mapOf("name" to existing.name),
                ip = ip,
            )
        }
    }
}

class RoomAssignmentRepository(
    private val database: AppDatabase,
    private val clock: AppClock,
    private val audit: AuditWriter,
) : AssignmentRepository {
    private val dao = database.assignmentDao()
    private val officerDao = database.officerDao()

    override fun observeDay(date: LocalDate): Flow<List<OfficerAssignment>> =
        dao.observeByDate(DbFormats.formatDate(date))
            .map { rows -> rows.map { it.toDomain() } }

    override suspend fun getDay(date: LocalDate): List<OfficerAssignment> =
        dao.getByDate(DbFormats.formatDate(date)).map { it.toDomain() }

    override suspend fun find(
        date: LocalDate,
        prayer: PrayerName,
    ): OfficerAssignment? = dao.find(DbFormats.formatDate(date), prayer.id)?.toDomain()

    override suspend fun save(
        assignment: OfficerAssignment,
        adminId: String?,
        ip: String?,
    ): Outcome<OfficerAssignment> {
        if (assignment.imamId == null && assignment.muazinId == null) {
            return Outcome.Failure(
                DomainError.Validation("officer", "Pilih minimal satu petugas untuk penugasan"),
            )
        }
        return dbOutcome {
            val now = clock.nowMillis()
            val date = DbFormats.formatDate(assignment.date)
            database.withTransaction {
                val existing = dao.find(date, assignment.prayer.id)
                if (existing != null && existing.id != assignment.id) {
                    throw DomainError.Duplicate(
                        "Penugasan ${assignment.prayer.label} tanggal $date sudah ada",
                    )
                }
                requireActiveOfficer(assignment.imamId)
                requireActiveOfficer(assignment.muazinId)
                val entity = OfficerAssignmentEntity(
                    id = assignment.id.ifBlank { newId() },
                    assignmentDate = date,
                    prayerName = assignment.prayer.id,
                    imamId = assignment.imamId,
                    muazinId = assignment.muazinId,
                    notes = assignment.notes,
                    createdAt = existing?.createdAt ?: assignment.createdAt.takeIf { it > 0 } ?: now,
                    updatedAt = now,
                )
                dao.upsert(entity)
                audit.record(
                    adminId = adminId,
                    action = if (existing == null) "ASSIGNMENT_CREATE" else "ASSIGNMENT_UPDATE",
                    entityType = "officer_assignment",
                    entityId = entity.id,
                    summary = mapOf(
                        "date" to date,
                        "prayer" to assignment.prayer.id,
                        "imamId" to assignment.imamId,
                        "muazinId" to assignment.muazinId,
                    ),
                    ip = ip,
                )
                entity.toDomain()
            }
        }
    }

    override suspend fun remove(
        id: String,
        adminId: String?,
        ip: String?,
    ): Outcome<Unit> = dbOutcome {
        database.withTransaction {
            val existing = dao.getById(id)
                ?: throw DomainError.NotFound("Penugasan tidak ditemukan")
            dao.deleteById(id)
            audit.record(
                adminId = adminId,
                action = "ASSIGNMENT_DELETE",
                entityType = "officer_assignment",
                entityId = id,
                summary = mapOf(
                    "date" to existing.assignmentDate,
                    "prayer" to existing.prayerName,
                ),
                ip = ip,
            )
        }
    }

    private suspend fun requireActiveOfficer(officerId: String?) {
        if (officerId == null) return
        val officer = officerDao.getById(officerId)
            ?: throw DomainError.NotFound("Petugas tidak ditemukan")
        if (!officer.isActive) {
            throw DomainError.InactiveOfficer("Petugas ${officer.name} tidak aktif")
        }
    }
}
