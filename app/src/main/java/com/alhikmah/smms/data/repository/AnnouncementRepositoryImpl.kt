package com.alhikmah.smms.data.repository

import androidx.room.withTransaction
import com.alhikmah.smms.data.db.AppDatabase
import com.alhikmah.smms.data.db.toDomain
import com.alhikmah.smms.data.db.toEntity
import com.alhikmah.smms.domain.DomainError
import com.alhikmah.smms.domain.Outcome
import com.alhikmah.smms.domain.model.Announcement
import com.alhikmah.smms.domain.repository.AnnouncementRepository
import com.alhikmah.smms.domain.validation.Validators
import com.alhikmah.smms.platform.AppClock
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class RoomAnnouncementRepository(
    private val database: AppDatabase,
    private val clock: AppClock,
    private val audit: AuditWriter,
) : AnnouncementRepository {
    private val dao = database.announcementDao()

    override fun observeActive(nowMillis: Long): Flow<List<Announcement>> =
        dao.observeActive(nowMillis).map { rows -> rows.map { it.toDomain() } }

    override fun observeAll(): Flow<List<Announcement>> =
        dao.observeAll().map { rows -> rows.map { it.toDomain() } }

    override suspend fun activeNow(nowMillis: Long): List<Announcement> =
        dao.getActive(nowMillis).map { it.toDomain() }

    override suspend fun create(
        announcement: Announcement,
        adminId: String?,
        ip: String?,
    ): Outcome<Announcement> {
        Validators.announcement(announcement)?.let { return Outcome.Failure(it) }
        return dbOutcome {
            val now = clock.nowMillis()
            val id = announcement.id.ifBlank { newId() }
            val entity = announcement.copy(
                id = id,
                createdAt = announcement.createdAt.takeIf { it > 0 } ?: now,
                updatedAt = now,
                archivedAt = null,
            ).toEntity()
            database.withTransaction {
                if (dao.getById(id) != null) {
                    throw DomainError.Duplicate("Pengumuman dengan ID tersebut sudah ada")
                }
                dao.upsert(entity)
                audit.record(
                    adminId = adminId,
                    action = "ANNOUNCEMENT_CREATE",
                    entityType = "announcement",
                    entityId = id,
                    summary = mapOf("title" to announcement.title),
                    ip = ip,
                )
            }
            entity.toDomain()
        }
    }

    override suspend fun update(
        announcement: Announcement,
        adminId: String?,
        ip: String?,
    ): Outcome<Announcement> {
        Validators.announcement(announcement)?.let { return Outcome.Failure(it) }
        return dbOutcome {
            val now = clock.nowMillis()
            database.withTransaction {
                val existing = dao.getById(announcement.id)
                    ?: throw DomainError.NotFound("Pengumuman tidak ditemukan")
                val entity = announcement.copy(
                    createdAt = existing.createdAt,
                    updatedAt = now,
                    archivedAt = existing.archivedAt,
                ).toEntity()
                dao.upsert(entity)
                audit.record(
                    adminId = adminId,
                    action = "ANNOUNCEMENT_UPDATE",
                    entityType = "announcement",
                    entityId = entity.id,
                    summary = mapOf(
                        "title" to announcement.title,
                        "active" to announcement.isActive.toString(),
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
                ?: throw DomainError.NotFound("Pengumuman tidak ditemukan")
            dao.archive(id, now)
            audit.record(
                adminId = adminId,
                action = "ANNOUNCEMENT_ARCHIVE",
                entityType = "announcement",
                entityId = id,
                summary = mapOf("title" to existing.title),
                ip = ip,
            )
        }
    }
}
