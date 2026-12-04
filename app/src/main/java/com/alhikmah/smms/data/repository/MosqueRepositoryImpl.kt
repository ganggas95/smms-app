package com.alhikmah.smms.data.repository

import androidx.room.withTransaction
import com.alhikmah.smms.data.db.AppDatabase
import com.alhikmah.smms.data.db.entity.AppSettingEntity
import com.alhikmah.smms.data.db.entity.MosqueEntity
import com.alhikmah.smms.data.db.toDomain
import com.alhikmah.smms.data.db.toEntity
import com.alhikmah.smms.domain.Outcome
import com.alhikmah.smms.domain.model.MosqueProfile
import com.alhikmah.smms.domain.repository.MosqueRepository
import com.alhikmah.smms.domain.repository.SettingsRepository
import com.alhikmah.smms.domain.settings.AppSettingKeys
import com.alhikmah.smms.domain.validation.Validators
import com.alhikmah.smms.platform.AppClock
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class RoomMosqueRepository(
    private val database: AppDatabase,
    private val clock: AppClock,
    private val audit: AuditWriter,
) : MosqueRepository {
    private val dao = database.mosqueDao()

    override fun observeProfile(): Flow<MosqueProfile?> =
        dao.observe(MosqueEntity.DEFAULT_ID).map { it?.toDomain() }

    override suspend fun getProfile(): MosqueProfile? =
        dao.get(MosqueEntity.DEFAULT_ID)?.toDomain()

    override suspend fun updateProfile(
        profile: MosqueProfile,
        adminId: String?,
        ip: String?,
    ): Outcome<MosqueProfile> {
        Validators.mosque(profile)?.let { return Outcome.Failure(it) }
        return dbOutcome {
            val now = clock.nowMillis()
            val saved = database.withTransaction {
                val existing = dao.get(MosqueEntity.DEFAULT_ID)
                val entity = profile.copy(
                    id = MosqueEntity.DEFAULT_ID,
                    createdAt = existing?.createdAt ?: profile.createdAt.takeIf { it > 0 } ?: now,
                    updatedAt = now,
                ).toEntity()
                dao.upsert(entity)
                audit.record(
                    adminId = adminId,
                    action = if (existing == null) "MOSQUE_CREATE" else "MOSQUE_UPDATE",
                    entityType = "mosque",
                    entityId = entity.id,
                    summary = mapOf("name" to profile.name, "timezone" to profile.timezone),
                    ip = ip,
                )
                entity.toDomain()
            }
            saved
        }
    }
}

class RoomSettingsRepository(
    private val database: AppDatabase,
    private val clock: AppClock,
) : SettingsRepository {
    override suspend fun get(key: String): String? = database.appSettingDao().get(key)

    override suspend fun put(key: String, value: String) {
        database.appSettingDao().put(
            AppSettingEntity(key = key, value = value, updatedAt = clock.nowMillis()),
        )
    }

    override suspend fun isSetupCompleted(): Boolean =
        get(AppSettingKeys.SETUP_COMPLETED) == "true"
}
