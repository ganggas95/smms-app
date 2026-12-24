package com.alhikmah.smms.data.repository

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.ExifInterface
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PengajianImageProcessorTest {
    private val processor = PengajianImageProcessor()
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun sixteenByNineAt720pIsAcceptedAndNotUpscaled() = runBlocking {
        val result = processor.process(jpegBytes(1280, 720), targetMaxEdge = 1920)

        assertEquals(1280, result.width)
        assertEquals(720, result.height)
    }

    @Test
    fun sixteenByNineAt1080pIsAccepted() = runBlocking {
        val result = processor.process(jpegBytes(1920, 1080), targetMaxEdge = 1920)

        assertEquals(1920, result.width)
        assertEquals(1080, result.height)
        assertTrue(result.bytes.isNotEmpty())
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(result.bytes, 0, result.bytes.size, options)
        assertEquals(1920, options.outWidth)
        assertEquals(1080, options.outHeight)
    }

    @Test
    fun sixteenByNineIsAcceptedWhenTheTvResolutionIsUnknown() = runBlocking {
        val result = processor.process(jpegBytes(1920, 1080), targetMaxEdge = null)

        assertEquals(1920, result.width)
        assertEquals(1080, result.height)
    }

    @Test
    fun nonSixteenNineIsRejectedWithAClearMessage() = runBlocking {
        val error = assertFailsWith<PengajianImageException> {
            processor.process(jpegBytes(1920, 1200), targetMaxEdge = 1920)
        }

        assertTrue(error.message!!.contains("1920×1200"))
        assertTrue(error.message!!.contains("16:9"))
    }

    @Test
    fun portraitPhotoIsRejected() = runBlocking {
        val error = assertFailsWith<PengajianImageException> {
            processor.process(jpegBytes(1080, 1920), targetMaxEdge = 1920)
        }

        assertTrue(error.message!!.contains("16:9"))
    }

    @Test
    fun imageLargerThanTheTvIsDownscaledToTheTvEdge() = runBlocking {
        val result = processor.process(jpegBytes(3840, 2160), targetMaxEdge = 1920)

        assertEquals(1920, result.width)
        assertEquals(1080, result.height)
    }

    @Test
    fun imageWithoutTvResolutionIsCappedAtTheStorageEdge() = runBlocking {
        val result = processor.process(jpegBytes(4000, 2250), targetMaxEdge = null)

        assertEquals(PengajianImageProcessor.MAX_STORED_EDGE, result.width)
        assertEquals(2160, result.height)
    }

    @Test
    fun exifRotationIsAppliedBeforeTheRatioCheck() = runBlocking {
        // A portrait 1080×1920 file carrying EXIF orientation 6 is 1920×1080 once rotated.
        val file = File(context.cacheDir, "pengajian-exif-${System.nanoTime()}.jpg")
        FileOutputStream(file).use { it.write(jpegBytes(1080, 1920)) }
        val exif = ExifInterface(file.absolutePath)
        exif.setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_ROTATE_90.toString())
        exif.saveAttributes()

        try {
            val result = processor.process(file.readBytes(), targetMaxEdge = 1920)

            assertEquals(1920, result.width)
            assertEquals(1080, result.height)
        } finally {
            file.delete()
        }
    }

    @Test
    fun tooSmallImagesAreRejected() = runBlocking {
        val error = assertFailsWith<PengajianImageException> {
            processor.process(jpegBytes(200, 112), targetMaxEdge = 1920)
        }

        assertTrue(error.message!!.contains("terlalu kecil"))
    }

    @Test
    fun nonImageBytesAreRejected() = runBlocking {
        assertFailsWith<PengajianImageException> {
            processor.process(byteArrayOf(1, 2, 3, 4), targetMaxEdge = 1920)
        }
    }

    @Test
    fun oversizedUploadIsRejected() = runBlocking {
        assertFailsWith<PengajianImageException> {
            processor.process(
                ByteArray(PengajianImageProcessor.MAX_IMAGE_BYTES + 1) { 0 },
                targetMaxEdge = 1920,
            )
        }
    }

    private fun jpegBytes(width: Int, height: Int): ByteArray {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val output = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 90, output)
        bitmap.recycle()
        return output.toByteArray()
    }
}
