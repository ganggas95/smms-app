package com.alhikmah.smms.data.repository

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import com.alhikmah.smms.domain.display.PengajianBannerPolicy
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class ProcessedPengajianImage(
    val bytes: ByteArray,
    val width: Int,
    val height: Int,
)

class PengajianImageException(message: String) : Exception(message)

/**
 * Validates and re-encodes an uploaded pengajian banner.
 *
 * The pixel resolution is deliberately free: only the 16:9 aspect ratio is enforced (see
 * [PengajianBannerPolicy]), because 16:9 is what fills a mosque TV screen. A 4K banner on a 1080p
 * TV is accepted and downscaled to the TV resolution; a 720p banner is kept as-is and upscaled by
 * the TV. The stored file is always a compact JPEG.
 */
class PengajianImageProcessor {
    @Suppress("DEPRECATION")
    suspend fun process(
        input: ByteArray,
        targetMaxEdge: Int? = null,
    ): ProcessedPengajianImage = withContext(Dispatchers.Default) {
        if (input.isEmpty()) throw PengajianImageException("Gambar kosong.")
        if (input.size > MAX_IMAGE_BYTES) throw PengajianImageException("Ukuran gambar maksimal 8 MB.")

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(input, 0, input.size, bounds)
        val sourceWidth = bounds.outWidth
        val sourceHeight = bounds.outHeight
        if (sourceWidth <= 0 || sourceHeight <= 0) {
            throw PengajianImageException("File bukan gambar yang didukung.")
        }
        if (sourceWidth.toLong() * sourceHeight > MAX_SOURCE_PIXELS) {
            throw PengajianImageException("Resolusi gambar terlalu besar (maksimal 32 MP).")
        }

        val orientation = readOrientation(input)
        val swapsAxes = orientation == ExifInterface.ORIENTATION_ROTATE_90 ||
            orientation == ExifInterface.ORIENTATION_ROTATE_270 ||
            orientation == ExifInterface.ORIENTATION_TRANSPOSE ||
            orientation == ExifInterface.ORIENTATION_TRANSVERSE
        val effectiveWidth = if (swapsAxes) sourceHeight else sourceWidth
        val effectiveHeight = if (swapsAxes) sourceWidth else sourceHeight

        PengajianBannerPolicy.validate(effectiveWidth, effectiveHeight)?.let {
            throw PengajianImageException(it)
        }

        val outputEdge = plannedEdge(max(effectiveWidth, effectiveHeight), targetMaxEdge)
        val sample = calculateSampleSize(max(effectiveWidth, effectiveHeight), outputEdge)
        val decoded = BitmapFactory.decodeByteArray(
            input,
            0,
            input.size,
            BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            },
        ) ?: throw PengajianImageException("Gambar tidak dapat dibaca.")

        val oriented = try {
            applyOrientation(decoded, orientation)
        } catch (error: Throwable) {
            decoded.recycle()
            throw PengajianImageException("Orientasi gambar tidak dapat diproses.")
        }

        try {
            val scaled = scaleToEdge(oriented, outputEdge)
            try {
                val output = ByteArrayOutputStream()
                if (!scaled.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, output)) {
                    throw PengajianImageException("Gambar gagal dikompresi.")
                }
                val resultBytes = output.toByteArray()
                if (resultBytes.size > MAX_IMAGE_BYTES) {
                    throw PengajianImageException("Gambar hasil kompresi terlalu besar.")
                }
                ProcessedPengajianImage(
                    bytes = resultBytes,
                    width = scaled.width,
                    height = scaled.height,
                )
            } finally {
                if (scaled !== oriented) scaled.recycle()
            }
        } finally {
            oriented.recycle()
            if (oriented !== decoded) decoded.recycle()
        }
    }

    /**
     * Largest edge of the stored file. Images are never upscaled; anything above the TV edge (or
     * above [MAX_STORED_EDGE] when the TV resolution is unknown) is downscaled.
     */
    private fun plannedEdge(sourceMaxEdge: Int, targetMaxEdge: Int?): Int {
        val cap = (targetMaxEdge?.takeIf { it > 0 } ?: MAX_STORED_EDGE).coerceAtMost(MAX_STORED_EDGE)
        return if (sourceMaxEdge > cap) cap else sourceMaxEdge
    }

    private fun calculateSampleSize(sourceMaxEdge: Int, outputEdge: Int): Int {
        var sample = 1
        while (sourceMaxEdge / (sample * 2) >= outputEdge) {
            sample *= 2
        }
        return sample
    }

    private fun scaleToEdge(bitmap: Bitmap, maxEdge: Int): Bitmap {
        val longest = max(bitmap.width, bitmap.height)
        if (longest <= maxEdge) return bitmap
        val ratio = maxEdge.toDouble() / longest.toDouble()
        return Bitmap.createScaledBitmap(
            bitmap,
            evenAtLeastTwo((bitmap.width * ratio).roundToInt()),
            evenAtLeastTwo((bitmap.height * ratio).roundToInt()),
            true,
        )
    }

    /** Even dimensions keep the 16:9 ratio intact after rounding. */
    private fun evenAtLeastTwo(value: Int): Int = (value / 2 * 2).coerceAtLeast(2)

    private fun readOrientation(input: ByteArray): Int =
        runCatching {
            ExifInterface(ByteArrayInputStream(input))
                .getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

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

    companion object {
        const val MAX_SOURCE_PIXELS = 32_000_000L

        /** Never store more than a 4K edge; the TV can only show its own panel anyway. */
        const val MAX_STORED_EDGE = 3840
        const val MAX_IMAGE_BYTES = 8 * 1024 * 1024
        const val JPEG_QUALITY = 90
    }
}
