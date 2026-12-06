package com.alhikmah.smms.data.backup

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.alhikmah.smms.data.db.AppDatabase
import com.alhikmah.smms.data.db.DatabaseGate
import com.alhikmah.smms.data.db.entity.AppSettingEntity
import com.alhikmah.smms.data.db.entity.AudioMarkerEntity
import com.alhikmah.smms.data.db.entity.AuxiliaryTimeEntity
import com.alhikmah.smms.data.db.entity.FridayConfigEntity
import com.alhikmah.smms.data.db.entity.FridayInspirationFlagEntity
import com.alhikmah.smms.data.db.entity.InspirationEntity
import com.alhikmah.smms.data.db.entity.PrayerScheduleEntity
import com.alhikmah.smms.data.repository.AuditWriter
import com.alhikmah.smms.domain.Outcome
import com.alhikmah.smms.domain.backup.BackupInfo
import com.alhikmah.smms.domain.backup.RestoreResult
import com.alhikmah.smms.platform.AppClock
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BackupServiceImplTest {
    private lateinit var context: Context
    private lateinit var database: AppDatabase
    private lateinit var databaseName: String
    private lateinit var filesDir: File
    private lateinit var cacheDir: File
    private lateinit var service: BackupServiceImpl
    private val clock = object : AppClock {
        override fun now(): Instant = Instant.ofEpochMilli(1_800_000_000_000L)
        override fun zone(): ZoneId = ZoneId.of("Asia/Makassar")
    }

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        databaseName = "backup-test-${UUID.randomUUID()}.db"
        context.deleteDatabase(databaseName)
        database = Room.databaseBuilder(context, AppDatabase::class.java, databaseName).build()
        database.openHelper.writableDatabase
        filesDir = File(context.cacheDir, "backup-files-${UUID.randomUUID()}")
        cacheDir = File(context.cacheDir, "backup-cache-${UUID.randomUUID()}")
        filesDir.mkdirs()
        cacheDir.mkdirs()
        service = BackupServiceImpl(
            database = database,
            filesDir = filesDir,
            cacheDir = cacheDir,
            clock = clock,
            audit = AuditWriter(database.auditLogDao(), clock),
            databaseGate = DatabaseGate(),
            appVersion = "test",
        )
    }

    @After
    fun tearDown() {
        database.close()
        context.deleteDatabase(databaseName)
        filesDir.deleteRecursively()
        cacheDir.deleteRecursively()
    }

    @Test
    fun backupAndRestoreRoundTripsDatabaseAndDisplayFile() = runBlocking {
        database.appSettingDao().put(AppSettingEntity("test.key", "before", 1L))
        database.prayerScheduleDao().upsert(
            PrayerScheduleEntity(
                id = "p1",
                prayerDate = "2026-12-05",
                prayerName = "SUBUH",
                prayerTime = "04:45",
                createdAt = 1L,
                updatedAt = 1L,
            ),
        )
        val display = File(filesDir, "display").apply { mkdirs() }
        File(display, "background-1.jpg").writeBytes(byteArrayOf(1, 2, 3))
        val logo = File(filesDir, "logo").apply { mkdirs() }
        File(logo, "logo-1.png").writeBytes(byteArrayOf(8, 9))
        val media = File(filesDir, "media/audio").apply { mkdirs() }
        File(media, "tarhim.mp3").writeBytes(byteArrayOf(4, 5, 6, 7))

        val created = service.create(passphrase = null)
        assertIs<Outcome.Success<BackupInfo>>(created)
        val backup = created.value
        assertTrue(backup.sizeBytes > 0)
        assertEquals(false, backup.encrypted)
        val backupBytes = service.file(backup.name)!!.readBytes()

        database.appSettingDao().put(AppSettingEntity("test.key", "after", 2L))
        database.prayerScheduleDao().upsert(
            PrayerScheduleEntity(
                id = "p1",
                prayerDate = "2026-12-05",
                prayerName = "SUBUH",
                prayerTime = "05:00",
                createdAt = 1L,
                updatedAt = 2L,
            ),
        )
        File(display, "background-1.jpg").delete()
        File(logo, "logo-1.png").delete()
        File(media, "tarhim.mp3").delete()

        val restored = service.restore(backupBytes, passphrase = null)
        assertIs<Outcome.Success<RestoreResult>>(restored)
        assertEquals("before", database.appSettingDao().get("test.key"))
        assertEquals("04:45", database.prayerScheduleDao().find("2026-12-05", "SUBUH")?.prayerTime)
        assertTrue(File(display, "background-1.jpg").isFile)
        assertTrue(File(logo, "logo-1.png").isFile)
        assertTrue(File(filesDir, "media/audio/tarhim.mp3").isFile)
        assertEquals(3, restored.value.filesRestored)
    }

    @Test
    fun backupIncludesMarkersAuxiliaryFridayAndFlags() = runBlocking {
        database.audioMarkerDao().upsertAll(
            listOf(
                AudioMarkerEntity(
                    markerSlot = "AZAN_SUBUH",
                    enabled = true,
                    updatedAt = 1L,
                ),
            ),
        )
        database.auxiliaryTimeDao().upsert(
            AuxiliaryTimeEntity(
                id = "aux-1",
                prayerDate = "2026-12-04",
                timeName = "IMSAK",
                prayerTime = "04:08",
                updatedAt = 1L,
            ),
        )
        database.fridayDao().upsertConfig(
            FridayConfigEntity(
                id = "default",
                enabled = true,
                khutbahMinutes = 25,
                updatedAt = 1L,
            ),
        )
        database.inspirationDao().upsert(
            InspirationEntity(
                id = "i1",
                category = "QUOTE",
                text = "Jumat berkah",
                updatedAt = 1L,
            ),
        )
        database.fridayInspirationFlagDao().upsert(
            FridayInspirationFlagEntity(inspirationId = "i1", createdAt = 1L),
        )

        val created = assertIs<Outcome.Success<BackupInfo>>(service.create(passphrase = null))
        val bytes = service.file(created.value.name)!!.readBytes()

        database.audioMarkerDao().upsertAll(
            listOf(AudioMarkerEntity(markerSlot = "AZAN_SUBUH", enabled = false, updatedAt = 2L)),
        )
        database.auxiliaryTimeDao().delete("aux-1")
        database.fridayDao().upsertConfig(FridayConfigEntity(id = "default", khutbahMinutes = 5))
        database.fridayInspirationFlagDao().delete("i1")

        assertIs<Outcome.Success<RestoreResult>>(service.restore(bytes, passphrase = null))
        assertTrue(database.audioMarkerDao().getAll().first { it.markerSlot == "AZAN_SUBUH" }.enabled)
        assertEquals("04:08", database.auxiliaryTimeDao().find("2026-12-04", "IMSAK")?.prayerTime)
        assertEquals(25, database.fridayDao().getConfig()?.khutbahMinutes)
        assertNotNull(database.fridayInspirationFlagDao().getById("i1"))
        Unit
    }

    @Test
    fun encryptedBackupRequiresCorrectPassphrase() = runBlocking {
        database.appSettingDao().put(AppSettingEntity("test.key", "encrypted", 1L))
        val created = service.create(passphrase = "rahasia-ku")
        assertIs<Outcome.Success<BackupInfo>>(created)
        assertTrue(created.value.encrypted)
        val bytes = service.file(created.value.name)!!.readBytes()
        assertTrue(BackupCrypto.isEncrypted(bytes))

        val wrong = service.restore(bytes, passphrase = "salah")
        assertIs<Outcome.Failure>(wrong)

        val restored = service.restore(bytes, passphrase = "rahasia-ku")
        assertIs<Outcome.Success<RestoreResult>>(restored)
        assertEquals("encrypted", database.appSettingDao().get("test.key"))
    }

    @Test
    fun invalidArchiveIsRejectedWithoutChangingData() = runBlocking {
        database.appSettingDao().put(AppSettingEntity("test.key", "safe", 1L))

        val result = service.restore("not-a-backup".toByteArray(), passphrase = null)
        assertIs<Outcome.Failure>(result)
        assertEquals("safe", database.appSettingDao().get("test.key"))
    }

    @Test
    fun backupListReportsEncryptedFlag() = runBlocking {
        val created = service.create(passphrase = "secret")
        assertIs<Outcome.Success<BackupInfo>>(created)
        val list = service.list()
        assertEquals(1, list.size)
        assertTrue(list.single().encrypted)
        assertNotNull(service.file(created.value.name))
        Unit
    }
}
