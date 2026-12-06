package com.alhikmah.smms.data.db.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.alhikmah.smms.data.db.entity.AuxiliaryTimeEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface AuxiliaryTimeDao {
    @Query(
        "SELECT * FROM auxiliary_times " +
            "WHERE prayer_date BETWEEN :startDate AND :endDate ORDER BY prayer_date, time_name",
    )
    fun observeBetween(startDate: String, endDate: String): Flow<List<AuxiliaryTimeEntity>>

    @Query(
        "SELECT * FROM auxiliary_times " +
            "WHERE prayer_date BETWEEN :startDate AND :endDate ORDER BY prayer_date, time_name",
    )
    suspend fun getBetween(startDate: String, endDate: String): List<AuxiliaryTimeEntity>

    @Query(
        "SELECT * FROM auxiliary_times " +
            "WHERE prayer_date = :date AND time_name = :timeName LIMIT 1",
    )
    suspend fun find(date: String, timeName: String): AuxiliaryTimeEntity?

    @Query("SELECT * FROM auxiliary_times WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): AuxiliaryTimeEntity?

    @Upsert
    suspend fun upsert(entity: AuxiliaryTimeEntity)

    @Query("DELETE FROM auxiliary_times WHERE id = :id")
    suspend fun delete(id: String)
}
