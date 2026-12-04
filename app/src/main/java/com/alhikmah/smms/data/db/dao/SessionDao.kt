package com.alhikmah.smms.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.alhikmah.smms.data.db.entity.AdminSessionEntity

@Dao
interface SessionDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: AdminSessionEntity)

    @Query("SELECT * FROM admin_sessions WHERE token_hash = :tokenHash LIMIT 1")
    suspend fun findByHash(tokenHash: String): AdminSessionEntity?

    @Query("UPDATE admin_sessions SET last_seen_at = :lastSeenAt WHERE token_hash = :tokenHash")
    suspend fun touch(tokenHash: String, lastSeenAt: Long)

    @Query("DELETE FROM admin_sessions WHERE token_hash = :tokenHash")
    suspend fun deleteByHash(tokenHash: String)

    @Query("DELETE FROM admin_sessions WHERE admin_id = :adminId")
    suspend fun deleteForAdmin(adminId: String)

    @Query("DELETE FROM admin_sessions WHERE expires_at <= :now")
    suspend fun deleteExpired(now: Long)
}
