package com.alhikmah.smms.data.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "friday_services",
    indices = [Index(value = ["service_date"], unique = true)],
)
data class FridayServiceEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "service_date") val serviceDate: String,
    @ColumnInfo(name = "khutbah_topic") val khutbahTopic: String? = null,
    val notes: String? = null,
    @ColumnInfo(name = "created_at") val createdAt: Long = 0L,
    @ColumnInfo(name = "updated_at") val updatedAt: Long = 0L,
)

@Entity(
    tableName = "friday_config",
    foreignKeys = [
        ForeignKey(
            entity = MediaAssetEntity::class,
            parentColumns = ["id"],
            childColumns = ["audio_asset_id"],
            onDelete = ForeignKey.RESTRICT,
        ),
    ],
    indices = [Index(value = ["audio_asset_id"])],
)
data class FridayConfigEntity(
    @PrimaryKey val id: String = "default",
    val enabled: Boolean = true,
    @ColumnInfo(name = "audio_enabled") val audioEnabled: Boolean = false,
    @ColumnInfo(name = "audio_asset_id") val audioAssetId: String? = null,
    @ColumnInfo(name = "audio_lead_minutes") val audioLeadMinutes: Int = 15,
    @ColumnInfo(name = "audio_loop") val audioLoop: Boolean = false,
    @ColumnInfo(name = "khutbah_minutes") val khutbahMinutes: Int = 20,
    @ColumnInfo(name = "shalat_minutes") val shalatMinutes: Int = 10,
    @ColumnInfo(name = "updated_at") val updatedAt: Long = 0L,
)

@Entity(
    tableName = "friday_assignments",
    foreignKeys = [
        ForeignKey(
            entity = FridayServiceEntity::class,
            parentColumns = ["id"],
            childColumns = ["friday_service_id"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = OfficerEntity::class,
            parentColumns = ["id"],
            childColumns = ["officer_id"],
            onDelete = ForeignKey.RESTRICT,
        ),
    ],
    indices = [
        Index(value = ["friday_service_id", "role"], unique = true),
        Index(value = ["officer_id"]),
    ],
)
data class FridayAssignmentEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "friday_service_id") val fridayServiceId: String,
    @ColumnInfo(name = "officer_id") val officerId: String,
    val role: String,
)
