package com.alhikmah.smms.data.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "sync_metadata")
data class SyncMetadataEntity(
    @PrimaryKey val provider: String,
    @ColumnInfo(name = "last_attempt_at") val lastAttemptAt: Long? = null,
    @ColumnInfo(name = "last_success_at") val lastSuccessAt: Long? = null,
    @ColumnInfo(name = "last_imported_date") val lastImportedDate: String? = null,
    val status: String = "IDLE",
    @ColumnInfo(name = "error_message") val errorMessage: String? = null,
    @ColumnInfo(name = "provider_version") val providerVersion: String? = null,
    @ColumnInfo(name = "updated_at") val updatedAt: Long = 0L,
)

@Entity(
    tableName = "sync_candidates",
    indices = [
        Index(value = ["prayer_date", "prayer_name", "provider", "fetched_at"], unique = true),
        Index(value = ["status"]),
    ],
)
data class SyncCandidateEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "prayer_date") val prayerDate: String,
    @ColumnInfo(name = "prayer_name") val prayerName: String,
    @ColumnInfo(name = "old_time") val oldTime: String? = null,
    @ColumnInfo(name = "old_source") val oldSource: String? = null,
    @ColumnInfo(name = "new_time") val newTime: String,
    val provider: String,
    val status: String = "PENDING",
    @ColumnInfo(name = "fetched_at") val fetchedAt: Long,
    @ColumnInfo(name = "applied_at") val appliedAt: Long? = null,
)

@Entity(
    tableName = "sync_month_cache",
    primaryKeys = ["provider", "province", "kabkota", "year_month"],
    indices = [Index(value = ["expires_at"])],
)
data class SyncMonthCacheEntity(
    val provider: String,
    val province: String,
    val kabkota: String,
    @ColumnInfo(name = "year_month") val yearMonth: String,
    val payload: String,
    @ColumnInfo(name = "fetched_at") val fetchedAt: Long,
    @ColumnInfo(name = "expires_at") val expiresAt: Long,
)
