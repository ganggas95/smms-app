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
import com.alhikmah.smms.domain.model.FocusBackground
import com.alhikmah.smms.domain.settings.AppSettingKeys
import com.alhikmah.smms.platform.AppClock
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.util.UUID
import kotlin.math.max
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FocusBackgroundRepositoryTest {
    private lateinit var database: AppDatabase
    private lateinit var directory: File
    private lateinit var repository: FocusBackgroundRepositoryImpl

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
        directory = File(context.cacheDir, "focus-display-test-${UUID.randomUUID()}")
        repository = FocusBackgroundRepositoryImpl(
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
    fun defaultsToSolidAndPersistsOpacity() = runBlocking {
        val initial = repository.get()
        assertEquals(FocusBackground.DEFAULT_OPACITY, initial.opacityPercent)
        assertEquals(FocusBackground.DEFAULT_PANEL_OPACITY, initial.panelOpacityPercent)
        assertNull(initial.imagePath)

        val updated = repository.update(opacityPercent = 0, panelOpacityPercent = 75)
        assertIs<Outcome.Success<FocusBackground>>(updated)
        assertEquals(0, updated.value.opacityPercent)
        assertEquals(75, updated.value.panelOpacityPercent)
        assertEquals(0, repository.observe().first().opacityPercent)
        assertEquals(75, repository.observe().first().panelOpacityPercent)
        assertIs<Outcome.Failure>(repository.update(opacityPercent = 101, panelOpacityPercent = 50))
        assertIs<Outcome.Failure>(repository.update(opacityPercent = 50, panelOpacityPercent = 101))
        Unit
    }

    @Test
    fun imageUploadCreatesFileAndDeleteReturnsToSolid() = runBlocking {
        val saved = repository.saveImage(pngBytes(640, 360))
        assertIs<Outcome.Success<FocusBackground>>(saved)
        val config = saved.value
        assertNotNull(config.imagePath)
        assertNotNull(config.imageVersion)
        assertTrue(File(config.imagePath!!).isFile)
        assertEquals(40, config.opacityPercent)

        val deleted = repository.deleteImage()
        assertIs<Outcome.Success<FocusBackground>>(deleted)
        assertNull(deleted.value.imagePath)
        assertTrue(directory.listFiles().isNullOrEmpty())
        Unit
    }

    @Test
    fun largeImageIsDownscaledToTvBounds() = runBlocking {
        val saved = repository.saveImage(pngBytes(5000, 300))
        assertIs<Outcome.Success<FocusBackground>>(saved)
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(saved.value.imagePath, options)
        assertTrue(max(options.outWidth, options.outHeight) <= DisplayBackgroundImageProcessor.MAX_OUTPUT_DIMENSION)
        Unit
    }

    @Test
    fun invalidAndOversizedImagesAreRejected() = runBlocking {
        assertIs<Outcome.Failure>(repository.saveImage(byteArrayOf(1, 2, 3)))
        assertIs<Outcome.Failure>(repository.saveImage(ByteArray(FocusBackground.MAX_IMAGE_BYTES + 1)))
        assertNull(repository.get().imagePath)
        Unit
    }

    @Test
    fun missingImageFallsBackToSolid() = runBlocking {
        database.appSettingDao().put(
            AppSettingEntity(AppSettingKeys.DISPLAY_FOCUS_BACKGROUND_IMAGE_VERSION, "999", 1L),
        )

        val current = repository.get()
        assertNull(current.imagePath)
        assertNull(current.imageVersion)
        Unit
    }

    private fun pngBytes(width: Int, height: Int): ByteArray {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val output = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)
        bitmap.recycle()
        return output.toByteArray()
    }
}
