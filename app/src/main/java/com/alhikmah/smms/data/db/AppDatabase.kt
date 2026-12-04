package com.alhikmah.smms.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import com.alhikmah.smms.data.db.dao.AdminDao
import com.alhikmah.smms.data.db.dao.AppSettingDao
import com.alhikmah.smms.data.db.dao.MosqueDao
import com.alhikmah.smms.data.db.dao.PrayerScheduleDao
import com.alhikmah.smms.data.db.entity.AdminEntity
import com.alhikmah.smms.data.db.entity.AppSettingEntity
import com.alhikmah.smms.data.db.entity.MosqueEntity
import com.alhikmah.smms.data.db.entity.PrayerScheduleEntity

@Database(
    entities = [
        MosqueEntity::class,
        PrayerScheduleEntity::class,
        AdminEntity::class,
        AppSettingEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun mosqueDao(): MosqueDao
    abstract fun prayerScheduleDao(): PrayerScheduleDao
    abstract fun adminDao(): AdminDao
    abstract fun appSettingDao(): AppSettingDao

    companion object {
        const val NAME = "smms.db"

        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, NAME)
                .setJournalMode(JournalMode.WRITE_AHEAD_LOGGING)
                .addCallback(
                    object : Callback() {
                        override fun onOpen(db: SupportSQLiteDatabase) {
                            super.onOpen(db)
                            db.execSQL("PRAGMA foreign_keys = ON")
                        }
                    },
                )
                .build()
    }
}
