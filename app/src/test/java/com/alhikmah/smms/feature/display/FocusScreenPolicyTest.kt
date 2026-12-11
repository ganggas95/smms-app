package com.alhikmah.smms.feature.display

import com.alhikmah.smms.domain.display.CountdownWordingConfig
import com.alhikmah.smms.domain.display.PriorityMoment
import com.alhikmah.smms.domain.display.PriorityState
import com.alhikmah.smms.domain.model.PrayerName
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class FocusScreenPolicyTest {
    private val start = Instant.parse("2026-12-11T04:00:00Z")
    private val end = Instant.parse("2026-12-11T04:20:00Z")
    private val wording = CountdownWordingConfig()

    @Test
    fun `each priority state selects its own copy and fallback title`() {
        assertEquals(
            wording.preAzan,
            content(PriorityState.PRE_AZAN).copy,
        )
        assertEquals(
            wording.azan,
            content(PriorityState.AZAN_TIME).copy,
        )
        assertEquals(
            wording.preIqamah,
            content(PriorityState.PRE_IQAMAH).copy,
        )
        assertEquals(
            wording.iqamah,
            content(PriorityState.IQAMAH_TIME).copy,
        )
        assertEquals(
            wording.recovery,
            content(PriorityState.RECOVERY).copy,
        )
        assertEquals(
            wording.fridayKhutbah,
            content(PriorityState.FRIDAY_KHUTBAH).copy,
        )
        assertEquals(
            wording.fridayShalat,
            content(PriorityState.FRIDAY_SHALAT).copy,
        )

        assertEquals("Menjelang {shalat} - {jam}", content(PriorityState.PRE_AZAN).fallbackTitle)
        assertEquals("Khutbah Jumat", content(PriorityState.FRIDAY_KHUTBAH).fallbackTitle)
        assertEquals("Shalat Jumat", content(PriorityState.FRIDAY_SHALAT).fallbackTitle)
    }

    @Test
    fun `pre states target the event and phase states target the phase start`() {
        assertEquals(end, content(PriorityState.PRE_AZAN).target)
        assertEquals(end, content(PriorityState.PRE_IQAMAH).target)
        assertEquals(start, content(PriorityState.AZAN_TIME).target)
        assertEquals(start, content(PriorityState.IQAMAH_TIME).target)
        assertEquals(start, content(PriorityState.RECOVERY).target)
        assertEquals(start, content(PriorityState.FRIDAY_KHUTBAH).target)
        assertEquals(start, content(PriorityState.FRIDAY_SHALAT).target)
    }

    @Test
    fun `friday states and friday recovery use the Jumat label`() {
        assertEquals("Jumat", content(PriorityState.FRIDAY_KHUTBAH, friday = true).prayerLabel)
        assertEquals("Jumat", content(PriorityState.FRIDAY_SHALAT, friday = true).prayerLabel)
        assertEquals("Jumat", content(PriorityState.RECOVERY, friday = true).prayerLabel)
        assertEquals(
            "Shalat {shalat} Berjamaah",
            content(PriorityState.RECOVERY, friday = true).fallbackTitle,
        )
        assertEquals("Zuhur", content(PriorityState.RECOVERY).prayerLabel)
    }

    @Test
    fun `normal rotation has no focus content`() {
        assertNull(
            focusScreenContent(
                DisplayFrame(
                    priority = PriorityMoment(PriorityState.NORMAL_ROTATION),
                    countdownWording = wording,
                ),
            ),
        )
    }

    private fun content(
        state: PriorityState,
        friday: Boolean = false,
        prayer: PrayerName = PrayerName.ZUHUR,
    ): FocusScreenContent = requireNotNull(
        focusScreenContent(
            DisplayFrame(
                priority = PriorityMoment(
                    state = state,
                    prayer = prayer,
                    windowStart = start,
                    windowEnd = end,
                    friday = friday,
                ),
                countdownWording = wording,
            ),
        ),
    )
}
