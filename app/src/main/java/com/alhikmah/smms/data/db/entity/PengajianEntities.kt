package com.alhikmah.smms.data.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * One digital banner event. The banner file itself lives in `filesDir/pengajian` and is addressed
 * by [imageVersion]; only the version is stored in the database.
 */
@Entity(
    tableName = "pengajian_events",
    indices = [
        Index(value = ["event_date"]),
    ],
)
data class PengajianEventEntity(
    @PrimaryKey val id: String,
    val title: String,
    @ColumnInfo(name = "event_date") val eventDate: String,
    @ColumnInfo(name = "start_time") val startTime: String,
    @ColumnInfo(name = "end_time") val endTime: String,
    @ColumnInfo(name = "focus_mode") val focusMode: Boolean = false,
    @ColumnInfo(name = "is_enabled") val isEnabled: Boolean = true,
    @ColumnInfo(name = "image_version") val imageVersion: Long? = null,
    @ColumnInfo(name = "created_at") val createdAt: Long = 0L,
    @ColumnInfo(name = "updated_at") val updatedAt: Long = 0L,
)
