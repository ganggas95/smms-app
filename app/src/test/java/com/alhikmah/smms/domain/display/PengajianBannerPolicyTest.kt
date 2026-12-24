package com.alhikmah.smms.domain.display

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PengajianBannerPolicyTest {
    @Test
    fun `common 16 by 9 resolutions are accepted`() {
        listOf(
            1280 to 720,
            1600 to 900,
            1918 to 1078,
            1920 to 1080,
            2560 to 1440,
            3200 to 1800,
            3840 to 2160,
            320 to 180,
        ).forEach { (width, height) ->
            assertNull(PengajianBannerPolicy.validate(width, height), "$width×$height harus lolos")
        }
    }

    @Test
    fun `non 16 by 9 ratios are rejected with the detected ratio`() {
        listOf(
            1920 to 1200,
            1440 to 1080,
            1080 to 1920,
            2560 to 1080,
            1000 to 1000,
        ).forEach { (width, height) ->
            val error = PengajianBannerPolicy.validate(width, height)
            assertNotNull(error, "$width×$height harus ditolak")
            assertTrue(error.contains("$width×$height"), "pesan harus memuat ukuran: $error")
            assertTrue(error.contains("16:9"), "pesan harus menyebut 16:9: $error")
        }
    }

    @Test
    fun `ratio label uses indonesian decimal comma`() {
        val error = PengajianBannerPolicy.validate(1920, 1200)

        assertTrue(error!!.contains("1,60:1"), "rasio harus diformat 1,60:1: $error")
    }

    @Test
    fun `tiny images are rejected even when the ratio is right`() {
        val error = PengajianBannerPolicy.validate(200, 112)

        assertNotNull(error)
        assertTrue(error.contains("terlalu kecil"))
        assertTrue(error.contains("320×180"))
    }

    @Test
    fun `invalid dimensions are rejected`() {
        assertEquals("Ukuran gambar tidak valid.", PengajianBannerPolicy.validate(0, 0))
        assertEquals("Ukuran gambar tidak valid.", PengajianBannerPolicy.validate(-4, 1080))
    }

    @Test
    fun `isSixteenNine checks the ratio only`() {
        assertTrue(PengajianBannerPolicy.isSixteenNine(1920, 1080))
        assertFalse(PengajianBannerPolicy.isSixteenNine(1920, 1200))
        // Below the sanity floor but still a 16:9 ratio.
        assertTrue(PengajianBannerPolicy.isSixteenNine(160, 90))
    }

    @Test
    fun `tolerance accepts near 16 by 9 and rejects 16 by 10`() {
        assertNull(PengajianBannerPolicy.ratioError(1918, 1078))
        assertNotNull(PengajianBannerPolicy.ratioError(1920, 1215))
    }
}
