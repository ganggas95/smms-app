package com.alhikmah.smms.data.db.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.alhikmah.smms.data.db.entity.OfficerEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface OfficerDao {
    @Query("SELECT * FROM officers ORDER BY is_active DESC, name COLLATE NOCASE")
    fun observeAll(): Flow<List<OfficerEntity>>

    @Query("SELECT * FROM officers WHERE is_active = 1 ORDER BY name COLLATE NOCASE")
    fun observeActive(): Flow<List<OfficerEntity>>

    @Query("SELECT * FROM officers WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): OfficerEntity?

    @Upsert
    suspend fun upsert(entity: OfficerEntity)

    @Query(
        "SELECT COUNT(*) FROM officer_assignments " +
            "WHERE imam_id = :officerId OR muazin_id = :officerId",
    )
    suspend fun assignmentCount(officerId: String): Int

    @Query("SELECT COUNT(*) FROM friday_assignments WHERE officer_id = :officerId")
    suspend fun fridayAssignmentCount(officerId: String): Int
}
