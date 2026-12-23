package com.alhikmah.smms.data.repository

import androidx.room.withTransaction
import com.alhikmah.smms.data.db.AppDatabase
import com.alhikmah.smms.data.db.entity.AppSettingEntity
import com.alhikmah.smms.data.db.entity.AudioEventEntity
import com.alhikmah.smms.data.db.entity.AudioMarkerEntity
import com.alhikmah.smms.data.db.entity.AudioPriorityEventEntity
import com.alhikmah.smms.data.db.entity.DisplayConfigEntity
import com.alhikmah.smms.data.db.entity.FridayConfigEntity
import com.alhikmah.smms.data.db.entity.IqamahRuleEntity
import com.alhikmah.smms.data.db.entity.MosqueEntity
import com.alhikmah.smms.domain.model.AudioMarkerSlot
import com.alhikmah.smms.domain.model.FridayConfig
import com.alhikmah.smms.domain.model.IqamahRule
import com.alhikmah.smms.domain.model.PrayerName
import com.alhikmah.smms.domain.model.SlideType
import com.alhikmah.smms.domain.settings.AppSettingKeys
import com.alhikmah.smms.platform.AppClock

/**
 * First-run data: mosque shell, iqamah defaults, display rotation defaults, and typed settings.
 * Idempotent; guarded by the `schema.seeded` setting.
 */
