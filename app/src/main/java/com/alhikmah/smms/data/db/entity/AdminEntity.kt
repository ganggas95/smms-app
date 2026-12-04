package com.alhikmah.smms.data.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "admins",
    indices = [Index(value = ["username"], unique = true)],
)
data class AdminEntity(
    @PrimaryKey val id: String,
    val username: String,
    @ColumnInfo(name = "password_hash") val passwordHash: String,
    @ColumnInfo(name = "is_active") val isActive: Boolean = true,
    @ColumnInfo(name = "created_at") val createdAt: Long = 0L,
    @ColumnInfo(name = "updated_at") val updatedAt: Long = 0L,
    @ColumnInfo(name = "last_login_at") val lastLoginAt: Long? = null,
)

@Entity(
    tableName = "admin_sessions",
    foreignKeys = [
        ForeignKey(
            entity = AdminEntity::class,
            parentColumns = ["id"],
            childColumns = ["admin_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["admin_id"]), Index(value = ["expires_at"])],
)
data class AdminSessionEntity(
    @PrimaryKey @ColumnInfo(name = "token_hash") val tokenHash: String,
    @ColumnInfo(name = "admin_id") val adminId: String,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "expires_at") val expiresAt: Long,
    @ColumnInfo(name = "last_seen_at") val lastSeenAt: Long,
    val ip: String? = null,
    @ColumnInfo(name = "user_agent") val userAgent: String? = null,
)
