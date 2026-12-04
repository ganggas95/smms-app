package com.alhikmah.smms.data.db.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.alhikmah.smms.data.db.entity.MosqueEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface MosqueDao {
    @Query("SELECT * FROM mosques WHERE id = :id LIMIT 1")
    fun observe(id: String): Flow<MosqueEntity?>

    @Query("SELECT * FROM mosques WHERE id = :id LIMIT 1")
    suspend fun get(id: String): MosqueEntity?

    @Upsert
    suspend fun upsert(entity: MosqueEntity)
}