class DatabaseSeeder(
    private val database: AppDatabase,
    private val clock: AppClock,
    private val defaultTimezone: String,
) {
    /**
     * Adds rows introduced after the first-run seed. Called on every warm-up; idempotent.
     */
    suspend fun ensureContentDefaults() {
        database.withTransaction {
            val now = clock.nowMillis()
            val display = database.displayConfigDao().getAll()
            var nextOrder = display.maxOfOrNull { it.displayOrder }?.plus(1) ?: 4
            listOf(
                SlideType.MEDIA to 30,
                SlideType.TARAWIH to 15,
                SlideType.PENGAJIAN to 20,
            ).forEach { (slide, duration) ->
                if (display.none { it.slideType == slide.id }) {
                    database.displayConfigDao().upsertAll(
                        listOf(
                            DisplayConfigEntity(
                                slideType = slide.id,
                                durationSeconds = duration,
                                isEnabled = true,
                                displayOrder = nextOrder,
                                updatedAt = now,
                            ),
                        ),
                    )
                    nextOrder += 1
                }
            }
            if (database.audioEventDao().getAll().isEmpty()) {
                database.audioEventDao().upsertAll(
                    PrayerName.entries.map { prayer ->
                        AudioEventEntity(
                            prayerName = prayer.id,
                            leadMinutes = 15,
                            loop = false,
                            enabled = false,
                            updatedAt = now,
                        )
                    },
                )
            }
            (lowPowerSettingDefaults() + powerAutomationSettingDefaults()).forEach { (key, value) ->
                if (database.appSettingDao().get(key) == null) {
                    database.appSettingDao().put(
                        AppSettingEntity(key = key, value = value, updatedAt = now),
                    )
                }
            }
            if (database.audioMarkerDao().getAll().isEmpty()) {
                database.audioMarkerDao().upsertAll(
                    AudioMarkerSlot.entries.map { slot ->
                        AudioMarkerEntity(
                            markerSlot = slot.id,
                            enabled = false,
                            updatedAt = now,
                        )
                    },
                )
            }
            if (database.fridayDao().getConfig() == null) {
                database.fridayDao().upsertConfig(
                    FridayConfigEntity(
                        id = FridayConfig.DEFAULT_ID,
                        updatedAt = now,
                    ),
                )
            }
            if (database.audioPriorityEventDao().getAll().isEmpty()) {
                database.audioPriorityEventDao().upsertAll(
                    PrayerName.entries.map { prayer ->
                        AudioPriorityEventEntity(
                            prayerName = prayer.id,
                            leadMinutes = 15,
                            loop = true,
                            enabled = false,
                            updatedAt = now,
                        )
                    },
                )
            }
            AudioPlaylistBackfill.run(database)
        }
    }

    suspend fun seedIfNeeded() {
        database.withTransaction {
            if (database.appSettingDao().get(AppSettingKeys.SCHEMA_SEEDED) == "true") {
                return@withTransaction
            }
            val now = clock.nowMillis()

            if (database.mosqueDao().get(MosqueEntity.DEFAULT_ID) == null) {
                database.mosqueDao().upsert(
                    MosqueEntity(
                        name = "",
                        timezone = defaultTimezone,
                        createdAt = now,
                        updatedAt = now,
                    ),
                )
            }

            if (database.iqamahDao().getRules().isEmpty()) {
                val defaults = mapOf(
                    PrayerName.SUBUH to 20,
                    PrayerName.ZUHUR to 10,
                    PrayerName.ASAR to 10,
                    PrayerName.MAGRIB to 5,
                    PrayerName.ISYA to 10,
                )
                defaults.forEach { (prayer, minutes) ->
                    database.iqamahDao().upsertRule(
                        IqamahRuleEntity(
                            prayerName = prayer.id,
                            intervalMinutes = minutes,
                            updatedAt = now,
                        ),
                    )
                }
            }

            if (database.displayConfigDao().getAll().isEmpty()) {
                val defaults = listOf(
                    SlideType.PRAYER to (30 to 0),
                    SlideType.OFFICERS to (15 to 1),
                    SlideType.FRIDAY to (15 to 2),
                    SlideType.ANNOUNCEMENTS to (20 to 3),
                )
                database.displayConfigDao().upsertAll(
                    defaults.map { (slide, config) ->
                        DisplayConfigEntity(
                            slideType = slide.id,
                            durationSeconds = config.first,
                            isEnabled = true,
                            displayOrder = config.second,
                            updatedAt = now,
                        )
                    },
                )
            }

            val settings = mapOf(
                AppSettingKeys.SETUP_COMPLETED to "false",
                AppSettingKeys.SERVER_PORT to "8080",
                AppSettingKeys.PRIORITY_PRE_AZAN_MINUTES to "10",
                AppSettingKeys.PRIORITY_AZAN_MINUTES to "2",
                AppSettingKeys.PRIORITY_IQAMAH_MINUTES to "5",
                AppSettingKeys.PRIORITY_RECOVERY_MINUTES to "5",
                AppSettingKeys.SCREEN_BLANKING_MODE to "NEVER",
                AppSettingKeys.DISPLAY_LOW_POWER_ENABLED to "false",
                AppSettingKeys.DISPLAY_LOW_POWER_START to "00:00",
                AppSettingKeys.DISPLAY_LOW_POWER_DURATION_MINUTES to "360",
                AppSettingKeys.DISPLAY_LOW_POWER_DIM_PERCENT to "30",
                AppSettingKeys.CLOCK_WARN_SECONDS to "5",
                AppSettingKeys.SESSION_ABSOLUTE_MINUTES to "720",
                AppSettingKeys.SESSION_IDLE_MINUTES to "240",
                AppSettingKeys.ALLOWED_SUBNETS to "PRIVATE",
                AppSettingKeys.BACKUP_ENCRYPTION to "OFF",
                AppSettingKeys.SYNC_PROVIDER to "NONE",
                AppSettingKeys.SYNC_EQURAN_AUTO_SYNC to "false",
                AppSettingKeys.SYNC_EQURAN_AUTO_APPROVE_NEW to "false",
                AppSettingKeys.SYNC_EQURAN_TERMS_VERSION to "2025-06-15",
                AppSettingKeys.HIJRI_OFFSET_DAYS to "0",
                AppSettingKeys.POWER_ENABLED to "false",
                AppSettingKeys.POWER_DEVICE_URL to "",
                AppSettingKeys.POWER_DEVICE_TOKEN to "",
                AppSettingKeys.POWER_AUTO_ON_ENABLED to "false",
                AppSettingKeys.POWER_AUTO_ON_LEAD_SECONDS to "60",
                AppSettingKeys.POWER_AUTO_OFF_ENABLED to "false",
            )
            settings.forEach { (key, value) ->
                if (database.appSettingDao().get(key) == null) {
                    database.appSettingDao().put(
                        AppSettingEntity(key = key, value = value, updatedAt = now),
                    )
                }
            }

            database.appSettingDao().put(
                AppSettingEntity(
                    key = AppSettingKeys.SCHEMA_SEEDED,
                    value = "true",
                    updatedAt = now,
                ),
            )
        }
    }

    fun defaultIqamahRules(): List<IqamahRule> = listOf(
        IqamahRule(PrayerName.SUBUH, 20),
        IqamahRule(PrayerName.ZUHUR, 10),
        IqamahRule(PrayerName.ASAR, 10),
        IqamahRule(PrayerName.MAGRIB, 5),
        IqamahRule(PrayerName.ISYA, 10),
    )
}

private fun lowPowerSettingDefaults(): Map<String, String> = mapOf(
    AppSettingKeys.DISPLAY_LOW_POWER_ENABLED to "false",
    AppSettingKeys.DISPLAY_LOW_POWER_START to "00:00",
    AppSettingKeys.DISPLAY_LOW_POWER_DURATION_MINUTES to "360",
    AppSettingKeys.DISPLAY_LOW_POWER_DIM_PERCENT to "30",
)

private fun powerAutomationSettingDefaults(): Map<String, String> = mapOf(
    AppSettingKeys.POWER_AUTO_ON_ENABLED to "false",
    AppSettingKeys.POWER_AUTO_ON_LEAD_SECONDS to "60",
    AppSettingKeys.POWER_AUTO_OFF_ENABLED to "false",
)
