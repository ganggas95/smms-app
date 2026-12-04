package com.alhikmah.smms.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import com.alhikmah.smms.data.db.entity.AdminEntity
import com.alhikmah.smms.data.db.entity.AppSettingEntity
import com.alhikmah.smms.data.db.entity.MosqueEntity
import com.alhikmah.smms.data.db.entity.PrayerScheduleEntity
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

@Dao
interface PrayerScheduleDao {
    @Query("SELECT * FROM prayer_schedules WHERE prayer_date = :date ORDER BY prayer_time")
    fun observeByDate(date: String): Flow<List<PrayerScheduleEntity>>

    @Query("SELECT * FROM prayer_schedules WHERE prayer_date = :date ORDER BY prayer_time")
    suspend fun getByDate(date: String): List<PrayerScheduleEntity>

    @Query(
        "SELECT * FROM prayer_schedules " +
            "WHERE prayer_date = :date AND prayer_name = :prayerName LIMIT 1",
    )
    suspend fun find(date: String, prayerName: String): PrayerScheduleEntity?

    @Upsert
    suspend fun upsert(entity: PrayerScheduleEntity)

    @Query("DELETE FROM prayer_schedules WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface AdminDao {
    @Query("SELECT COUNT(*) FROM admins")
    suspend fun count(): Int

    @Query("SELECT * FROM admins WHERE username = :username LIMIT 1")
    suspend fun findByUsername(username: String): AdminEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(entity: AdminEntity)
}

@Dao
interface AppSettingDao {
    @Query("SELECT value FROM app_settings WHERE `key` = :key LIMIT 1")
    suspend fun get(key: String): String?

    @Query("SELECT value FROM app_settings WHERE `key` = :key LIMIT 1")
    fun observe(key: String): Flow<String?>

    @Upsert
    suspend fun put(entity: AppSettingEntity)
}
