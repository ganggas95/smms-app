package com.alhikmah.smms.data.repository

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.alhikmah.smms.data.db.AppDatabase
import com.alhikmah.smms.data.db.entity.AppSettingEntity
import com.alhikmah.smms.domain.Outcome
import com.alhikmah.smms.domain.model.BackgroundMode
import com.alhikmah.smms.domain.model.DisplayBackground
import com.alhikmah.smms.domain.settings.AppSettingKeys
import com.alhikmah.smms.platform.AppClock
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.math.max
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DisplayBackgroundRepositoryTest {
    private lateinit var database: AppDatabase
    private lateinit var directory: File
    private lateinit var repository: DisplayBackgroundRepositoryImpl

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
        directory = File(context.cacheDir, "display-test-${UUID.randomUUID()}")
        repository = DisplayBackgroundRepositoryImpl(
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
    fun defaultsAndColorUpdatePersist() = runBlocking {
        assertEquals(BackgroundMode.THEME, repository.get().mode)

        val result = repository.update(
            DisplayBackground(
                mode = BackgroundMode.COLOR,
                colorHex = "#123abc",
                dimPercent = 55,
            ),
        )
        assertIs<Outcome.Success<DisplayBackground>>(result)
        val current = repository.observe().first()
        assertEquals(BackgroundMode.COLOR, current.mode)
        assertEquals("#123ABC", current.colorHex)
        assertEquals(55, current.dimPercent)
    }

    @Test
    fun imageUploadCreatesVersionedFileAndCanBeDeleted() = runBlocking {
        val saved = repository.saveImage(pngBytes(640, 360))
        assertIs<Outcome.Success<DisplayBackground>>(saved)
        val config = saved.value
        assertEquals(BackgroundMode.THEME, config.mode)
        assertNotNull(config.imagePath)
        assertNotNull(config.imageVersion)
        assertTrue(File(config.imagePath!!).isFile)

        val activated = repository.update(config.copy(mode = BackgroundMode.IMAGE, dimPercent = 30))
        assertIs<Outcome.Success<DisplayBackground>>(activated)
        assertEquals(BackgroundMode.IMAGE, activated.value.mode)

        val deleted = repository.deleteImage()
        assertIs<Outcome.Success<DisplayBackground>>(deleted)
        assertEquals(BackgroundMode.THEME, deleted.value.mode)
        assertNull(deleted.value.imagePath)
        assertTrue(directory.listFiles().isNullOrEmpty())
    }

    @Test
    fun largeImageIsDownscaledToTvBounds() = runBlocking {
        val saved = repository.saveImage(pngBytes(5000, 300))
        assertIs<Outcome.Success<DisplayBackground>>(saved)
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(saved.value.imagePath, options)
        assertTrue(max(options.outWidth, options.outHeight) <= DisplayBackgroundImageProcessor.MAX_OUTPUT_DIMENSION)
    }

    @Test
    fun invalidImageBytesRejected() = runBlocking {
        val result = repository.saveImage(byteArrayOf(1, 2, 3, 4))
        assertIs<Outcome.Failure>(result)
        assertNull(repository.get().imagePath)
    }

    @Test
    fun oversizedUploadRejected() = runBlocking {
        val tooLarge = ByteArray(DisplayBackground.MAX_IMAGE_BYTES + 1)
        val result = repository.saveImage(tooLarge)
        assertIs<Outcome.Failure>(result)
        assertEquals("PAYLOAD_TOO_LARGE", result.error.code)
    }

    @Test
    fun missingImageFallsBackToTheme() = runBlocking {
        database.appSettingDao().put(
            AppSettingEntity(AppSettingKeys.DISPLAY_BACKGROUND_MODE, BackgroundMode.IMAGE.id, 1L),
        )
        database.appSettingDao().put(
            AppSettingEntity(AppSettingKeys.DISPLAY_BACKGROUND_IMAGE_VERSION, "999", 1L),
        )

        val current = repository.get()
        assertEquals(BackgroundMode.THEME, current.mode)
        assertNull(current.imagePath)
    }

    private fun pngBytes(width: Int, height: Int): ByteArray {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val output = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)
        bitmap.recycle()
        return output.toByteArray()
    }
}
