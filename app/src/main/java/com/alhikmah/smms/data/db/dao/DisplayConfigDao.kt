package com.alhikmah.smms.data.db.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.alhikmah.smms.data.db.entity.DisplayConfigEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface DisplayConfigDao {
    @Query("SELECT * FROM display_configs ORDER BY display_order")
    fun observeAll(): Flow<List<DisplayConfigEntity>>

    @Query("SELECT * FROM display_configs ORDER BY display_order")
    suspend fun getAll(): List<DisplayConfigEntity>

    @Upsert
    suspend fun upsertAll(entities: List<DisplayConfigEntity>)
}
