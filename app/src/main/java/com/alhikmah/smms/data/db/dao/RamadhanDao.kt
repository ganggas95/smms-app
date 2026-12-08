package com.alhikmah.smms.data.db.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.alhikmah.smms.data.db.entity.RamadhanConfigEntity
import com.alhikmah.smms.data.db.entity.RamadhanOfficerEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface RamadhanDao {
    @Query("SELECT * FROM ramadhan_config WHERE id = :id LIMIT 1")
    fun observeConfig(id: String = "default"): Flow<RamadhanConfigEntity?>

    @Query("SELECT * FROM ramadhan_config WHERE id = :id LIMIT 1")
    suspend fun getConfig(id: String = "default"): RamadhanConfigEntity?

    @Upsert
    suspend fun upsertConfig(entity: RamadhanConfigEntity)

    @Query("SELECT * FROM ramadhan_officers ORDER BY night_date, role")
    fun observeOfficers(): Flow<List<RamadhanOfficerEntity>>

    @Query("SELECT * FROM ramadhan_officers ORDER BY night_date, role")
    suspend fun getOfficers(): List<RamadhanOfficerEntity>

    @Query("DELETE FROM ramadhan_officers")
    suspend fun deleteAllOfficers()

    @Upsert
    suspend fun upsertOfficers(entities: List<RamadhanOfficerEntity>)
}
