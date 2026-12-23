package com.alhikmah.smms.data.db

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Schema history:
 * - v1 (Phase 0): mosques, prayer_schedules, admins, app_settings.
 * - v2 (Phase 1): full operational schema.
 *
 * The altered tables are recreated instead of using ALTER TABLE ADD COLUMN so the resulting
 * schema (including defaults and indices) matches Room's exported v2 schema exactly.
 */
object DatabaseMigrations {
    val MIGRATION_1_2: Migration = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            migrateMosques(db)
            migratePrayerSchedules(db)
            migrateAdmins(db)
            createOfficers(db)
            createOfficerAssignments(db)
            createIqamah(db)
            createFriday(db)
            createAnnouncements(db)
            createDisplayConfigs(db)
            createSessions(db)
            createAuditLogs(db)
            createSync(db)
        }
    }

    val MIGRATION_2_3: Migration = object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `sync_candidates` ADD COLUMN `old_source` TEXT")
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `sync_month_cache` (
                    `provider` TEXT NOT NULL,
                    `province` TEXT NOT NULL,
                    `kabkota` TEXT NOT NULL,
                    `year_month` TEXT NOT NULL,
                    `payload` TEXT NOT NULL,
                    `fetched_at` INTEGER NOT NULL,
                    `expires_at` INTEGER NOT NULL,
                    PRIMARY KEY(`provider`, `province`, `kabkota`, `year_month`)
                )
                """.trimIndent(),
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_sync_month_cache_expires_at` " +
                    "ON `sync_month_cache` (`expires_at`)",
            )
        }
    }

    val MIGRATION_3_4: Migration = object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `inspiration_items` (
                    `id` TEXT NOT NULL,
                    `category` TEXT NOT NULL,
                    `arabic_text` TEXT,
                    `text` TEXT NOT NULL,
                    `source` TEXT,
                    `sort_order` INTEGER NOT NULL,
                    `is_active` INTEGER NOT NULL,
                    `created_at` INTEGER NOT NULL,
                    `updated_at` INTEGER NOT NULL,
                    PRIMARY KEY(`id`)
                )
                """.trimIndent(),
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_inspiration_items_is_active_sort_order` " +
                    "ON `inspiration_items` (`is_active`, `sort_order`)",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_inspiration_items_category` " +
                    "ON `inspiration_items` (`category`)",
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `media_assets` (
                    `id` TEXT NOT NULL,
                    `kind` TEXT NOT NULL,
                    `category` TEXT,
                    `title` TEXT NOT NULL,
                    `source_type` TEXT NOT NULL,
                    `url` TEXT,
                    `file_path` TEXT,
                    `mime_type` TEXT,
                    `size_bytes` INTEGER NOT NULL,
                    `duration_ms` INTEGER,
                    `created_at` INTEGER NOT NULL,
                    `updated_at` INTEGER NOT NULL,
                    PRIMARY KEY(`id`)
                )
                """.trimIndent(),
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_media_assets_kind` ON `media_assets` (`kind`)",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_media_assets_category` " +
                    "ON `media_assets` (`category`)",
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `audio_events` (
                    `prayer_name` TEXT NOT NULL,
                    `asset_id` TEXT,
                    `lead_minutes` INTEGER NOT NULL,
                    `loop` INTEGER NOT NULL,
                    `enabled` INTEGER NOT NULL,
                    `updated_at` INTEGER NOT NULL,
                    PRIMARY KEY(`prayer_name`),
                    FOREIGN KEY(`asset_id`) REFERENCES `media_assets`(`id`)
                        ON UPDATE NO ACTION ON DELETE RESTRICT
                )
                """.trimIndent(),
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_audio_events_asset_id` " +
                    "ON `audio_events` (`asset_id`)",
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `media_slides` (
                    `id` TEXT NOT NULL,
                    `title` TEXT NOT NULL,
                    `source_type` TEXT NOT NULL,
                    `url` TEXT,
                    `asset_id` TEXT,
                    `presentation` TEXT NOT NULL,
                    `duration_seconds` INTEGER NOT NULL,
                    `active_from` INTEGER,
                    `active_until` INTEGER,
                    `priority` INTEGER NOT NULL,
                    `enabled` INTEGER NOT NULL,
                    `created_at` INTEGER NOT NULL,
                    `updated_at` INTEGER NOT NULL,
                    PRIMARY KEY(`id`),
                    FOREIGN KEY(`asset_id`) REFERENCES `media_assets`(`id`)
                        ON UPDATE NO ACTION ON DELETE RESTRICT
                )
                """.trimIndent(),
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_media_slides_asset_id` " +
                    "ON `media_slides` (`asset_id`)",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS " +
                    "`index_media_slides_enabled_active_from_active_until` " +
                    "ON `media_slides` (`enabled`, `active_from`, `active_until`)",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_media_slides_priority` " +
                    "ON `media_slides` (`priority`)",
            )
        }
    }

    val MIGRATION_4_5: Migration = object : Migration(4, 5) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `audio_priority_events` (
                    `prayer_name` TEXT NOT NULL,
                    `asset_id` TEXT,
                    `lead_minutes` INTEGER NOT NULL,
                    `loop` INTEGER NOT NULL,
                    `enabled` INTEGER NOT NULL,
                    `updated_at` INTEGER NOT NULL,
                    PRIMARY KEY(`prayer_name`),
                    FOREIGN KEY(`asset_id`) REFERENCES `media_assets`(`id`)
                        ON UPDATE NO ACTION ON DELETE RESTRICT
                )
                """.trimIndent(),
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_audio_priority_events_asset_id` " +
                    "ON `audio_priority_events` (`asset_id`)",
            )
        }
    }


    val MIGRATION_5_6: Migration = object : Migration(5, 6) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `audio_markers` (
                    `marker_slot` TEXT NOT NULL,
                    `asset_id` TEXT,
                    `enabled` INTEGER NOT NULL,
                    `updated_at` INTEGER NOT NULL,
                    PRIMARY KEY(`marker_slot`),
                    FOREIGN KEY(`asset_id`) REFERENCES `media_assets`(`id`)
                        ON UPDATE NO ACTION ON DELETE RESTRICT
                )
                """.trimIndent(),
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_audio_markers_asset_id` " +
                    "ON `audio_markers` (`asset_id`)",
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `auxiliary_times` (
                    `id` TEXT NOT NULL,
                    `prayer_date` TEXT NOT NULL,
                    `time_name` TEXT NOT NULL,
                    `prayer_time` TEXT NOT NULL,
                    `source` TEXT NOT NULL,
                    `created_at` INTEGER NOT NULL,
                    `updated_at` INTEGER NOT NULL,
                    `updated_by` TEXT,
                    PRIMARY KEY(`id`)
                )
                """.trimIndent(),
            )
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS " +
                    "`index_auxiliary_times_prayer_date_time_name` " +
                    "ON `auxiliary_times` (`prayer_date`, `time_name`)",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_auxiliary_times_prayer_date` " +
                    "ON `auxiliary_times` (`prayer_date`)",
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `friday_config` (
                    `id` TEXT NOT NULL,
                    `enabled` INTEGER NOT NULL,
                    `audio_enabled` INTEGER NOT NULL,
                    `audio_asset_id` TEXT,
                    `audio_lead_minutes` INTEGER NOT NULL,
                    `audio_loop` INTEGER NOT NULL,
                    `khutbah_minutes` INTEGER NOT NULL,
                    `shalat_minutes` INTEGER NOT NULL,
                    `updated_at` INTEGER NOT NULL,
                    PRIMARY KEY(`id`),
                    FOREIGN KEY(`audio_asset_id`) REFERENCES `media_assets`(`id`)
                        ON UPDATE NO ACTION ON DELETE RESTRICT
                )
                """.trimIndent(),
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_friday_config_audio_asset_id` " +
                    "ON `friday_config` (`audio_asset_id`)",
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `friday_inspiration_flags` (
                    `inspiration_id` TEXT NOT NULL,
                    `created_at` INTEGER NOT NULL,
                    PRIMARY KEY(`inspiration_id`),
                    FOREIGN KEY(`inspiration_id`) REFERENCES `inspiration_items`(`id`)
                        ON UPDATE NO ACTION ON DELETE CASCADE
                )
                """.trimIndent(),
            )
        }
    }

    val MIGRATION_6_7: Migration = object : Migration(6, 7) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `ramadhan_config` (
                    `id` TEXT NOT NULL,
                    `enabled` INTEGER NOT NULL,
                    `first_night_date` TEXT,
                    `nights` INTEGER NOT NULL,
                    `imsak_offset_minutes` INTEGER NOT NULL,
                    `imsak_20_asset_id` TEXT,
                    `imsak_10_asset_id` TEXT,
                    `imsak_5_asset_id` TEXT,
                    `imsak_now_asset_id` TEXT,
                    `updated_at` INTEGER NOT NULL,
                    PRIMARY KEY(`id`),
                    FOREIGN KEY(`imsak_20_asset_id`) REFERENCES `media_assets`(`id`)
                        ON UPDATE NO ACTION ON DELETE RESTRICT,
                    FOREIGN KEY(`imsak_10_asset_id`) REFERENCES `media_assets`(`id`)
                        ON UPDATE NO ACTION ON DELETE RESTRICT,
                    FOREIGN KEY(`imsak_5_asset_id`) REFERENCES `media_assets`(`id`)
                        ON UPDATE NO ACTION ON DELETE RESTRICT,
                    FOREIGN KEY(`imsak_now_asset_id`) REFERENCES `media_assets`(`id`)
                        ON UPDATE NO ACTION ON DELETE RESTRICT
                )
                """.trimIndent(),
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_ramadhan_config_imsak_20_asset_id` " +
                    "ON `ramadhan_config` (`imsak_20_asset_id`)",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_ramadhan_config_imsak_10_asset_id` " +
                    "ON `ramadhan_config` (`imsak_10_asset_id`)",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_ramadhan_config_imsak_5_asset_id` " +
                    "ON `ramadhan_config` (`imsak_5_asset_id`)",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_ramadhan_config_imsak_now_asset_id` " +
                    "ON `ramadhan_config` (`imsak_now_asset_id`)",
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `ramadhan_officers` (
                    `id` TEXT NOT NULL,
                    `night_date` TEXT NOT NULL,
                    `role` TEXT NOT NULL,
                    `officer_id` TEXT NOT NULL,
                    PRIMARY KEY(`id`),
                    FOREIGN KEY(`officer_id`) REFERENCES `officers`(`id`)
                        ON UPDATE NO ACTION ON DELETE RESTRICT
                )
                """.trimIndent(),
            )
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS " +
                    "`index_ramadhan_officers_night_date_role` " +
                    "ON `ramadhan_officers` (`night_date`, `role`)",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_ramadhan_officers_night_date` " +
                    "ON `ramadhan_officers` (`night_date`)",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_ramadhan_officers_officer_id` " +
                    "ON `ramadhan_officers` (`officer_id`)",
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `ramadhan_inspiration_flags` (
                    `inspiration_id` TEXT NOT NULL,
                    `created_at` INTEGER NOT NULL,
                    PRIMARY KEY(`inspiration_id`),
                    FOREIGN KEY(`inspiration_id`) REFERENCES `inspiration_items`(`id`)
                        ON UPDATE NO ACTION ON DELETE CASCADE
                )
                """.trimIndent(),
            )
        }
    }

    val MIGRATION_7_8: Migration = object : Migration(7, 8) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `audio_playlist_tracks` (
                    `slot_key` TEXT NOT NULL,
                    `asset_id` TEXT NOT NULL,
                    `sort_order` INTEGER NOT NULL,
                    PRIMARY KEY(`slot_key`, `asset_id`),
                    FOREIGN KEY(`asset_id`) REFERENCES `media_assets`(`id`)
                        ON UPDATE NO ACTION ON DELETE RESTRICT
                )
                """.trimIndent(),
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_audio_playlist_tracks_asset_id` " +
                    "ON `audio_playlist_tracks` (`asset_id`)",
            )
            db.execSQL(
                """
                INSERT OR IGNORE INTO `audio_playlist_tracks` (`slot_key`, `asset_id`, `sort_order`)
                SELECT 'EVENT:' || `prayer_name`, `asset_id`, 0
                FROM `audio_events`
                WHERE `asset_id` IS NOT NULL
                  AND `asset_id` <> ''
                  AND EXISTS (SELECT 1 FROM `media_assets` WHERE `id` = `audio_events`.`asset_id`)
                """.trimIndent(),
            )
            db.execSQL(
                """
                INSERT OR IGNORE INTO `audio_playlist_tracks` (`slot_key`, `asset_id`, `sort_order`)
                SELECT 'PRIORITY:' || `prayer_name`, `asset_id`, 0
                FROM `audio_priority_events`
                WHERE `asset_id` IS NOT NULL
                  AND `asset_id` <> ''
                  AND EXISTS (
                      SELECT 1 FROM `media_assets`
                      WHERE `id` = `audio_priority_events`.`asset_id`
                  )
                """.trimIndent(),
            )
            db.execSQL(
                """
                INSERT OR IGNORE INTO `audio_playlist_tracks` (`slot_key`, `asset_id`, `sort_order`)
                SELECT 'FRIDAY:TARHIM', `audio_asset_id`, 0
                FROM `friday_config`
                WHERE `audio_asset_id` IS NOT NULL
                  AND `audio_asset_id` <> ''
                  AND EXISTS (
                      SELECT 1 FROM `media_assets`
                      WHERE `id` = `friday_config`.`audio_asset_id`
                  )
                """.trimIndent(),
            )
            db.execSQL(
                """
                INSERT OR IGNORE INTO `audio_playlist_tracks` (`slot_key`, `asset_id`, `sort_order`)
                SELECT 'FRIDAY:MAIN', `value`, 0
                FROM `app_settings`
                WHERE `key` = 'friday.main_audio.asset_id'
                  AND `value` IS NOT NULL
                  AND `value` <> ''
                  AND EXISTS (SELECT 1 FROM `media_assets` WHERE `id` = `app_settings`.`value`)
                """.trimIndent(),
            )
        }
    }

    val MIGRATION_8_9: Migration = object : Migration(8, 9) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `pengajian_events` (
                    `id` TEXT NOT NULL,
                    `title` TEXT NOT NULL,
                    `event_date` TEXT NOT NULL,
                    `start_time` TEXT NOT NULL,
                    `end_time` TEXT NOT NULL,
                    `focus_mode` INTEGER NOT NULL,
                    `is_enabled` INTEGER NOT NULL,
                    `image_version` INTEGER,
                    `created_at` INTEGER NOT NULL,
                    `updated_at` INTEGER NOT NULL,
                    PRIMARY KEY(`id`)
                )
                """.trimIndent(),
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_pengajian_events_event_date` " +
                    "ON `pengajian_events` (`event_date`)",
            )
        }
    }

    val ALL: Array<Migration> = arrayOf(
        MIGRATION_1_2,
        MIGRATION_2_3,
        MIGRATION_3_4,
        MIGRATION_4_5,
        MIGRATION_5_6,
        MIGRATION_6_7,
        MIGRATION_7_8,
        MIGRATION_8_9,
    )

    private fun migrateMosques(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `mosques_new` (
                `id` TEXT NOT NULL,
                `name` TEXT NOT NULL,
                `address` TEXT,
                `village` TEXT,
                `district` TEXT,
                `regency` TEXT,
                `province` TEXT,
                `latitude` REAL,
                `longitude` REAL,
                `timezone` TEXT NOT NULL,
                `logo_path` TEXT,
                `contact` TEXT,
                `hijri_offset_days` INTEGER NOT NULL,
                `created_at` INTEGER NOT NULL,
                `updated_at` INTEGER NOT NULL,
                PRIMARY KEY(`id`)
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            INSERT INTO `mosques_new`
                (`id`, `name`, `address`, `village`, `district`, `regency`, `province`,
                 `latitude`, `longitude`, `timezone`, `logo_path`, `contact`,
                 `hijri_offset_days`, `created_at`, `updated_at`)
            SELECT `id`, `name`, `address`, NULL, NULL, NULL, NULL,
                   `latitude`, `longitude`, `timezone`, NULL, `contact`,
                   0, `created_at`, `updated_at`
            FROM `mosques`
            """.trimIndent(),
        )
        db.execSQL("DROP TABLE `mosques`")
        db.execSQL("ALTER TABLE `mosques_new` RENAME TO `mosques`")
    }

    private fun migratePrayerSchedules(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `prayer_schedules_new` (
                `id` TEXT NOT NULL,
                `prayer_date` TEXT NOT NULL,
                `prayer_name` TEXT NOT NULL,
                `prayer_time` TEXT NOT NULL,
                `source` TEXT NOT NULL,
                `is_approved` INTEGER NOT NULL,
                `created_at` INTEGER NOT NULL,
                `updated_at` INTEGER NOT NULL,
                `updated_by` TEXT,
                PRIMARY KEY(`id`)
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            INSERT INTO `prayer_schedules_new`
                (`id`, `prayer_date`, `prayer_name`, `prayer_time`, `source`, `is_approved`,
                 `created_at`, `updated_at`, `updated_by`)
            SELECT `id`, `prayer_date`, `prayer_name`, `prayer_time`, `source`, `is_approved`,
                   `updated_at`, `updated_at`, NULL
            FROM `prayer_schedules`
            """.trimIndent(),
        )
        db.execSQL("DROP TABLE `prayer_schedules`")
        db.execSQL("ALTER TABLE `prayer_schedules_new` RENAME TO `prayer_schedules`")
        db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS " +
                "`index_prayer_schedules_prayer_date_prayer_name` " +
                "ON `prayer_schedules` (`prayer_date`, `prayer_name`)",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_prayer_schedules_prayer_date` " +
                "ON `prayer_schedules` (`prayer_date`)",
        )
    }

    private fun migrateAdmins(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `admins_new` (
                `id` TEXT NOT NULL,
                `username` TEXT NOT NULL,
                `password_hash` TEXT NOT NULL,
                `is_active` INTEGER NOT NULL,
                `created_at` INTEGER NOT NULL,
                `updated_at` INTEGER NOT NULL,
                `last_login_at` INTEGER,
                PRIMARY KEY(`id`)
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            INSERT INTO `admins_new`
                (`id`, `username`, `password_hash`, `is_active`, `created_at`,
                 `updated_at`, `last_login_at`)
            SELECT `id`, `username`, `password_hash`, `is_active`, `created_at`,
                   `created_at`, NULL
            FROM `admins`
            """.trimIndent(),
        )
        db.execSQL("DROP TABLE `admins`")
        db.execSQL("ALTER TABLE `admins_new` RENAME TO `admins`")
        db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_admins_username` ON `admins` (`username`)",
        )
    }

    private fun createOfficers(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `officers` (
                `id` TEXT NOT NULL,
                `name` TEXT NOT NULL,
                `category` TEXT NOT NULL,
                `phone` TEXT,
                `notes` TEXT,
                `is_active` INTEGER NOT NULL,
                `archived_at` INTEGER,
                `created_at` INTEGER NOT NULL,
                `updated_at` INTEGER NOT NULL,
                PRIMARY KEY(`id`)
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_officers_is_active` ON `officers` (`is_active`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_officers_category` ON `officers` (`category`)")
    }

    private fun createOfficerAssignments(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `officer_assignments` (
                `id` TEXT NOT NULL,
                `assignment_date` TEXT NOT NULL,
                `prayer_name` TEXT NOT NULL,
                `imam_id` TEXT,
                `muazin_id` TEXT,
                `notes` TEXT,
                `created_at` INTEGER NOT NULL,
                `updated_at` INTEGER NOT NULL,
                PRIMARY KEY(`id`),
                FOREIGN KEY(`imam_id`) REFERENCES `officers`(`id`)
                    ON UPDATE NO ACTION ON DELETE RESTRICT,
                FOREIGN KEY(`muazin_id`) REFERENCES `officers`(`id`)
                    ON UPDATE NO ACTION ON DELETE RESTRICT
            )
            """.trimIndent(),
        )
        db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS " +
                "`index_officer_assignments_assignment_date_prayer_name` " +
                "ON `officer_assignments` (`assignment_date`, `prayer_name`)",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_officer_assignments_assignment_date` " +
                "ON `officer_assignments` (`assignment_date`)",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_officer_assignments_imam_id` " +
                "ON `officer_assignments` (`imam_id`)",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_officer_assignments_muazin_id` " +
                "ON `officer_assignments` (`muazin_id`)",
        )
    }

    private fun createIqamah(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `iqamah_rules` (
                `prayer_name` TEXT NOT NULL,
                `interval_minutes` INTEGER NOT NULL,
                `updated_at` INTEGER NOT NULL,
                PRIMARY KEY(`prayer_name`)
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `iqamah_overrides` (
                `id` TEXT NOT NULL,
                `prayer_date` TEXT NOT NULL,
                `prayer_name` TEXT NOT NULL,
                `interval_minutes` INTEGER NOT NULL,
                `note` TEXT,
                `updated_at` INTEGER NOT NULL,
                PRIMARY KEY(`id`)
            )
            """.trimIndent(),
        )
        db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS " +
                "`index_iqamah_overrides_prayer_date_prayer_name` " +
                "ON `iqamah_overrides` (`prayer_date`, `prayer_name`)",
        )
    }

    private fun createFriday(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `friday_services` (
                `id` TEXT NOT NULL,
                `service_date` TEXT NOT NULL,
                `khutbah_topic` TEXT,
                `notes` TEXT,
                `created_at` INTEGER NOT NULL,
                `updated_at` INTEGER NOT NULL,
                PRIMARY KEY(`id`)
            )
            """.trimIndent(),
        )
        db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_friday_services_service_date` " +
                "ON `friday_services` (`service_date`)",
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `friday_assignments` (
                `id` TEXT NOT NULL,
                `friday_service_id` TEXT NOT NULL,
                `officer_id` TEXT NOT NULL,
                `role` TEXT NOT NULL,
                PRIMARY KEY(`id`),
                FOREIGN KEY(`friday_service_id`) REFERENCES `friday_services`(`id`)
                    ON UPDATE NO ACTION ON DELETE CASCADE,
                FOREIGN KEY(`officer_id`) REFERENCES `officers`(`id`)
                    ON UPDATE NO ACTION ON DELETE RESTRICT
            )
            """.trimIndent(),
        )
        db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS " +
                "`index_friday_assignments_friday_service_id_role` " +
                "ON `friday_assignments` (`friday_service_id`, `role`)",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_friday_assignments_officer_id` " +
                "ON `friday_assignments` (`officer_id`)",
        )
    }

    private fun createAnnouncements(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `announcements` (
                `id` TEXT NOT NULL,
                `title` TEXT NOT NULL,
                `content` TEXT NOT NULL,
                `priority` INTEGER NOT NULL,
                `start_at` INTEGER NOT NULL,
                `end_at` INTEGER,
                `is_active` INTEGER NOT NULL,
                `archived_at` INTEGER,
                `created_at` INTEGER NOT NULL,
                `updated_at` INTEGER NOT NULL,
                PRIMARY KEY(`id`)
            )
            """.trimIndent(),
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_announcements_is_active_start_at_end_at` " +
                "ON `announcements` (`is_active`, `start_at`, `end_at`)",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_announcements_priority` " +
                "ON `announcements` (`priority`)",
        )
    }

    private fun createDisplayConfigs(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `display_configs` (
                `slide_type` TEXT NOT NULL,
                `duration_seconds` INTEGER NOT NULL,
                `is_enabled` INTEGER NOT NULL,
                `display_order` INTEGER NOT NULL,
                `updated_at` INTEGER NOT NULL,
                PRIMARY KEY(`slide_type`)
            )
            """.trimIndent(),
        )
    }

    private fun createSessions(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `admin_sessions` (
                `token_hash` TEXT NOT NULL,
                `admin_id` TEXT NOT NULL,
                `created_at` INTEGER NOT NULL,
                `expires_at` INTEGER NOT NULL,
                `last_seen_at` INTEGER NOT NULL,
                `ip` TEXT,
                `user_agent` TEXT,
                PRIMARY KEY(`token_hash`),
                FOREIGN KEY(`admin_id`) REFERENCES `admins`(`id`)
                    ON UPDATE NO ACTION ON DELETE CASCADE
            )
            """.trimIndent(),
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_admin_sessions_admin_id` " +
                "ON `admin_sessions` (`admin_id`)",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_admin_sessions_expires_at` " +
                "ON `admin_sessions` (`expires_at`)",
        )
    }

    private fun createAuditLogs(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `audit_logs` (
                `id` TEXT NOT NULL,
                `admin_id` TEXT,
                `action` TEXT NOT NULL,
                `entity_type` TEXT NOT NULL,
                `entity_id` TEXT,
                `change_summary` TEXT,
                `ip` TEXT,
                `created_at` INTEGER NOT NULL,
                PRIMARY KEY(`id`),
                FOREIGN KEY(`admin_id`) REFERENCES `admins`(`id`)
                    ON UPDATE NO ACTION ON DELETE SET NULL
            )
            """.trimIndent(),
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_audit_logs_created_at` " +
                "ON `audit_logs` (`created_at`)",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_audit_logs_entity_type_entity_id` " +
                "ON `audit_logs` (`entity_type`, `entity_id`)",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_audit_logs_admin_id` " +
                "ON `audit_logs` (`admin_id`)",
        )
    }

    private fun createSync(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `sync_metadata` (
                `provider` TEXT NOT NULL,
                `last_attempt_at` INTEGER,
                `last_success_at` INTEGER,
                `last_imported_date` TEXT,
                `status` TEXT NOT NULL,
                `error_message` TEXT,
                `provider_version` TEXT,
                `updated_at` INTEGER NOT NULL,
                PRIMARY KEY(`provider`)
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `sync_candidates` (
                `id` TEXT NOT NULL,
                `prayer_date` TEXT NOT NULL,
                `prayer_name` TEXT NOT NULL,
                `old_time` TEXT,
                `new_time` TEXT NOT NULL,
                `provider` TEXT NOT NULL,
                `status` TEXT NOT NULL,
                `fetched_at` INTEGER NOT NULL,
                `applied_at` INTEGER,
                PRIMARY KEY(`id`)
            )
            """.trimIndent(),
        )
        db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS " +
                "`index_sync_candidates_prayer_date_prayer_name_provider_fetched_at` " +
                "ON `sync_candidates` (`prayer_date`, `prayer_name`, `provider`, `fetched_at`)",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_sync_candidates_status` " +
                "ON `sync_candidates` (`status`)",
        )
    }
}
