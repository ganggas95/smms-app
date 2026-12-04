package com.alhikmah.smms.data.repository

import androidx.room.withTransaction
import com.alhikmah.smms.data.db.AppDatabase
import com.alhikmah.smms.data.db.toDomainOrNull
import com.alhikmah.smms.data.db.toEntity
import com.alhikmah.smms.domain.DomainError
import com.alhikmah.smms.domain.Outcome
import com.alhikmah.smms.domain.model.DisplayConfig
import com.alhikmah.smms.domain.repository.DisplayConfigRepository
import com.alhikmah.smms.domain.validation.Validators
import com.alhikmah.smms.platform.AppClock
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class RoomDisplayConfigRepository(
    private val database: AppDatabase,
    private val clock: AppClock,
    private val audit: AuditWriter,
) : DisplayConfigRepository {
    private val dao = database.displayConfigDao()

    override fun observeAll(): Flow<List<DisplayConfig>> =
        dao.observeAll().map { rows -> rows.mapNotNull { it.toDomainOrNull() } }

    override suspend fun getAll(): List<DisplayConfig> =
        dao.getAll().mapNotNull { it.toDomainOrNull() }

    override suspend fun updateAll(
        configs: List<DisplayConfig>,
        adminId: String?,
        ip: String?,
    ): Outcome<List<DisplayConfig>> {
        if (configs.isEmpty()) {
            return Outcome.Failure(DomainError.Validation("configs", "Konfigurasi tidak boleh kosong"))
        }
        if (configs.map { it.slide }.distinct().size != configs.size) {
            return Outcome.Failure(DomainError.Validation("configs", "Jenis slide duplikat"))
        }
        configs.forEach { config ->
            Validators.displayConfig(config)?.let { return Outcome.Failure(it) }
        }
        return dbOutcome {
            val now = clock.nowMillis()
            val entities = configs.map { it.copy(updatedAt = now).toEntity() }
            database.withTransaction {
                dao.upsertAll(entities)
                audit.record(
                    adminId = adminId,
                    action = "DISPLAY_CONFIG_UPDATE",
                    entityType = "display_config",
                    entityId = null,
                    summary = mapOf(
                        "slides" to configs.joinToString(",") {
                            "${it.slide.id}:${it.durationSeconds}:${it.enabled}"
                        },
                    ),
                    ip = ip,
                )
            }
            entities.mapNotNull { it.toDomainOrNull() }
        }
    }
}
