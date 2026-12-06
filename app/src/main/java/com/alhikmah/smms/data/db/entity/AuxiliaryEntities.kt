package com.alhikmah.smms.data.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "auxiliary_times",
    indices = [
        Index(value = ["prayer_date", "time_name"], unique = true),
        Index(value = ["prayer_date"]),
    ],
)
data class AuxiliaryTimeEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "prayer_date") val prayerDate: String,
    @ColumnInfo(name = "time_name") val timeName: String,
    @ColumnInfo(name = "prayer_time") val prayerTime: String,
    val source: String = "MANUAL",
    @ColumnInfo(name = "created_at") val createdAt: Long = 0L,
    @ColumnInfo(name = "updated_at") val updatedAt: Long = 0L,
    @ColumnInfo(name = "updated_by") val updatedBy: String? = null,
)
