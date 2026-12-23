package com.alhikmah.smms.data.repository

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlin.math.max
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
 * The banner must match the TV resolution exactly: the oriented pixel dimensions of the uploaded
 * file are compared with the detected TV resolution before the image is decoded, so a 4K banner is
 * rejected on a 1080p TV instead of being silently downscaled. The stored file is always a compact
 * JPEG.
 */
class PengajianImageProcessor {
    @Suppress("DEPRECATION")
    suspend fun process(
        input: ByteArray,
        targetWidth: Int,
        targetHeight: Int,
    ): ProcessedPengajianImage = withContext(Dispatchers.Default) {
        if (input.isEmpty()) throw PengajianImageException("Gambar kosong.")
        if (input.size > MAX_IMAGE_BYTES) throw PengajianImageException("Ukuran gambar maksimal 8 MB.")
        if (targetWidth <= 0 || targetHeight <= 0) {
            throw PengajianImageException("Resolusi TV belum terdeteksi.")
        }
        if (max(targetWidth, targetHeight) > MAX_TARGET_EDGE) {
            throw PengajianImageException(
                "Resolusi TV ${targetWidth}×$targetHeight belum didukung untuk banner " +
                    "(maksimal $MAX_TARGET_EDGE piksel sisi terpanjang).",
            )
        }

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
        if (effectiveWidth != targetWidth || effectiveHeight != targetHeight) {
            throw PengajianImageException(
                "Resolusi gambar ${effectiveWidth}×${effectiveHeight} tidak sesuai dengan resolusi " +
                    "TV $targetWidth×$targetHeight. Unggah banner $targetWidth×$targetHeight piksel.",
            )
        }

        val decoded = BitmapFactory.decodeByteArray(
            input,
            0,
            input.size,
            BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 },
        ) ?: throw PengajianImageException("Gambar tidak dapat dibaca.")

        val oriented = try {
            applyOrientation(decoded, orientation)
        } catch (error: Throwable) {
            decoded.recycle()
            throw PengajianImageException("Orientasi gambar tidak dapat diproses.")
        }

        try {
            val output = ByteArrayOutputStream()
            val compressed = oriented.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, output)
            if (!compressed) {
                throw PengajianImageException("Gambar gagal dikompresi.")
            }
            val resultBytes = output.toByteArray()
            if (resultBytes.size > MAX_IMAGE_BYTES) {
                throw PengajianImageException("Gambar hasil kompresi terlalu besar.")
            }
            ProcessedPengajianImage(
                bytes = resultBytes,
                width = oriented.width,
                height = oriented.height,
            )
        } finally {
            oriented.recycle()
            if (oriented !== decoded) decoded.recycle()
        }
    }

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
        const val MAX_TARGET_EDGE = 3840
        const val MAX_IMAGE_BYTES = 8 * 1024 * 1024
        const val JPEG_QUALITY = 90
    }
}
