package com.alhikmah.smms.data.repository

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.alhikmah.smms.data.db.AppDatabase
import com.alhikmah.smms.domain.Outcome
import com.alhikmah.smms.domain.model.DisplayResolution
import com.alhikmah.smms.domain.model.PengajianEvent
import com.alhikmah.smms.platform.AppClock
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PengajianRepositoryTest {
    private lateinit var database: AppDatabase
    private lateinit var directory: File
    private lateinit var repository: RoomPengajianRepository

    private val clock = object : AppClock {
        override fun now(): Instant = Instant.ofEpochMilli(1_800_000_000_000L)
        override fun zone(): ZoneId = ZoneId.of("Asia/Makassar")
    }

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        directory = File(context.cacheDir, "pengajian-test-${UUID.randomUUID()}")
        repository = RoomPengajianRepository(
            database = database,
            directory = directory,
            clock = clock,
            audit = AuditWriter(database.auditLogDao(), clock),
        )
    }

    @After
    fun tearDown() {
        database.close()
        directory.deleteRecursively()
    }

    @Test
    fun createUpdateDeleteLifecycle() = runBlocking {
        val created = repository.create(event())
        assertIs<Outcome.Success<PengajianEvent>>(created)
        val id = created.value.id
        assertEquals("Maulid Nabi 1448 H", repository.get(id)?.title)
        assertEquals(1, repository.observeAll().first().size)

        val invalid = repository.update(event(id = id, start = "20:00", end = "19:00"))
        assertIs<Outcome.Failure>(invalid)

        val updated = repository.update(event(id = id, title = "Isra' Mi'raj", focus = false))
        assertIs<Outcome.Success<PengajianEvent>>(updated)
        val stored = repository.get(id)
        assertEquals("Isra' Mi'raj", stored?.title)
        assertTrue(stored?.focusMode == false)

        val deleted = repository.delete(id)
        assertIs<Outcome.Success<Unit>>(deleted)
        assertNull(repository.get(id))
        assertEquals(0, repository.observeAll().first().size)

        val actions = database.auditLogDao().getPage(20, 0).map { it.action }
        assertTrue(actions.contains("PENGAJIAN_CREATE"))
        assertTrue(actions.contains("PENGAJIAN_DELETE"))
    }

    @Test
    fun missingEventIsNotFound() = runBlocking {
        assertIs<Outcome.Failure>(repository.update(event(id = "hilang")))
        assertIs<Outcome.Failure>(repository.delete("hilang"))
        assertIs<Outcome.Failure>(repository.saveImage("hilang", jpegBytes(1920, 1080), tv1080()))
    }

    @Test
    fun bannerUploadKeepsTheUploadedResolutionAndBumpsTheVersion() = runBlocking {
        val created = repository.create(event())
        assertIs<Outcome.Success<PengajianEvent>>(created)
        val id = created.value.id

        // 720p stays 720p on a 1080p TV: the banner is never upscaled.
        val first = repository.saveImage(id, jpegBytes(1280, 720), tv1080())
        assertIs<Outcome.Success<PengajianEvent>>(first)
        val stored = repository.get(id)
        assertTrue(stored?.hasImage == true)
        assertTrue(File(stored!!.imagePath!!).isFile)
        assertEquals(1L, stored.imageVersion)

        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(stored.imagePath, options)
        assertEquals(1280, options.outWidth)
        assertEquals(720, options.outHeight)

        val second = repository.saveImage(id, jpegBytes(1280, 720), tv1080())
        assertIs<Outcome.Success<PengajianEvent>>(second)
        assertEquals(2L, repository.get(id)?.imageVersion)
        assertEquals(1, directory.listFiles()?.size)
    }

    @Test
    fun bannerLargerThanTheTvIsDownscaledToTheTvResolution() = runBlocking {
        val created = repository.create(event())
        assertIs<Outcome.Success<PengajianEvent>>(created)
        val id = created.value.id

        val result = repository.saveImage(id, jpegBytes(3840, 2160), tv1080())
        assertIs<Outcome.Success<PengajianEvent>>(result)

        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(repository.get(id)!!.imagePath, options)
        assertEquals(1920, options.outWidth)
        assertEquals(1080, options.outHeight)
    }

    @Test
    fun nonSixteenNineBannerIsRejectedWithAClearMessage() = runBlocking {
        val created = repository.create(event())
        assertIs<Outcome.Success<PengajianEvent>>(created)
        val id = created.value.id

        val result = repository.saveImage(id, jpegBytes(1920, 1200), tv1080())

        assertIs<Outcome.Failure>(result)
        assertTrue(result.error.message.contains("1920×1200"))
        assertTrue(result.error.message.contains("16:9"))
        assertNull(repository.get(id)?.imagePath)
    }

    @Test
    fun uploadWorksWhenTheTvResolutionIsUnknown() = runBlocking {
        val created = repository.create(event())
        assertIs<Outcome.Success<PengajianEvent>>(created)
        val id = created.value.id

        val result = repository.saveImage(
            id,
            jpegBytes(1920, 1080),
            DisplayResolution.UNKNOWN,
        )

        assertIs<Outcome.Success<PengajianEvent>>(result)
        val stored = repository.get(id)
        assertTrue(stored?.hasImage == true)
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(stored.imagePath, options)
        assertEquals(1920, options.outWidth)
        assertEquals(1080, options.outHeight)
    }

    @Test
    fun bannerDeletionRemovesTheFile() = runBlocking {
        val created = repository.create(event())
        assertIs<Outcome.Success<PengajianEvent>>(created)
        val id = created.value.id
        assertIs<Outcome.Success<PengajianEvent>>(
            repository.saveImage(id, jpegBytes(1920, 1080), tv1080()),
        )

        val deleted = repository.deleteImage(id)

        assertIs<Outcome.Success<PengajianEvent>>(deleted)
        assertNull(repository.get(id)?.imagePath)
        assertEquals(0, directory.listFiles()?.size ?: 0)
    }

    private fun event(
        id: String = "",
        title: String = "Maulid Nabi 1448 H",
        start: String = "19:00",
        end: String = "21:00",
        focus: Boolean = true,
    ): PengajianEvent = PengajianEvent(
        id = id,
        title = title,
        date = LocalDate.of(2027, 1, 15),
        startTime = LocalTime.parse(start),
        endTime = LocalTime.parse(end),
        focusMode = focus,
        isEnabled = true,
    )

    private fun tv1080(): DisplayResolution = DisplayResolution(1920, 1080, 1L)

    private fun jpegBytes(width: Int, height: Int): ByteArray {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val output = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 90, output)
        bitmap.recycle()
        return output.toByteArray()
    }
}
