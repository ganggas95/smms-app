package com.alhikmah.smms.data.db

import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MigrationTest {
    @get:Rule
    val helper: MigrationTestHelper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        AppDatabase::class.java,
    )

    @Test
    fun migrate1To5_preservesExistingRowsAndAddsSyncTables() {
        helper.createDatabase(TEST_DB_1, 1).apply {
            execSQL(
                "INSERT INTO mosques " +
                    "(id, name, address, latitude, longitude, timezone, contact, created_at, updated_at) " +
                    "VALUES ('default', 'Masjid Lama', 'Jl. Lama', -5.1, 119.4, " +
                    "'Asia/Makassar', '0812', 100, 200)",
            )
            execSQL(
                "INSERT INTO prayer_schedules " +
                    "(id, prayer_date, prayer_name, prayer_time, source, is_approved, updated_at) " +
                    "VALUES ('p1', '2026-12-05', 'SUBUH', '04:45', 'MANUAL', 1, 300)",
            )
            execSQL(
                "INSERT INTO admins (id, username, password_hash, is_active, created_at) " +
                    "VALUES ('a1', 'admin', 'hash', 1, 400)",
            )
            close()
        }

        val migrated = helper.runMigrationsAndValidate(
            TEST_DB_1,
            6,
            true,
            DatabaseMigrations.MIGRATION_1_2,
            DatabaseMigrations.MIGRATION_2_3,
            DatabaseMigrations.MIGRATION_3_4,
            DatabaseMigrations.MIGRATION_4_5,
            DatabaseMigrations.MIGRATION_5_6,
        )

        migrated.query("SELECT name, village, hijri_offset_days, created_at FROM mosques").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("Masjid Lama", cursor.getString(0))
            assertNull(cursor.getString(1))
            assertEquals(0, cursor.getInt(2))
            assertEquals(100L, cursor.getLong(3))
        }

        migrated.query(
            "SELECT prayer_time, created_at, updated_by FROM prayer_schedules WHERE id = 'p1'",
        ).use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("04:45", cursor.getString(0))
            assertEquals(300L, cursor.getLong(1))
            assertNull(cursor.getString(2))
        }

        migrated.query("SELECT updated_at, last_login_at FROM admins WHERE id = 'a1'").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(400L, cursor.getLong(0))
            assertNull(cursor.getString(1))
        }

        migrated.query(
            "SELECT COUNT(*) FROM sqlite_master WHERE type = 'table' AND name IN " +
                "('officers', 'officer_assignments', 'iqamah_rules', 'iqamah_overrides', " +
                "'friday_services', 'friday_assignments', 'announcements', 'display_configs', " +
                "'admin_sessions', 'audit_logs', 'sync_metadata', 'sync_candidates', " +
                "'sync_month_cache', 'inspiration_items', 'media_assets', 'audio_events', " +
                "'audio_priority_events', 'media_slides', 'audio_markers', 'auxiliary_times', " +
                "'friday_config', 'friday_inspiration_flags')",
        ).use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(22, cursor.getInt(0))
        }

        migrated.close()
    }

    @Test
    fun migrate2To5_addsOldSourceAndCacheTable() {
        helper.createDatabase(TEST_DB_2, 2).apply {
            execSQL(
                "INSERT INTO sync_candidates " +
                    "(id, prayer_date, prayer_name, old_time, new_time, provider, status, " +
                    "fetched_at, applied_at) " +
                    "VALUES ('c1', '2026-12-05', 'SUBUH', '04:40', '04:45', 'equran', " +
                    "'PENDING', 500, NULL)",
            )
            close()
        }

        val migrated = helper.runMigrationsAndValidate(
            TEST_DB_2,
            6,
            true,
            DatabaseMigrations.MIGRATION_2_3,
            DatabaseMigrations.MIGRATION_3_4,
            DatabaseMigrations.MIGRATION_4_5,
            DatabaseMigrations.MIGRATION_5_6,
        )

        migrated.query("SELECT old_time, old_source, new_time FROM sync_candidates WHERE id = 'c1'")
            .use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("04:40", cursor.getString(0))
                assertNull(cursor.getString(1))
                assertEquals("04:45", cursor.getString(2))
            }
        migrated.query("SELECT COUNT(*) FROM sync_month_cache").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(0, cursor.getInt(0))
        }

        migrated.query("SELECT COUNT(*) FROM inspiration_items").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(0, cursor.getInt(0))
        }
        migrated.query("SELECT COUNT(*) FROM media_slides").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(0, cursor.getInt(0))
        }

        migrated.close()
    }

    @Test
    fun migrate3To5_addsContentTables() {
        helper.createDatabase(TEST_DB_3, 3).apply { close() }

        val migrated = helper.runMigrationsAndValidate(
            TEST_DB_3,
            6,
            true,
            DatabaseMigrations.MIGRATION_3_4,
            DatabaseMigrations.MIGRATION_4_5,
            DatabaseMigrations.MIGRATION_5_6,
        )

        migrated.query(
            "SELECT COUNT(*) FROM sqlite_master WHERE type = 'table' AND name IN " +
                "('inspiration_items', 'media_assets', 'audio_events', 'media_slides', " +
                "'audio_priority_events')",
        ).use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(5, cursor.getInt(0))
        }
        migrated.close()
    }

    @Test
    fun migrate4To5_addsPriorityAudioTable() {
        helper.createDatabase(TEST_DB_4, 4).apply { close() }

        val migrated = helper.runMigrationsAndValidate(
            TEST_DB_4,
            6,
            true,
            DatabaseMigrations.MIGRATION_4_5,
            DatabaseMigrations.MIGRATION_5_6,
        )

        migrated.query(
            "SELECT COUNT(*) FROM sqlite_master WHERE type = 'table' " +
                "AND name = 'audio_priority_events'",
        ).use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(1, cursor.getInt(0))
        }
        migrated.close()
    }

    @Test
    fun migrate5To6_addsMarkerAuxiliaryAndFridayTables() {
        helper.createDatabase(TEST_DB_5, 5).apply { close() }

        val migrated = helper.runMigrationsAndValidate(
            TEST_DB_5,
            6,
            true,
            DatabaseMigrations.MIGRATION_5_6,
        )

        migrated.query(
            "SELECT COUNT(*) FROM sqlite_master WHERE type = 'table' AND name IN " +
                "('audio_markers', 'auxiliary_times', 'friday_config', " +
                "'friday_inspiration_flags')",
        ).use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(4, cursor.getInt(0))
        }
        migrated.close()
    }

    @Test
    fun migrate6To7_createsRamadhanTables() {
        helper.createDatabase(TEST_DB_6, 6).apply { close() }

        val migrated = helper.runMigrationsAndValidate(
            TEST_DB_6,
            7,
            true,
            DatabaseMigrations.MIGRATION_6_7,
        )

        migrated.execSQL(
            "INSERT INTO ramadhan_config " +
                "(id, enabled, first_night_date, nights, imsak_offset_minutes, " +
                "imsak_20_asset_id, imsak_10_asset_id, imsak_5_asset_id, " +
                "imsak_now_asset_id, updated_at) " +
                "VALUES ('default', 1, '2027-02-17', 30, 10, NULL, NULL, NULL, NULL, 1)",
        )
        migrated.query(
            "SELECT first_night_date, nights FROM ramadhan_config WHERE id = 'default'",
        ).use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("2027-02-17", cursor.getString(0))
            assertEquals(30, cursor.getInt(1))
        }

        migrated.query(
            "SELECT COUNT(*) FROM sqlite_master WHERE type = 'table' AND name IN " +
                "('ramadhan_config', 'ramadhan_officers', 'ramadhan_inspiration_flags')",
        ).use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(3, cursor.getInt(0))
        }

        migrated.close()
    }


    @Test
    fun migrate7To8_createsAudioPlaylistsAndBackfillsLegacyAssets() {
        helper.createDatabase(TEST_DB_7, 7).apply {
            execSQL(
                "INSERT INTO media_assets " +
                    "(id, kind, category, title, source_type, url, file_path, mime_type, " +
                    "size_bytes, duration_ms, created_at, updated_at) " +
                    "VALUES ('asset-a', 'AUDIO', 'TARHIM', 'Tarhim', 'URL', " +
                    "'https://example.com/a.mp3', NULL, 'audio/mpeg', 10, 60000, 1, 1)",
            )
            execSQL(
                "INSERT INTO audio_events " +
                    "(prayer_name, asset_id, lead_minutes, loop, enabled, updated_at) " +
                    "VALUES ('SUBUH', 'asset-a', 15, 0, 1, 1)",
            )
            execSQL(
                "INSERT INTO audio_priority_events " +
                    "(prayer_name, asset_id, lead_minutes, loop, enabled, updated_at) " +
                    "VALUES ('SUBUH', 'asset-a', 15, 1, 1, 1)",
            )
            execSQL(
                "INSERT INTO friday_config " +
                    "(id, enabled, audio_enabled, audio_asset_id, audio_lead_minutes, " +
                    "audio_loop, khutbah_minutes, shalat_minutes, updated_at) " +
                    "VALUES ('default', 1, 1, 'asset-a', 15, 1, 20, 10, 1)",
            )
            execSQL(
                "INSERT INTO app_settings (key, value, updated_at) " +
                    "VALUES ('friday.main_audio.asset_id', 'asset-a', 1)",
            )
            close()
        }

        val migrated = helper.runMigrationsAndValidate(
            TEST_DB_7,
            8,
            true,
            DatabaseMigrations.MIGRATION_7_8,
        )

        migrated.query(
            "SELECT slot_key, asset_id FROM audio_playlist_tracks ORDER BY slot_key",
        ).use { cursor ->
            val rows = mutableListOf<Pair<String, String>>()
            while (cursor.moveToNext()) {
                rows += cursor.getString(0) to cursor.getString(1)
            }
            assertEquals(
                listOf(
                    "EVENT:SUBUH" to "asset-a",
                    "FRIDAY:MAIN" to "asset-a",
                    "FRIDAY:TARHIM" to "asset-a",
                    "PRIORITY:SUBUH" to "asset-a",
                ),
                rows,
            )
        }

        migrated.close()
    }

    @Test
    fun migrate8To9_createsPengajianEventsTable() {
        helper.createDatabase(TEST_DB_8, 8).apply { close() }

        val migrated = helper.runMigrationsAndValidate(
            TEST_DB_8,
            9,
            true,
            DatabaseMigrations.MIGRATION_8_9,
        )

        migrated.execSQL(
            "INSERT INTO pengajian_events " +
                "(id, title, event_date, start_time, end_time, focus_mode, is_enabled, " +
                "image_version, created_at, updated_at) " +
                "VALUES ('p1', 'Maulid Nabi', '2027-01-15', '19:00', '21:00', 1, 1, NULL, 1, 1)",
        )
        migrated.query(
            "SELECT title, focus_mode, image_version FROM pengajian_events WHERE id = 'p1'",
        ).use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("Maulid Nabi", cursor.getString(0))
            assertEquals(1, cursor.getInt(1))
            assertTrue(cursor.isNull(2))
        }
        migrated.query(
            "SELECT name FROM sqlite_master WHERE type = 'index' " +
                "AND name = 'index_pengajian_events_event_date'",
        ).use { cursor ->
            assertTrue(cursor.moveToFirst())
        }

        migrated.close()
    }

    private companion object {
        const val TEST_DB_8 = "smms-migration-8-9-test.db"
        const val TEST_DB_7 = "smms-migration-7-8-test.db"
        const val TEST_DB_6 = "smms-migration-6-7-test.db"
        const val TEST_DB_5 = "smms-migration-5-6-test.db"
        const val TEST_DB_4 = "smms-migration-4-5-test.db"
        const val TEST_DB_3 = "smms-migration-3-4-test.db"
        const val TEST_DB_1 = "smms-migration-1-3-test.db"
        const val TEST_DB_2 = "smms-migration-2-3-test.db"
    }
}
