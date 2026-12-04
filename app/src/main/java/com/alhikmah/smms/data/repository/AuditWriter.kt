package com.alhikmah.smms.data.repository

import com.alhikmah.smms.data.db.dao.AuditLogDao
import com.alhikmah.smms.data.db.entity.AuditLogEntity
import com.alhikmah.smms.platform.AppClock
import java.util.UUID
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * Writes append-only audit rows. Callers must never pass passwords, tokens, or request bodies.
 */
class AuditWriter(
    private val dao: AuditLogDao,
    private val clock: AppClock,
) {
    suspend fun record(
        adminId: String?,
        action: String,
        entityType: String,
        entityId: String?,
        summary: Map<String, String?> = emptyMap(),
        ip: String? = null,
    ) {
        val payload = buildJsonObject {
            summary.forEach { (key, value) ->
                if (value != null) put(key, value)
            }
        }.toString()

        dao.insert(
            AuditLogEntity(
                id = UUID.randomUUID().toString(),
                adminId = adminId,
                action = action,
                entityType = entityType,
                entityId = entityId,
                changeSummary = payload,
                ip = ip,
                createdAt = clock.nowMillis(),
            ),
        )
    }
}
