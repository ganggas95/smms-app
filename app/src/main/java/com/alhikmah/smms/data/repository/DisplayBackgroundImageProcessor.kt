package com.alhikmah.smms.data.repository

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import com.alhikmah.smms.domain.model.DisplayBackground
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class ProcessedBackgroundImage(
    val bytes: ByteArray,
    val width: Int,
    val height: Int,
)

class BackgroundImageException(message: String) : Exception(message)

/**
 * Decodes user-provided background images off the main thread, applies EXIF orientation, bounds the
 * output dimensions, and re-encodes as a compact JPEG. No original file is kept.
 */
class DisplayBackgroundImageProcessor {
    @Suppress("DEPRECATION")
    suspend fun process(input: ByteArray): ProcessedBackgroundImage = withContext(Dispatchers.Default) {
        if (input.isEmpty()) throw BackgroundImageException("Gambar kosong.")
        if (input.size > DisplayBackground.MAX_IMAGE_BYTES) {
            throw BackgroundImageException("Ukuran gambar maksimal 8 MB.")
        }

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(input, 0, input.size, bounds)
        val sourceWidth = bounds.outWidth
        val sourceHeight = bounds.outHeight
        if (sourceWidth <= 0 || sourceHeight <= 0) {
            throw BackgroundImageException("File bukan gambar yang didukung.")
        }
        if (sourceWidth.toLong() * sourceHeight > MAX_SOURCE_PIXELS) {
            throw BackgroundImageException("Resolusi gambar terlalu besar (maksimal 32 MP).")
        }

        val sample = calculateSampleSize(sourceWidth, sourceHeight)
        val decoded = BitmapFactory.decodeByteArray(
            input,
            0,
            input.size,
            BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            },
        ) ?: throw BackgroundImageException("Gambar tidak dapat dibaca.")

        val oriented = try {
            applyOrientation(decoded, readOrientation(input))
        } catch (error: Throwable) {
            decoded.recycle()
            throw BackgroundImageException("Orientasi gambar tidak dapat diproses.")
        }

        val scaled = scaleDown(oriented)
        val output = ByteArrayOutputStream()
        val compressed = scaled.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, output)
        val width = scaled.width
        val height = scaled.height
        if (scaled !== decoded && scaled !== oriented) {
            scaled.recycle()
        }
        if (oriented !== decoded) {
            oriented.recycle()
        }
        decoded.recycle()
        if (!compressed) {
            throw BackgroundImageException("Gambar gagal dikompresi.")
        }
        val resultBytes = output.toByteArray()
        if (resultBytes.size > DisplayBackground.MAX_IMAGE_BYTES) {
            throw BackgroundImageException("Gambar hasil kompresi terlalu besar.")
        }
        ProcessedBackgroundImage(
            bytes = resultBytes,
            width = width,
            height = height,
        )
    }

    private fun readOrientation(input: ByteArray): Int =
        runCatching {
            ExifInterface(ByteArrayInputStream(input))
                .getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

    private fun calculateSampleSize(width: Int, height: Int): Int {
        var sample = 1
        while (max(width, height) / (sample * 2) >= MAX_OUTPUT_DIMENSION) {
            sample *= 2
        }
        return sample
    }

    private fun applyOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.setScale(-1f, 1f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.setRotate(180f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.setScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.setRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.setRotate(90f)
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.setRotate(-90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.setRotate(-90f)
            else -> return bitmap
        }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    private fun scaleDown(bitmap: Bitmap): Bitmap {
        val longest = max(bitmap.width, bitmap.height)
        if (longest <= MAX_OUTPUT_DIMENSION) return bitmap
        val ratio = MAX_OUTPUT_DIMENSION.toFloat() / longest
        return Bitmap.createScaledBitmap(
            bitmap,
            (bitmap.width * ratio).toInt().coerceAtLeast(1),
            (bitmap.height * ratio).toInt().coerceAtLeast(1),
            true,
        )
    }

    companion object {
        const val MAX_SOURCE_PIXELS = 32_000_000L
        const val MAX_OUTPUT_DIMENSION = 3840
        const val JPEG_QUALITY = 86
    }
}
