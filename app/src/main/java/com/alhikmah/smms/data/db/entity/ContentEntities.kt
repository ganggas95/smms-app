package com.alhikmah.smms.data.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "inspiration_items",
    indices = [Index(value = ["is_active", "sort_order"]), Index(value = ["category"])],
)
data class InspirationEntity(
    @PrimaryKey val id: String,
    val category: String,
    @ColumnInfo(name = "arabic_text") val arabicText: String? = null,
    val text: String,
    val source: String? = null,
    @ColumnInfo(name = "sort_order") val sortOrder: Int = 0,
    @ColumnInfo(name = "is_active") val isActive: Boolean = true,
    @ColumnInfo(name = "created_at") val createdAt: Long = 0L,
    @ColumnInfo(name = "updated_at") val updatedAt: Long = 0L,
)

@Entity(
    tableName = "media_assets",
    indices = [Index(value = ["kind"]), Index(value = ["category"])],
)
data class MediaAssetEntity(
    @PrimaryKey val id: String,
    val kind: String,
    val category: String? = null,
    val title: String,
    @ColumnInfo(name = "source_type") val sourceType: String,
    val url: String? = null,
    @ColumnInfo(name = "file_path") val filePath: String? = null,
    @ColumnInfo(name = "mime_type") val mimeType: String? = null,
    @ColumnInfo(name = "size_bytes") val sizeBytes: Long = 0L,
    @ColumnInfo(name = "duration_ms") val durationMs: Long? = null,
    @ColumnInfo(name = "created_at") val createdAt: Long = 0L,
    @ColumnInfo(name = "updated_at") val updatedAt: Long = 0L,
)

@Entity(
    tableName = "audio_events",
    foreignKeys = [
        ForeignKey(
            entity = MediaAssetEntity::class,
            parentColumns = ["id"],
            childColumns = ["asset_id"],
            onDelete = ForeignKey.RESTRICT,
        ),
    ],
    indices = [Index(value = ["asset_id"])],
)
data class AudioEventEntity(
    @PrimaryKey @ColumnInfo(name = "prayer_name") val prayerName: String,
    @ColumnInfo(name = "asset_id") val assetId: String? = null,
    @ColumnInfo(name = "lead_minutes") val leadMinutes: Int = 15,
    val loop: Boolean = false,
    val enabled: Boolean = false,
    @ColumnInfo(name = "updated_at") val updatedAt: Long = 0L,
)

@Entity(
    tableName = "audio_priority_events",
    foreignKeys = [
        ForeignKey(
            entity = MediaAssetEntity::class,
            parentColumns = ["id"],
            childColumns = ["asset_id"],
            onDelete = ForeignKey.RESTRICT,
        ),
    ],
    indices = [Index(value = ["asset_id"])],
)
data class AudioPriorityEventEntity(
    @PrimaryKey @ColumnInfo(name = "prayer_name") val prayerName: String,
    @ColumnInfo(name = "asset_id") val assetId: String? = null,
    @ColumnInfo(name = "lead_minutes") val leadMinutes: Int = 15,
    val loop: Boolean = false,
    val enabled: Boolean = false,
    @ColumnInfo(name = "updated_at") val updatedAt: Long = 0L,
)

@Entity(
    tableName = "audio_playlist_tracks",
    primaryKeys = ["slot_key", "asset_id"],
    foreignKeys = [
        ForeignKey(
            entity = MediaAssetEntity::class,
            parentColumns = ["id"],
            childColumns = ["asset_id"],
            onDelete = ForeignKey.RESTRICT,
        ),
    ],
    indices = [Index(value = ["asset_id"])],
)
data class AudioPlaylistTrackEntity(
    @ColumnInfo(name = "slot_key") val slotKey: String,
    @ColumnInfo(name = "asset_id") val assetId: String,
    @ColumnInfo(name = "sort_order") val sortOrder: Int = 0,
)


@Entity(
    tableName = "audio_markers",
    foreignKeys = [
        ForeignKey(
            entity = MediaAssetEntity::class,
            parentColumns = ["id"],
            childColumns = ["asset_id"],
            onDelete = ForeignKey.RESTRICT,
        ),
    ],
    indices = [Index(value = ["asset_id"])],
)
data class AudioMarkerEntity(
    @PrimaryKey @ColumnInfo(name = "marker_slot") val markerSlot: String,
    @ColumnInfo(name = "asset_id") val assetId: String? = null,
    val enabled: Boolean = false,
    @ColumnInfo(name = "updated_at") val updatedAt: Long = 0L,
)

@Entity(
    tableName = "friday_inspiration_flags",
    foreignKeys = [
        ForeignKey(
            entity = InspirationEntity::class,
            parentColumns = ["id"],
            childColumns = ["inspiration_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class FridayInspirationFlagEntity(
    @PrimaryKey @ColumnInfo(name = "inspiration_id") val inspirationId: String,
    @ColumnInfo(name = "created_at") val createdAt: Long = 0L,
)

@Entity(
    tableName = "ramadhan_inspiration_flags",
    foreignKeys = [
        ForeignKey(
            entity = InspirationEntity::class,
            parentColumns = ["id"],
            childColumns = ["inspiration_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class RamadhanInspirationFlagEntity(
    @PrimaryKey @ColumnInfo(name = "inspiration_id") val inspirationId: String,
    @ColumnInfo(name = "created_at") val createdAt: Long = 0L,
)

@Entity(
    tableName = "media_slides",
    foreignKeys = [
        ForeignKey(
            entity = MediaAssetEntity::class,
            parentColumns = ["id"],
            childColumns = ["asset_id"],
            onDelete = ForeignKey.RESTRICT,
        ),
    ],
    indices = [
        Index(value = ["asset_id"]),
        Index(value = ["enabled", "active_from", "active_until"]),
        Index(value = ["priority"]),
    ],
)
data class MediaSlideEntity(
    @PrimaryKey val id: String,
    val title: String,
    @ColumnInfo(name = "source_type") val sourceType: String,
    val url: String? = null,
    @ColumnInfo(name = "asset_id") val assetId: String? = null,
    val presentation: String,
    @ColumnInfo(name = "duration_seconds") val durationSeconds: Int,
    @ColumnInfo(name = "active_from") val activeFrom: Long? = null,
    @ColumnInfo(name = "active_until") val activeUntil: Long? = null,
    val priority: Int = 0,
    val enabled: Boolean = true,
    @ColumnInfo(name = "created_at") val createdAt: Long = 0L,
    @ColumnInfo(name = "updated_at") val updatedAt: Long = 0L,
)
