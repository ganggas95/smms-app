package com.alhikmah.smms.data.db.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.alhikmah.smms.data.db.entity.SyncCandidateEntity
import com.alhikmah.smms.data.db.entity.SyncMonthCacheEntity
import com.alhikmah.smms.data.db.entity.SyncMetadataEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SyncDao {
    @Query("SELECT * FROM sync_metadata WHERE provider = :provider LIMIT 1")
    suspend fun getMetadata(provider: String): SyncMetadataEntity?

    @Query("SELECT * FROM sync_metadata WHERE provider = :provider LIMIT 1")
    fun observeMetadata(provider: String): Flow<SyncMetadataEntity?>

    @Upsert
    suspend fun upsertMetadata(entity: SyncMetadataEntity)

    @Upsert
    suspend fun upsertCandidates(entities: List<SyncCandidateEntity>)

    @Query("SELECT * FROM sync_candidates WHERE status = 'PENDING' ORDER BY prayer_date, prayer_name")
    suspend fun getPendingCandidates(): List<SyncCandidateEntity>

    @Query("SELECT * FROM sync_candidates WHERE id = :id LIMIT 1")
    suspend fun getCandidateById(id: String): SyncCandidateEntity?

    @Query("SELECT COUNT(*) FROM sync_candidates WHERE status = 'PENDING'")
    suspend fun countPendingCandidates(): Int

    @Query("DELETE FROM sync_candidates WHERE status = 'PENDING'")
    suspend fun deletePendingCandidates()

    @Query("SELECT * FROM sync_candidates WHERE status = 'PENDING' ORDER BY prayer_date, prayer_name")
    fun observePendingCandidates(): Flow<List<SyncCandidateEntity>>

    @Query("UPDATE sync_candidates SET status = :status, applied_at = :appliedAt WHERE id = :id")
    suspend fun updateCandidateStatus(id: String, status: String, appliedAt: Long?)

    @Query("DELETE FROM sync_candidates WHERE status != 'PENDING'")
    suspend fun deleteResolvedCandidates()

    @Query(
        "SELECT * FROM sync_month_cache " +
            "WHERE provider = :provider AND province = :province AND kabkota = :kabkota " +
            "AND year_month = :yearMonth LIMIT 1",
    )
    suspend fun getMonthCache(
        provider: String,
        province: String,
        kabkota: String,
        yearMonth: String,
    ): SyncMonthCacheEntity?

    @Upsert
    suspend fun upsertMonthCache(entity: SyncMonthCacheEntity)

    @Query("DELETE FROM sync_month_cache WHERE expires_at <= :now")
    suspend fun deleteExpiredMonthCache(now: Long)
}
