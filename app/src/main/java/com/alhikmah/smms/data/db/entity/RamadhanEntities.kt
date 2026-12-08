package com.alhikmah.smms.data.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "ramadhan_config",
    foreignKeys = [
        ForeignKey(
            entity = MediaAssetEntity::class,
            parentColumns = ["id"],
            childColumns = ["imsak_20_asset_id"],
            onDelete = ForeignKey.RESTRICT,
        ),
        ForeignKey(
            entity = MediaAssetEntity::class,
            parentColumns = ["id"],
            childColumns = ["imsak_10_asset_id"],
            onDelete = ForeignKey.RESTRICT,
        ),
        ForeignKey(
            entity = MediaAssetEntity::class,
            parentColumns = ["id"],
            childColumns = ["imsak_5_asset_id"],
            onDelete = ForeignKey.RESTRICT,
        ),
        ForeignKey(
            entity = MediaAssetEntity::class,
            parentColumns = ["id"],
            childColumns = ["imsak_now_asset_id"],
            onDelete = ForeignKey.RESTRICT,
        ),
    ],
    indices = [
        Index(value = ["imsak_20_asset_id"]),
        Index(value = ["imsak_10_asset_id"]),
        Index(value = ["imsak_5_asset_id"]),
        Index(value = ["imsak_now_asset_id"]),
    ],
)
data class RamadhanConfigEntity(
    @PrimaryKey val id: String = "default",
    val enabled: Boolean = true,
    @ColumnInfo(name = "first_night_date") val firstNightDate: String? = null,
    val nights: Int = 30,
    @ColumnInfo(name = "imsak_offset_minutes") val imsakOffsetMinutes: Int = 10,
    @ColumnInfo(name = "imsak_20_asset_id") val imsak20AssetId: String? = null,
    @ColumnInfo(name = "imsak_10_asset_id") val imsak10AssetId: String? = null,
    @ColumnInfo(name = "imsak_5_asset_id") val imsak5AssetId: String? = null,
    @ColumnInfo(name = "imsak_now_asset_id") val imsakNowAssetId: String? = null,
    @ColumnInfo(name = "updated_at") val updatedAt: Long = 0L,
)

@Entity(
    tableName = "ramadhan_officers",
    foreignKeys = [
        ForeignKey(
            entity = OfficerEntity::class,
            parentColumns = ["id"],
            childColumns = ["officer_id"],
            onDelete = ForeignKey.RESTRICT,
        ),
    ],
    indices = [
        Index(value = ["night_date", "role"], unique = true),
        Index(value = ["night_date"]),
        Index(value = ["officer_id"]),
    ],
)
data class RamadhanOfficerEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "night_date") val nightDate: String,
    val role: String,
    @ColumnInfo(name = "officer_id") val officerId: String,
)
