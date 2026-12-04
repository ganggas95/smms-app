package com.alhikmah.smms.data.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "mosques")
data class MosqueEntity(
    @PrimaryKey val id: String = DEFAULT_ID,
    val name: String = "",
    val address: String? = null,
    val village: String? = null,
    val district: String? = null,
    val regency: String? = null,
    val province: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val timezone: String = "Asia/Makassar",
    @ColumnInfo(name = "logo_path") val logoPath: String? = null,
    val contact: String? = null,
    @ColumnInfo(name = "hijri_offset_days") val hijriOffsetDays: Int = 0,
    @ColumnInfo(name = "created_at") val createdAt: Long = 0L,
    @ColumnInfo(name = "updated_at") val updatedAt: Long = 0L,
) {
    companion object {
        const val DEFAULT_ID = "default"
    }
}
