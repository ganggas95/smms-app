package com.alhikmah.smms.domain.display

import java.util.Locale
import kotlin.math.abs

/**
 * Aspect-ratio rule for pengajian banners. The uploaded resolution is intentionally free: any
 * pixel size is accepted as long as the image is 16:9, which is what fills a mosque TV screen
 * without black bars. Non-16:9 images are rejected with ready-to-display copy.
 */
object PengajianBannerPolicy {
    const val TARGET_NUMERATOR = 16
    const val TARGET_DENOMINATOR = 9

    /** ±2% around 16/9 (1,7778). Accepts hand-made variants such as 1918×1078, rejects 16:10. */
    const val RATIO_TOLERANCE = 0.02

    /** Sanity floor only: a smaller banner would be unreadable on a TV. */
    const val MIN_WIDTH = 320
    const val MIN_HEIGHT = 180

    private const val TARGET_RATIO = TARGET_NUMERATOR.toDouble() / TARGET_DENOMINATOR.toDouble()
    private val LOCALE = Locale.forLanguageTag("id-ID")

    fun isSixteenNine(width: Int, height: Int): Boolean = ratioError(width, height) == null

    /** Ratio-only check; null when the dimensions are (close to) 16:9. */
    fun ratioError(width: Int, height: Int): String? {
        if (width <= 0 || height <= 0) return "Ukuran gambar tidak valid."
        val ratio = width.toDouble() / height.toDouble()
        if (abs(ratio - TARGET_RATIO) > RATIO_TOLERANCE) {
            return "Rasio gambar ${width}×${height} (${formatRatio(ratio)}) tidak didukung. " +
                "TV masjid 16:9 — unggah banner rasio 16:9 (mis. 1920×1080, 1280×720, " +
                "3840×2160)."
        }
        return null
    }

    /** Full validation used by the upload pipeline; null when the banner is acceptable. */
    fun validate(width: Int, height: Int): String? {
        if (width <= 0 || height <= 0) return "Ukuran gambar tidak valid."
        if (width < MIN_WIDTH || height < MIN_HEIGHT) {
            return "Gambar terlalu kecil (${width}×${height}). Minimal ${MIN_WIDTH}×${MIN_HEIGHT} " +
                "dengan rasio 16:9."
        }
        return ratioError(width, height)
    }

    private fun formatRatio(ratio: Double): String =
        String.format(LOCALE, "%.2f:1", ratio)
}
