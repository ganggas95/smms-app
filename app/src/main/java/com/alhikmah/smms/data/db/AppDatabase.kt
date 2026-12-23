package com.alhikmah.smms.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import com.alhikmah.smms.data.db.dao.AdminDao
import com.alhikmah.smms.data.db.dao.AnnouncementDao
import com.alhikmah.smms.data.db.dao.AudioEventDao
import com.alhikmah.smms.data.db.dao.AudioMarkerDao
import com.alhikmah.smms.data.db.dao.AudioPlaylistTrackDao
import com.alhikmah.smms.data.db.dao.AudioPriorityEventDao
import com.alhikmah.smms.data.db.dao.AuxiliaryTimeDao
import com.alhikmah.smms.data.db.dao.AppSettingDao
import com.alhikmah.smms.data.db.dao.AssignmentDao
import com.alhikmah.smms.data.db.dao.AuditLogDao
import com.alhikmah.smms.data.db.dao.DisplayConfigDao
import com.alhikmah.smms.data.db.dao.FridayDao
import com.alhikmah.smms.data.db.dao.FridayInspirationFlagDao
import com.alhikmah.smms.data.db.dao.IqamahDao
import com.alhikmah.smms.data.db.dao.InspirationDao
import com.alhikmah.smms.data.db.dao.MediaAssetDao
import com.alhikmah.smms.data.db.dao.MediaSlideDao
import com.alhikmah.smms.data.db.dao.MosqueDao
import com.alhikmah.smms.data.db.dao.OfficerDao
import com.alhikmah.smms.data.db.dao.PrayerScheduleDao
import com.alhikmah.smms.data.db.dao.PengajianDao
import com.alhikmah.smms.data.db.dao.RamadhanDao
import com.alhikmah.smms.data.db.dao.RamadhanInspirationFlagDao
import com.alhikmah.smms.data.db.dao.SessionDao
import com.alhikmah.smms.data.db.dao.SyncDao
import com.alhikmah.smms.data.db.entity.AdminEntity
import com.alhikmah.smms.data.db.entity.AdminSessionEntity
import com.alhikmah.smms.data.db.entity.AnnouncementEntity
import com.alhikmah.smms.data.db.entity.AudioEventEntity
import com.alhikmah.smms.data.db.entity.AudioMarkerEntity
import com.alhikmah.smms.data.db.entity.AudioPlaylistTrackEntity
import com.alhikmah.smms.data.db.entity.AudioPriorityEventEntity
import com.alhikmah.smms.data.db.entity.AuxiliaryTimeEntity
import com.alhikmah.smms.data.db.entity.AppSettingEntity
import com.alhikmah.smms.data.db.entity.AuditLogEntity
import com.alhikmah.smms.data.db.entity.DisplayConfigEntity
import com.alhikmah.smms.data.db.entity.FridayAssignmentEntity
import com.alhikmah.smms.data.db.entity.FridayConfigEntity
import com.alhikmah.smms.data.db.entity.FridayInspirationFlagEntity
import com.alhikmah.smms.data.db.entity.FridayServiceEntity
import com.alhikmah.smms.data.db.entity.IqamahOverrideEntity
import com.alhikmah.smms.data.db.entity.InspirationEntity
import com.alhikmah.smms.data.db.entity.MediaAssetEntity
import com.alhikmah.smms.data.db.entity.MediaSlideEntity
import com.alhikmah.smms.data.db.entity.IqamahRuleEntity
import com.alhikmah.smms.data.db.entity.MosqueEntity
import com.alhikmah.smms.data.db.entity.OfficerAssignmentEntity
import com.alhikmah.smms.data.db.entity.OfficerEntity
import com.alhikmah.smms.data.db.entity.PengajianEventEntity
import com.alhikmah.smms.data.db.entity.PrayerScheduleEntity
import com.alhikmah.smms.data.db.entity.RamadhanConfigEntity
import com.alhikmah.smms.data.db.entity.RamadhanInspirationFlagEntity
import com.alhikmah.smms.data.db.entity.RamadhanOfficerEntity
import com.alhikmah.smms.data.db.entity.SyncCandidateEntity
import com.alhikmah.smms.data.db.entity.SyncMetadataEntity
import com.alhikmah.smms.data.db.entity.SyncMonthCacheEntity

@Database(
    entities = [
        MosqueEntity::class,
        PrayerScheduleEntity::class,
        OfficerEntity::class,
        OfficerAssignmentEntity::class,
        IqamahRuleEntity::class,
        IqamahOverrideEntity::class,
        FridayServiceEntity::class,
        FridayAssignmentEntity::class,
        AnnouncementEntity::class,
        DisplayConfigEntity::class,
        AdminEntity::class,
        AdminSessionEntity::class,
        AppSettingEntity::class,
        AuditLogEntity::class,
        SyncMetadataEntity::class,
        SyncCandidateEntity::class,
        SyncMonthCacheEntity::class,
        InspirationEntity::class,
        MediaAssetEntity::class,
        AudioEventEntity::class,
        AudioPriorityEventEntity::class,
        AudioPlaylistTrackEntity::class,
        AudioMarkerEntity::class,
        AuxiliaryTimeEntity::class,
        FridayConfigEntity::class,
        FridayInspirationFlagEntity::class,
        MediaSlideEntity::class,
        RamadhanConfigEntity::class,
        RamadhanOfficerEntity::class,
        RamadhanInspirationFlagEntity::class,
        PengajianEventEntity::class,
    ],
    version = 9,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun mosqueDao(): MosqueDao
    abstract fun prayerScheduleDao(): PrayerScheduleDao
    abstract fun iqamahDao(): IqamahDao
    abstract fun officerDao(): OfficerDao
    abstract fun assignmentDao(): AssignmentDao
    abstract fun fridayDao(): FridayDao
    abstract fun announcementDao(): AnnouncementDao
    abstract fun displayConfigDao(): DisplayConfigDao
    abstract fun adminDao(): AdminDao
    abstract fun sessionDao(): SessionDao
    abstract fun appSettingDao(): AppSettingDao
    abstract fun auditLogDao(): AuditLogDao
    abstract fun syncDao(): SyncDao
    abstract fun inspirationDao(): InspirationDao
    abstract fun mediaAssetDao(): MediaAssetDao
    abstract fun audioEventDao(): AudioEventDao
    abstract fun audioPriorityEventDao(): AudioPriorityEventDao
    abstract fun audioPlaylistTrackDao(): AudioPlaylistTrackDao
    abstract fun audioMarkerDao(): AudioMarkerDao
    abstract fun auxiliaryTimeDao(): AuxiliaryTimeDao
    abstract fun fridayInspirationFlagDao(): FridayInspirationFlagDao
    abstract fun mediaSlideDao(): MediaSlideDao
    abstract fun ramadhanDao(): RamadhanDao
    abstract fun ramadhanInspirationFlagDao(): RamadhanInspirationFlagDao
    abstract fun pengajianDao(): PengajianDao

    companion object {
        const val NAME = "smms.db"

        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, NAME)
                .setJournalMode(JournalMode.WRITE_AHEAD_LOGGING)
                .addMigrations(*DatabaseMigrations.ALL)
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
