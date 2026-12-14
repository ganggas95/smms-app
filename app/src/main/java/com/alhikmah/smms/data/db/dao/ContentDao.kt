package com.alhikmah.smms.data.db.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.alhikmah.smms.data.db.entity.AudioEventEntity
import com.alhikmah.smms.data.db.entity.AudioMarkerEntity
import com.alhikmah.smms.data.db.entity.AudioPlaylistTrackEntity
import com.alhikmah.smms.data.db.entity.AudioPriorityEventEntity
import com.alhikmah.smms.data.db.entity.FridayInspirationFlagEntity
import com.alhikmah.smms.data.db.entity.InspirationEntity
import com.alhikmah.smms.data.db.entity.MediaAssetEntity
import com.alhikmah.smms.data.db.entity.MediaSlideEntity
import com.alhikmah.smms.data.db.entity.RamadhanInspirationFlagEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface InspirationDao {
    @Query("SELECT * FROM inspiration_items ORDER BY sort_order, updated_at")
    fun observeAll(): Flow<List<InspirationEntity>>

    @Query(
        "SELECT * FROM inspiration_items WHERE is_active = 1 " +
            "ORDER BY sort_order, updated_at",
    )
    fun observeActive(): Flow<List<InspirationEntity>>

    @Query("SELECT * FROM inspiration_items WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): InspirationEntity?

    @Upsert
    suspend fun upsert(entity: InspirationEntity)

    @Query("DELETE FROM inspiration_items WHERE id = :id")
    suspend fun delete(id: String)
}

@Dao
interface FridayInspirationFlagDao {
    @Query("SELECT * FROM friday_inspiration_flags")
    fun observeAll(): Flow<List<FridayInspirationFlagEntity>>

    @Query("SELECT * FROM friday_inspiration_flags")
    suspend fun getAll(): List<FridayInspirationFlagEntity>

    @Query("SELECT * FROM friday_inspiration_flags WHERE inspiration_id = :id LIMIT 1")
    suspend fun getById(id: String): FridayInspirationFlagEntity?

    @Upsert
    suspend fun upsert(entity: FridayInspirationFlagEntity)

    @Query("DELETE FROM friday_inspiration_flags WHERE inspiration_id = :id")
    suspend fun delete(id: String)
}

@Dao
interface RamadhanInspirationFlagDao {
    @Query("SELECT * FROM ramadhan_inspiration_flags")
    fun observeAll(): Flow<List<RamadhanInspirationFlagEntity>>

    @Query("SELECT * FROM ramadhan_inspiration_flags")
    suspend fun getAll(): List<RamadhanInspirationFlagEntity>

    @Query("SELECT * FROM ramadhan_inspiration_flags WHERE inspiration_id = :id LIMIT 1")
    suspend fun getById(id: String): RamadhanInspirationFlagEntity?

    @Upsert
    suspend fun upsert(entity: RamadhanInspirationFlagEntity)

    @Query("DELETE FROM ramadhan_inspiration_flags WHERE inspiration_id = :id")
    suspend fun delete(id: String)
}

@Dao
interface MediaAssetDao {
    @Query("SELECT * FROM media_assets ORDER BY created_at DESC")
    fun observeAll(): Flow<List<MediaAssetEntity>>

    @Query("SELECT * FROM media_assets WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): MediaAssetEntity?

    @Query("SELECT COUNT(*) FROM audio_events WHERE asset_id = :id")
    suspend fun countAudioReferences(id: String): Int

    @Query("SELECT COUNT(*) FROM media_slides WHERE asset_id = :id")
    suspend fun countSlideReferences(id: String): Int

    @Query("SELECT COUNT(*) FROM audio_priority_events WHERE asset_id = :id")
    suspend fun countAudioPriorityReferences(id: String): Int

    @Query("SELECT COUNT(*) FROM audio_markers WHERE asset_id = :id")
    suspend fun countAudioMarkerReferences(id: String): Int

    @Query("SELECT COUNT(*) FROM friday_config WHERE audio_asset_id = :id")
    suspend fun countFridayAudioReferences(id: String): Int

    @Query(
        "SELECT COUNT(*) FROM ramadhan_config WHERE imsak_20_asset_id = :id " +
            "OR imsak_10_asset_id = :id OR imsak_5_asset_id = :id " +
            "OR imsak_now_asset_id = :id",
    )
    suspend fun countRamadhanAudioReferences(id: String): Int

    @Upsert
    suspend fun upsert(entity: MediaAssetEntity)

    @Query("DELETE FROM media_assets WHERE id = :id")
    suspend fun delete(id: String)
}

@Dao
interface AudioEventDao {
    @Query("SELECT * FROM audio_events ORDER BY prayer_name")
    fun observeAll(): Flow<List<AudioEventEntity>>

    @Query("SELECT * FROM audio_events ORDER BY prayer_name")
    suspend fun getAll(): List<AudioEventEntity>

    @Upsert
    suspend fun upsertAll(entities: List<AudioEventEntity>)
}

@Dao
interface AudioPriorityEventDao {
    @Query("SELECT * FROM audio_priority_events ORDER BY prayer_name")
    fun observeAll(): Flow<List<AudioPriorityEventEntity>>

    @Query("SELECT * FROM audio_priority_events ORDER BY prayer_name")
    suspend fun getAll(): List<AudioPriorityEventEntity>

    @Upsert
    suspend fun upsertAll(entities: List<AudioPriorityEventEntity>)
}

@Dao
interface AudioPlaylistTrackDao {
    @Query("SELECT * FROM audio_playlist_tracks ORDER BY slot_key, sort_order, asset_id")
    fun observeAll(): Flow<List<AudioPlaylistTrackEntity>>

    @Query("SELECT * FROM audio_playlist_tracks ORDER BY slot_key, sort_order, asset_id")
    suspend fun getAll(): List<AudioPlaylistTrackEntity>

    @Query(
        "SELECT * FROM audio_playlist_tracks " +
            "WHERE slot_key = :slotKey ORDER BY sort_order, asset_id",
    )
    suspend fun getBySlot(slotKey: String): List<AudioPlaylistTrackEntity>

    @Query("DELETE FROM audio_playlist_tracks WHERE slot_key = :slotKey")
    suspend fun deleteBySlot(slotKey: String)

    @Upsert
    suspend fun upsertAll(entities: List<AudioPlaylistTrackEntity>)

    @Query("SELECT COUNT(*) FROM audio_playlist_tracks WHERE asset_id = :id")
    suspend fun countByAsset(id: String): Int
}

@Dao
interface MediaSlideDao {
    @Query("SELECT * FROM media_slides ORDER BY priority DESC, active_from DESC, created_at DESC")
    fun observeAll(): Flow<List<MediaSlideEntity>>

    @Query("SELECT * FROM media_slides ORDER BY priority DESC, active_from DESC, created_at DESC")
    suspend fun getAll(): List<MediaSlideEntity>

    @Query("SELECT * FROM media_slides WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): MediaSlideEntity?

    @Upsert
    suspend fun upsert(entity: MediaSlideEntity)

    @Query("DELETE FROM media_slides WHERE id = :id")
    suspend fun delete(id: String)
}

@Dao
interface AudioMarkerDao {
    @Query("SELECT * FROM audio_markers ORDER BY marker_slot")
    fun observeAll(): Flow<List<AudioMarkerEntity>>

    @Query("SELECT * FROM audio_markers ORDER BY marker_slot")
    suspend fun getAll(): List<AudioMarkerEntity>

    @Upsert
    suspend fun upsertAll(entities: List<AudioMarkerEntity>)
}
