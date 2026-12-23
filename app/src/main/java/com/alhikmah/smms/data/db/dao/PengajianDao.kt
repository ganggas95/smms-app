package com.alhikmah.smms.data.db.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.alhikmah.smms.data.db.entity.PengajianEventEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface PengajianDao {
    @Query("SELECT * FROM pengajian_events ORDER BY event_date, start_time")
    fun observeAll(): Flow<List<PengajianEventEntity>>

    @Query("SELECT * FROM pengajian_events ORDER BY event_date, start_time")
    suspend fun getAll(): List<PengajianEventEntity>

    @Query("SELECT * FROM pengajian_events WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): PengajianEventEntity?

    @Upsert
    suspend fun upsert(entity: PengajianEventEntity)

    @Query("DELETE FROM pengajian_events WHERE id = :id")
    suspend fun delete(id: String)

    @Query(
        "UPDATE pengajian_events SET image_version = :version, updated_at = :updatedAt " +
            "WHERE id = :id",
    )
    suspend fun updateImageVersion(id: String, version: Long?, updatedAt: Long)
}
