package com.alhikmah.smms.data.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "audit_logs",
    foreignKeys = [
        ForeignKey(
            entity = AdminEntity::class,
            parentColumns = ["id"],
            childColumns = ["admin_id"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [
        Index(value = ["created_at"]),
        Index(value = ["entity_type", "entity_id"]),
        Index(value = ["admin_id"]),
    ],
)
data class AuditLogEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "admin_id") val adminId: String? = null,
    val action: String,
    @ColumnInfo(name = "entity_type") val entityType: String,
    @ColumnInfo(name = "entity_id") val entityId: String? = null,
    @ColumnInfo(name = "change_summary") val changeSummary: String? = null,
    val ip: String? = null,
    @ColumnInfo(name = "created_at") val createdAt: Long,
)
