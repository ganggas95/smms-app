package com.alhikmah.smms.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.alhikmah.smms.data.db.entity.AdminEntity

@Dao
interface AdminDao {
    @Query("SELECT COUNT(*) FROM admins")
    suspend fun count(): Int

    @Query("SELECT * FROM admins WHERE username = :username LIMIT 1")
    suspend fun findByUsername(username: String): AdminEntity?

    @Query("SELECT * FROM admins WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): AdminEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(entity: AdminEntity)

    @Query("UPDATE admins SET password_hash = :passwordHash, updated_at = :updatedAt WHERE id = :id")
    suspend fun updatePassword(id: String, passwordHash: String, updatedAt: Long)

    @Query("UPDATE admins SET last_login_at = :lastLoginAt, updated_at = :updatedAt WHERE id = :id")
    suspend fun updateLastLogin(id: String, lastLoginAt: Long, updatedAt: Long)
}
