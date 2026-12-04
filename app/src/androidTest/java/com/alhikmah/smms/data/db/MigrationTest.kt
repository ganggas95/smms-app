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
    fun migrate1To2_preservesExistingRowsAndAddsNewTables() {
        helper.createDatabase(TEST_DB, 1).apply {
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
            TEST_DB,
            2,
            true,
            DatabaseMigrations.MIGRATION_1_2,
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
                "'admin_sessions', 'audit_logs', 'sync_metadata', 'sync_candidates')",
        ).use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(12, cursor.getInt(0))
        }

        migrated.close()
    }

    private companion object {
        const val TEST_DB = "smms-migration-test.db"
    }
}
