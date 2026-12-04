package com.alhikmah.smms.data.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "prayer_schedules",
    indices = [
        Index(value = ["prayer_date", "prayer_name"], unique = true),
        Index(value = ["prayer_date"]),
    ],
)
data class PrayerScheduleEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "prayer_date") val prayerDate: String,
    @ColumnInfo(name = "prayer_name") val prayerName: String,
    @ColumnInfo(name = "prayer_time") val prayerTime: String,
    val source: String = "MANUAL",
    @ColumnInfo(name = "is_approved") val isApproved: Boolean = true,
    @ColumnInfo(name = "updated_at") val updatedAt: Long = 0L,
)
