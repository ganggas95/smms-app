package com.alhikmah.smms.data.db.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.alhikmah.smms.data.db.entity.AnnouncementEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface AnnouncementDao {
    @Query(
        "SELECT * FROM announcements " +
            "WHERE is_active = 1 AND archived_at IS NULL " +
            "AND start_at <= :now AND (end_at IS NULL OR end_at > :now) " +
            "ORDER BY priority DESC, start_at DESC",
    )
    fun observeActive(now: Long): Flow<List<AnnouncementEntity>>

    @Query(
        "SELECT * FROM announcements " +
            "WHERE is_active = 1 AND archived_at IS NULL " +
            "AND start_at <= :now AND (end_at IS NULL OR end_at > :now) " +
            "ORDER BY priority DESC, start_at DESC",
    )
    suspend fun getActive(now: Long): List<AnnouncementEntity>

    @Query("SELECT * FROM announcements ORDER BY start_at DESC")
    fun observeAll(): Flow<List<AnnouncementEntity>>

    @Query("SELECT * FROM announcements WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): AnnouncementEntity?

    @Upsert
    suspend fun upsert(entity: AnnouncementEntity)

    @Query(
        "UPDATE announcements SET is_active = 0, archived_at = :archivedAt, " +
            "updated_at = :archivedAt WHERE id = :id",
    )
    suspend fun archive(id: String, archivedAt: Long)
}
