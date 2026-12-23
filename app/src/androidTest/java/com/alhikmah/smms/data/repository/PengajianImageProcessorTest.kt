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
    fun exactResolutionIsAcceptedAsJpeg() = runBlocking {
        val result = processor.process(jpegBytes(1920, 1080), 1920, 1080)

        assertEquals(1920, result.width)
        assertEquals(1080, result.height)
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(result.bytes, 0, result.bytes.size, options)
        assertEquals(1920, options.outWidth)
        assertEquals(1080, options.outHeight)
    }

    @Test
    fun lowerResolutionIsRejectedWithBothSizes() = runBlocking {
        val error = assertFailsWith<PengajianImageException> {
            processor.process(jpegBytes(1280, 720), 1920, 1080)
        }

        assertTrue(error.message!!.contains("1280×720"))
        assertTrue(error.message!!.contains("1920×1080"))
    }

    @Test
    fun fourKImageIsNotSilentlyDownscaledOnA1080pTv() = runBlocking {
        val error = assertFailsWith<PengajianImageException> {
            processor.process(jpegBytes(3840, 2160), 1920, 1080)
        }

        assertTrue(error.message!!.contains("3840×2160"))
    }

    @Test
    fun exifRotationIsAppliedBeforeTheResolutionCheck() = runBlocking {
        // A portrait 1080×1920 file carrying EXIF orientation 6 is 1920×1080 once rotated.
        val file = File(context.cacheDir, "pengajian-exif-${System.nanoTime()}.jpg")
        FileOutputStream(file).use { it.write(jpegBytes(1080, 1920)) }
        val exif = ExifInterface(file.absolutePath)
        exif.setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_ROTATE_90.toString())
        exif.saveAttributes()

        try {
            val result = processor.process(file.readBytes(), 1920, 1080)
            assertEquals(1920, result.width)
            assertEquals(1080, result.height)
        } finally {
            file.delete()
        }
    }

    @Test
    fun nonImageBytesAreRejected() = runBlocking {
        assertFailsWith<PengajianImageException> {
            processor.process(byteArrayOf(1, 2, 3, 4), 1920, 1080)
        }
    }

    @Test
    fun undetectedTargetIsRejected() = runBlocking {
        assertFailsWith<PengajianImageException> {
            processor.process(jpegBytes(1920, 1080), 0, 0)
        }
    }

    @Test
    fun oversizedUploadIsRejected() = runBlocking {
        assertFailsWith<PengajianImageException> {
            processor.process(
                ByteArray(PengajianImageProcessor.MAX_IMAGE_BYTES + 1) { 0 },
                1920,
                1080,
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
