package com.alhikmah.smms.data.repository

import androidx.room.withTransaction
import com.alhikmah.smms.data.db.AppDatabase
import com.alhikmah.smms.data.db.DbFormats
import com.alhikmah.smms.data.db.entity.FridayAssignmentEntity
import com.alhikmah.smms.data.db.entity.FridayServiceEntity
import com.alhikmah.smms.data.db.toDomain
import com.alhikmah.smms.data.db.toEntity
import com.alhikmah.smms.domain.DomainError
import com.alhikmah.smms.domain.Outcome
import com.alhikmah.smms.domain.model.FridayAssignment
import com.alhikmah.smms.domain.model.FridayConfig
import com.alhikmah.smms.domain.model.FridayRole
import com.alhikmah.smms.domain.model.FridayService
import com.alhikmah.smms.domain.repository.FridayRepository
import com.alhikmah.smms.domain.validation.Validators
import com.alhikmah.smms.platform.AppClock
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class RoomFridayRepository(
    private val database: AppDatabase,
    private val clock: AppClock,
    private val audit: AuditWriter,
) : FridayRepository {
    private val dao = database.fridayDao()
    private val officerDao = database.officerDao()

    override fun observeUpcoming(fromDate: LocalDate, limit: Int): Flow<List<FridayService>> =
        dao.observeUpcoming(DbFormats.formatDate(fromDate), limit)
            .map { rows -> rows.map { it.toDomain() } }

    override fun observeAssignments(serviceId: String): Flow<List<FridayAssignment>> =
        dao.observeAssignments(serviceId)
            .map { rows -> rows.map { it.toDomain() } }

    override fun observeConfig(): Flow<FridayConfig> =
        dao.observeConfig().map { it?.toDomain() ?: FridayConfig() }

    override suspend fun getConfig(): FridayConfig =
        dao.getConfig()?.toDomain() ?: FridayConfig()

    override suspend fun updateConfig(
        config: FridayConfig,
        adminId: String?,
        ip: String?,
    ): Outcome<FridayConfig> {
        Validators.fridayConfig(config)?.let { return Outcome.Failure(it) }
        return dbOutcome {
            if (config.audioEnabled) {
                val asset = config.audioAssetId?.let { database.mediaAssetDao().getById(it) }
                    ?: throw DomainError.Validation("audioAssetId", "Pilih audio Jumat.")
                if (asset.kind != "AUDIO") {
                    throw DomainError.Validation("audioAssetId", "Asset harus berupa audio.")
                }
            }
            val now = clock.nowMillis()
            val saved = config.copy(updatedAt = now)
            database.withTransaction {
                dao.upsertConfig(saved.toEntity())
                audit.record(
                    adminId = adminId,
                    action = "FRIDAY_CONFIG_UPDATE",
                    entityType = "friday_config",
                    entityId = FridayConfig.DEFAULT_ID,
                    summary = mapOf(
                        "enabled" to saved.enabled.toString(),
                        "audioEnabled" to saved.audioEnabled.toString(),
                        "khutbahMinutes" to saved.khutbahMinutes.toString(),
                        "shalatMinutes" to saved.shalatMinutes.toString(),
                    ),
                    ip = ip,
                )
            }
            saved
        }
    }

    override suspend fun getByDate(date: LocalDate): FridayService? =
        dao.getByDate(DbFormats.formatDate(date))?.toDomain()

    override suspend fun getById(id: String): FridayService? =
        dao.getById(id)?.toDomain()

    override suspend fun getAssignments(serviceId: String): List<FridayAssignment> =
        dao.getAssignments(serviceId).map { it.toDomain() }

    override suspend fun save(
        service: FridayService,
        assignments: Map<FridayRole, String?>,
        adminId: String?,
        ip: String?,
    ): Outcome<FridayService> {
        if ((service.khutbahTopic?.length ?: 0) > 200) {
            return Outcome.Failure(
                DomainError.Validation("khutbahTopic", "Tema khutbah maksimal 200 karakter"),
            )
        }
        if ((service.notes?.length ?: 0) > 1000) {
            return Outcome.Failure(
                DomainError.Validation("notes", "Catatan maksimal 1000 karakter"),
            )
        }
        return dbOutcome {
            val now = clock.nowMillis()
            val date = DbFormats.formatDate(service.date)
            val serviceId = service.id.ifBlank { newId() }

            database.withTransaction {
                val existing = dao.getByDate(date)
                if (existing != null && existing.id != serviceId) {
                    throw DomainError.Duplicate("Jadwal Jumat tanggal $date sudah ada")
                }
                assignments.values.filterNotNull().distinct().forEach { officerId ->
                    val officer = officerDao.getById(officerId)
                        ?: throw DomainError.NotFound("Petugas tidak ditemukan")
                    if (!officer.isActive) {
                        throw DomainError.InactiveOfficer("Petugas ${officer.name} tidak aktif")
                    }
                }

                val entity = service.copy(
                    id = serviceId,
                    createdAt = existing?.createdAt ?: service.createdAt.takeIf { it > 0 } ?: now,
                    updatedAt = now,
                ).toEntity()
                dao.upsertService(entity)

                val current = dao.getAssignments(serviceId).associateBy { it.role }
                assignments.forEach { (role, officerId) ->
                    if (officerId == null) {
                        dao.deleteAssignment(serviceId, role.id)
                    } else {
                        val assignmentId = current[role.id]?.id ?: newId()
                        dao.upsertAssignment(
                            FridayAssignmentEntity(
                                id = assignmentId,
                                fridayServiceId = serviceId,
                                officerId = officerId,
                                role = role.id,
                            ),
                        )
                    }
                }

                audit.record(
                    adminId = adminId,
                    action = if (existing == null) "FRIDAY_CREATE" else "FRIDAY_UPDATE",
                    entityType = "friday_service",
                    entityId = serviceId,
                    summary = mapOf(
                        "date" to date,
                        "khutbahTopic" to service.khutbahTopic,
                        "roles" to assignments.entries
                            .joinToString(",") { "${it.key.id}=${it.value ?: "-"}" },
                    ),
                    ip = ip,
                )
                entity.toDomain()
            }
        }
    }

    override suspend fun delete(
        id: String,
        adminId: String?,
        ip: String?,
    ): Outcome<Unit> = dbOutcome {
        database.withTransaction {
            val existing = dao.getById(id)
                ?: throw DomainError.NotFound("Jadwal Jumat tidak ditemukan")
            dao.deleteService(id)
            audit.record(
                adminId = adminId,
                action = "FRIDAY_DELETE",
                entityType = "friday_service",
                entityId = id,
                summary = mapOf("date" to existing.serviceDate),
                ip = ip,
            )
        }
    }
}
