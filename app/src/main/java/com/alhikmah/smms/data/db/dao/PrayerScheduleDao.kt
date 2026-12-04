package com.alhikmah.smms.data.db.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.alhikmah.smms.data.db.entity.PrayerScheduleEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface PrayerScheduleDao {
    @Query("SELECT * FROM prayer_schedules WHERE prayer_date = :date ORDER BY prayer_time")
    fun observeByDate(date: String): Flow<List<PrayerScheduleEntity>>

    @Query("SELECT * FROM prayer_schedules WHERE prayer_date = :date ORDER BY prayer_time")
    suspend fun getByDate(date: String): List<PrayerScheduleEntity>

    @Query(
        "SELECT * FROM prayer_schedules " +
            "WHERE prayer_date BETWEEN :startDate AND :endDate ORDER BY prayer_date, prayer_time",
    )
    fun observeBetween(startDate: String, endDate: String): Flow<List<PrayerScheduleEntity>>

    @Query(
        "SELECT * FROM prayer_schedules " +
            "WHERE prayer_date BETWEEN :startDate AND :endDate ORDER BY prayer_date, prayer_time",
    )
    suspend fun getBetween(startDate: String, endDate: String): List<PrayerScheduleEntity>

    @Query(
        "SELECT * FROM prayer_schedules " +
            "WHERE prayer_date = :date AND prayer_name = :prayerName LIMIT 1",
    )
    suspend fun find(date: String, prayerName: String): PrayerScheduleEntity?

    @Query("SELECT * FROM prayer_schedules WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): PrayerScheduleEntity?

    @Upsert
    suspend fun upsert(entity: PrayerScheduleEntity)

    @Query("DELETE FROM prayer_schedules WHERE id = :id")
    suspend fun deleteById(id: String)
}
