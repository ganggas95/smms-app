package com.alhikmah.smms.data.repository

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import com.alhikmah.smms.domain.model.MosqueLogo
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class ProcessedLogoImage(
    val bytes: ByteArray,
    val width: Int,
    val height: Int,
)

class MosqueLogoException(message: String) : Exception(message)

/**
 * Decodes a logo upload, applies EXIF orientation, bounds it to a small square-friendly size, and
 * re-encodes it as PNG so transparent logos keep their alpha channel.
 */
class MosqueLogoProcessor {
    @Suppress("DEPRECATION")
    suspend fun process(input: ByteArray): ProcessedLogoImage = withContext(Dispatchers.Default) {
        if (input.isEmpty()) throw MosqueLogoException("File logo kosong.")
        if (input.size > MosqueLogo.MAX_IMAGE_BYTES) {
            throw MosqueLogoException("Ukuran logo maksimal 2 MB.")
        }

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(input, 0, input.size, bounds)
        val sourceWidth = bounds.outWidth
        val sourceHeight = bounds.outHeight
        if (sourceWidth <= 0 || sourceHeight <= 0) {
            throw MosqueLogoException("File bukan gambar yang didukung.")
        }
        if (sourceWidth.toLong() * sourceHeight > MAX_SOURCE_PIXELS) {
            throw MosqueLogoException("Resolusi logo terlalu besar (maksimal 16 MP).")
        }

        val decoded = BitmapFactory.decodeByteArray(
            input,
            0,
            input.size,
            BitmapFactory.Options().apply {
                inSampleSize = calculateSampleSize(sourceWidth, sourceHeight)
                inPreferredConfig = Bitmap.Config.ARGB_8888
            },
        ) ?: throw MosqueLogoException("Logo tidak dapat dibaca.")

        val oriented = try {
            applyOrientation(decoded, readOrientation(input))
        } catch (_: Throwable) {
            decoded.recycle()
            throw MosqueLogoException("Orientasi logo tidak dapat diproses.")
        }

        val scaled = scaleDown(oriented)
        val output = ByteArrayOutputStream()
        val compressed = scaled.compress(Bitmap.CompressFormat.PNG, 100, output)
        val width = scaled.width
        val height = scaled.height
        if (scaled !== decoded && scaled !== oriented) scaled.recycle()
        if (oriented !== decoded) oriented.recycle()
        decoded.recycle()
        if (!compressed) throw MosqueLogoException("Logo gagal dikompresi.")

        val resultBytes = output.toByteArray()
        if (resultBytes.size > MosqueLogo.MAX_IMAGE_BYTES) {
            throw MosqueLogoException("Ukuran logo setelah diproses terlalu besar.")
        }
        ProcessedLogoImage(bytes = resultBytes, width = width, height = height)
    }

    private fun readOrientation(input: ByteArray): Int =
        runCatching {
            ExifInterface(ByteArrayInputStream(input))
                .getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

    private fun calculateSampleSize(width: Int, height: Int): Int {
        var sample = 1
        while (max(width, height) / (sample * 2) >= MosqueLogo.MAX_OUTPUT_DIMENSION) {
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
        if (longest <= MosqueLogo.MAX_OUTPUT_DIMENSION) return bitmap
        val ratio = MosqueLogo.MAX_OUTPUT_DIMENSION.toFloat() / longest
        return Bitmap.createScaledBitmap(
            bitmap,
            (bitmap.width * ratio).toInt().coerceAtLeast(1),
            (bitmap.height * ratio).toInt().coerceAtLeast(1),
            true,
        )
    }

    companion object {
        const val MAX_SOURCE_PIXELS = 16_000_000L
    }
}
