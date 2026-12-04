package com.alhikmah.smms.data.repository

import androidx.room.withTransaction
import com.alhikmah.smms.data.db.AppDatabase
import com.alhikmah.smms.data.db.toDomain
import com.alhikmah.smms.data.db.toEntity
import com.alhikmah.smms.domain.DomainError
import com.alhikmah.smms.domain.Outcome
import com.alhikmah.smms.domain.model.AdminAccount
import com.alhikmah.smms.domain.model.AdminSession
import com.alhikmah.smms.domain.model.AuditEntry
import com.alhikmah.smms.domain.repository.AdminRepository
import com.alhikmah.smms.domain.repository.AuditRepository
import com.alhikmah.smms.domain.repository.SessionRepository
import com.alhikmah.smms.platform.AppClock
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class RoomAdminRepository(
    private val database: AppDatabase,
    private val clock: AppClock,
    private val audit: AuditWriter,
) : AdminRepository {
    private val dao = database.adminDao()

    override suspend fun count(): Int = dao.count()

    override suspend fun findById(id: String): AdminAccount? = dao.getById(id)?.toDomain()

    override suspend fun findByUsername(username: String): AdminAccount? =
        dao.findByUsername(username.trim())?.toDomain()

    override suspend fun create(
        admin: AdminAccount,
        adminId: String?,
        ip: String?,
    ): Outcome<AdminAccount> {
        val username = admin.username.trim()
        if (!USERNAME_REGEX.matches(username)) {
            return Outcome.Failure(
                DomainError.Validation(
                    "username",
                    "Username 3–64 karakter, hanya huruf, angka, titik, garis bawah, atau strip",
                ),
            )
        }
        if (admin.passwordHash.isBlank()) {
            return Outcome.Failure(DomainError.Validation("password", "Password wajib diisi"))
        }
        return dbOutcome {
            val now = clock.nowMillis()
            val id = admin.id.ifBlank { newId() }
            val entity = admin.copy(
                id = id,
                username = username,
                createdAt = admin.createdAt.takeIf { it > 0 } ?: now,
                updatedAt = now,
            ).toEntity()
            database.withTransaction {
                if (dao.findByUsername(username) != null) {
                    throw DomainError.Duplicate("Username sudah digunakan")
                }
                dao.insert(entity)
                audit.record(
                    adminId = adminId,
                    action = "ADMIN_CREATE",
                    entityType = "admin",
                    entityId = id,
                    summary = mapOf("username" to username),
                    ip = ip,
                )
            }
            entity.toDomain()
        }
    }

    override suspend fun updateLastLogin(id: String, atMillis: Long) {
        dao.updateLastLogin(id, atMillis, atMillis)
    }

    override suspend fun updatePassword(id: String, passwordHash: String, atMillis: Long) {
        dao.updatePassword(id, passwordHash, atMillis)
    }

    private companion object {
        val USERNAME_REGEX = Regex("^[A-Za-z0-9._-]{3,64}$")
    }
}

class RoomSessionRepository(
    private val database: AppDatabase,
) : SessionRepository {
    private val dao = database.sessionDao()

    override suspend fun insert(session: AdminSession): Outcome<AdminSession> = dbOutcome {
        dao.insert(session.toEntity())
        session
    }

    override suspend fun findByHash(tokenHash: String): AdminSession? =
        dao.findByHash(tokenHash)?.toDomain()

    override suspend fun touch(tokenHash: String, atMillis: Long) {
        dao.touch(tokenHash, atMillis)
    }

    override suspend fun delete(tokenHash: String) {
        dao.deleteByHash(tokenHash)
    }

    override suspend fun deleteForAdmin(adminId: String) {
        dao.deleteForAdmin(adminId)
    }

    override suspend fun deleteExpired(nowMillis: Long) {
        dao.deleteExpired(nowMillis)
    }
}

class RoomAuditRepository(
    private val database: AppDatabase,
    private val clock: AppClock,
) : AuditRepository {
    private val dao = database.auditLogDao()
    private val writer = AuditWriter(dao, clock)

    override suspend fun record(
        adminId: String?,
        action: String,
        entityType: String,
        entityId: String?,
        summary: Map<String, String?>,
        ip: String?,
    ): Outcome<Unit> = dbOutcome {
        writer.record(adminId, action, entityType, entityId, summary, ip)
    }

    override fun observePage(limit: Int, offset: Int): Flow<List<AuditEntry>> =
        dao.observePage(limit.coerceIn(1, 200), offset.coerceAtLeast(0))
            .map { rows -> rows.map { it.toDomain() } }

    override suspend fun count(): Int = dao.count()
}
