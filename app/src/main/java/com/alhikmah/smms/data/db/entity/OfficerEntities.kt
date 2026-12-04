package com.alhikmah.smms.data.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "officers",
    indices = [Index(value = ["is_active"]), Index(value = ["category"])],
)
data class OfficerEntity(
    @PrimaryKey val id: String,
    val name: String,
    val category: String,
    val phone: String? = null,
    val notes: String? = null,
    @ColumnInfo(name = "is_active") val isActive: Boolean = true,
    @ColumnInfo(name = "archived_at") val archivedAt: Long? = null,
    @ColumnInfo(name = "created_at") val createdAt: Long = 0L,
    @ColumnInfo(name = "updated_at") val updatedAt: Long = 0L,
)

@Entity(
    tableName = "officer_assignments",
    foreignKeys = [
        ForeignKey(
            entity = OfficerEntity::class,
            parentColumns = ["id"],
            childColumns = ["imam_id"],
            onDelete = ForeignKey.RESTRICT,
        ),
        ForeignKey(
            entity = OfficerEntity::class,
            parentColumns = ["id"],
            childColumns = ["muazin_id"],
            onDelete = ForeignKey.RESTRICT,
        ),
    ],
    indices = [
        Index(value = ["assignment_date", "prayer_name"], unique = true),
        Index(value = ["assignment_date"]),
        Index(value = ["imam_id"]),
        Index(value = ["muazin_id"]),
    ],
)
data class OfficerAssignmentEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "assignment_date") val assignmentDate: String,
    @ColumnInfo(name = "prayer_name") val prayerName: String,
    @ColumnInfo(name = "imam_id") val imamId: String? = null,
    @ColumnInfo(name = "muazin_id") val muazinId: String? = null,
    val notes: String? = null,
    @ColumnInfo(name = "created_at") val createdAt: Long = 0L,
    @ColumnInfo(name = "updated_at") val updatedAt: Long = 0L,
)
