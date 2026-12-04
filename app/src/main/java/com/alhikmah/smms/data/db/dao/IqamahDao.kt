package com.alhikmah.smms.data.db.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.alhikmah.smms.data.db.entity.IqamahOverrideEntity
import com.alhikmah.smms.data.db.entity.IqamahRuleEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface IqamahDao {
    @Query("SELECT * FROM iqamah_rules ORDER BY prayer_name")
    fun observeRules(): Flow<List<IqamahRuleEntity>>

    @Query("SELECT * FROM iqamah_rules ORDER BY prayer_name")
    suspend fun getRules(): List<IqamahRuleEntity>

    @Upsert
    suspend fun upsertRule(entity: IqamahRuleEntity)

    @Query("SELECT * FROM iqamah_overrides WHERE prayer_date = :date")
    fun observeOverrides(date: String): Flow<List<IqamahOverrideEntity>>

    @Query("SELECT * FROM iqamah_overrides WHERE prayer_date = :date")
    suspend fun getOverrides(date: String): List<IqamahOverrideEntity>

    @Query(
        "SELECT * FROM iqamah_overrides " +
            "WHERE prayer_date = :date AND prayer_name = :prayerName LIMIT 1",
    )
    suspend fun findOverride(date: String, prayerName: String): IqamahOverrideEntity?

    @Query("SELECT * FROM iqamah_overrides WHERE id = :id LIMIT 1")
    suspend fun getOverrideById(id: String): IqamahOverrideEntity?

    @Upsert
    suspend fun upsertOverride(entity: IqamahOverrideEntity)

    @Query("DELETE FROM iqamah_overrides WHERE id = :id")
    suspend fun deleteOverride(id: String)
}
