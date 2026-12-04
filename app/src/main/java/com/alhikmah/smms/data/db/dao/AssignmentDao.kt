package com.alhikmah.smms.data.db.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.alhikmah.smms.data.db.entity.OfficerAssignmentEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface AssignmentDao {
    @Query(
        "SELECT * FROM officer_assignments WHERE assignment_date = :date " +
            "ORDER BY prayer_name",
    )
    fun observeByDate(date: String): Flow<List<OfficerAssignmentEntity>>

    @Query(
        "SELECT * FROM officer_assignments WHERE assignment_date = :date " +
            "ORDER BY prayer_name",
    )
    suspend fun getByDate(date: String): List<OfficerAssignmentEntity>

    @Query(
        "SELECT * FROM officer_assignments " +
            "WHERE assignment_date BETWEEN :startDate AND :endDate " +
            "ORDER BY assignment_date, prayer_name",
    )
    fun observeBetween(startDate: String, endDate: String): Flow<List<OfficerAssignmentEntity>>

    @Query(
        "SELECT * FROM officer_assignments " +
            "WHERE assignment_date = :date AND prayer_name = :prayerName LIMIT 1",
    )
    suspend fun find(date: String, prayerName: String): OfficerAssignmentEntity?

    @Query("SELECT * FROM officer_assignments WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): OfficerAssignmentEntity?

    @Upsert
    suspend fun upsert(entity: OfficerAssignmentEntity)

    @Query("DELETE FROM officer_assignments WHERE id = :id")
    suspend fun deleteById(id: String)
}
