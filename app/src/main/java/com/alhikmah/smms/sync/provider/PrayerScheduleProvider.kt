package com.alhikmah.smms.sync.provider

import com.alhikmah.smms.domain.Outcome
import com.alhikmah.smms.sync.model.ProviderMonth
import java.time.YearMonth

/**
 * Provider abstraction so EQuran can later be joined by another verified source without changing
 * the sync engine or API.
 */
interface PrayerScheduleProvider {
    val id: String
    val displayName: String
    val attribution: String

    suspend fun provinces(): Outcome<List<String>>

    suspend fun cities(province: String): Outcome<List<String>>

    suspend fun month(province: String, kabkota: String, yearMonth: YearMonth): Outcome<ProviderMonth>

    fun parseMonth(
        payload: String,
        province: String,
        kabkota: String,
        yearMonth: YearMonth,
    ): Outcome<ProviderMonth>
}
