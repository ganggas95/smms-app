package com.alhikmah.smms.data.db.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.alhikmah.smms.data.db.entity.FridayAssignmentEntity
import com.alhikmah.smms.data.db.entity.FridayConfigEntity
import com.alhikmah.smms.data.db.entity.FridayServiceEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface FridayDao {
    @Query(
        "SELECT * FROM friday_services WHERE service_date >= :fromDate " +
            "ORDER BY service_date LIMIT :limit",
    )
    fun observeUpcoming(fromDate: String, limit: Int): Flow<List<FridayServiceEntity>>

    @Query(
        "SELECT * FROM friday_services WHERE service_date BETWEEN :startDate AND :endDate " +
            "ORDER BY service_date",
    )
    fun observeBetween(startDate: String, endDate: String): Flow<List<FridayServiceEntity>>

    @Query("SELECT * FROM friday_services WHERE service_date = :date LIMIT 1")
    suspend fun getByDate(date: String): FridayServiceEntity?

    @Query("SELECT * FROM friday_services WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): FridayServiceEntity?

    @Upsert
    suspend fun upsertService(entity: FridayServiceEntity)

    @Query("DELETE FROM friday_services WHERE id = :id")
    suspend fun deleteService(id: String)

    @Query("SELECT * FROM friday_config WHERE id = :id LIMIT 1")
    fun observeConfig(id: String = "default"): Flow<FridayConfigEntity?>

    @Query("SELECT * FROM friday_config WHERE id = :id LIMIT 1")
    suspend fun getConfig(id: String = "default"): FridayConfigEntity?

    @Upsert
    suspend fun upsertConfig(entity: FridayConfigEntity)

    @Query("SELECT * FROM friday_assignments WHERE friday_service_id = :serviceId")
    fun observeAssignments(serviceId: String): Flow<List<FridayAssignmentEntity>>

    @Query("SELECT * FROM friday_assignments WHERE friday_service_id = :serviceId")
    suspend fun getAssignments(serviceId: String): List<FridayAssignmentEntity>

    @Upsert
    suspend fun upsertAssignment(entity: FridayAssignmentEntity)

    @Query(
        "DELETE FROM friday_assignments " +
            "WHERE friday_service_id = :serviceId AND role = :role",
    )
    suspend fun deleteAssignment(serviceId: String, role: String)
}
