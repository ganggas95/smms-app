package com.alhikmah.smms.feature.display

import com.alhikmah.smms.domain.display.CountdownCopy
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CountdownWordingResolverTest {
    private val context = CountdownWordingContext(
        prayerLabel = "Maghrib",
        targetTime = "18:59",
        mosqueName = "Masjid Al-Hikmah",
        hijriDate = "1 Rajab 1448 H",
    )

    @Test
    fun `resolves all supported placeholders case-insensitively`() {
        val copy = CountdownCopy(
            title = "Menjelang {SHALAT} - {JAM}",
            body = "{masjid} · {hijriah}",
            source = "Sumber {shalat}",
        )

        val resolved = CountdownWordingResolver.resolve(copy, context, "fallback")

        assertEquals("Menjelang Maghrib - 18:59", resolved.title)
        assertEquals("Masjid Al-Hikmah · 1 Rajab 1448 H", resolved.body)
        assertEquals("Sumber Maghrib", resolved.source)
    }

    @Test
    fun `blank title falls back to the state title`() {
        val resolved = CountdownWordingResolver.resolve(
            copy = CountdownCopy(title = "  "),
            context = context,
            fallbackTitle = "Menjelang {shalat} - {jam}",
        )

        assertEquals("Menjelang Maghrib - 18:59", resolved.title)
    }

    @Test
    fun `blank body hides source and silent icons`() {
        val resolved = CountdownWordingResolver.resolve(
            copy = CountdownCopy(body = "", source = "HR. Bukhari", silentIcons = true),
            context = context,
            fallbackTitle = "fallback",
        )

        assertEquals("", resolved.body)
        assertEquals("", resolved.source)
        assertFalse(resolved.silentIcons)
    }

    @Test
    fun `silent icons stay on when body exists`() {
        val resolved = CountdownWordingResolver.resolve(
            copy = CountdownCopy(body = "Pesan", silentIcons = true),
            context = context,
            fallbackTitle = "fallback",
        )

        assertTrue(resolved.silentIcons)
    }

    @Test
    fun `unknown placeholders are kept verbatim`() {
        val resolved = CountdownWordingResolver.resolve(
            copy = CountdownCopy(title = "{foo} {shalat}"),
            context = context,
            fallbackTitle = "fallback",
        )

        assertEquals("{foo} Maghrib", resolved.title)
    }
}
