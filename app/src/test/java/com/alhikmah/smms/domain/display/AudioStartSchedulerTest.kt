package com.alhikmah.smms.domain.display

import com.alhikmah.smms.domain.model.AudioEvent
import com.alhikmah.smms.domain.model.AudioMarker
import com.alhikmah.smms.domain.model.AudioMarkerSlot
import com.alhikmah.smms.domain.model.FridayConfig
import com.alhikmah.smms.domain.model.MediaAsset
import com.alhikmah.smms.domain.model.MediaKind
import com.alhikmah.smms.domain.model.MediaSourceType
import com.alhikmah.smms.domain.model.PrayerName
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AudioStartSchedulerTest {
    private val zone = ZoneId.of("Asia/Makassar")
    private val date = LocalDate.of(2026, 12, 5)
    private val friday = LocalDate.of(2026, 12, 4)
    private val subuh = date.atTime(LocalTime.parse("04:45")).atZone(zone).toInstant()

    private fun asset(id: String): MediaAsset = MediaAsset(
        id = id,
        kind = MediaKind.AUDIO,
        title = id,
        sourceType = MediaSourceType.URL,
        url = "https://example.com/$id.mp3",
        durationMs = 20_000,
    )

    @Test
    fun `main audio start is lead minutes before azan`() {
        val starts = AudioEventScheduler.audioStarts(
            zone = zone,
            date = date,
            prayerTimes = mapOf(PrayerName.SUBUH to LocalTime.parse("04:45")),
            events = listOf(
                AudioEvent(PrayerName.SUBUH, "quran", leadMinutes = 15, enabled = true),
            ),
            assets = mapOf("quran" to asset("quran")),
        )

        assertEquals(
            listOf(AudioStart(PrayerName.SUBUH, subuh.minusSeconds(15 * 60L))),
            starts,
        )
    }

    @Test
    fun `marker starts and disabled events follow the same eligibility as resolve`() {
        val starts = AudioEventScheduler.audioStarts(
            zone = zone,
            date = date,
            prayerTimes = mapOf(PrayerName.SUBUH to LocalTime.parse("04:45")),
            events = listOf(
                AudioEvent(PrayerName.SUBUH, "quran", leadMinutes = 15, enabled = false),
            ),
            assets = mapOf(
                "quran" to asset("quran"),
                "azan" to asset("azan"),
            ),
            markers = listOf(
                AudioMarker(AudioMarkerSlot.AZAN_SUBUH, "azan", enabled = true),
            ),
        )

        assertEquals(listOf(AudioStart(PrayerName.SUBUH, subuh)), starts)
    }

    @Test
    fun `friday audio replaces suppressed Zuhur pre-prayer audio`() {
        val azan = friday.atTime(LocalTime.parse("12:05")).atZone(zone).toInstant()
        val starts = AudioEventScheduler.audioStarts(
            zone = zone,
            date = friday,
            prayerTimes = mapOf(PrayerName.ZUHUR to LocalTime.parse("12:05")),
            events = listOf(
                AudioEvent(PrayerName.ZUHUR, "quran", leadMinutes = 15, enabled = true),
            ),
            assets = mapOf(
                "quran" to asset("quran"),
                "friday" to asset("friday"),
            ),
            fridayConfig = FridayConfig(
                enabled = true,
                audioEnabled = true,
                audioAssetId = "friday",
                audioLeadMinutes = 10,
            ),
            isFriday = true,
        )

        assertEquals(listOf(AudioStart(PrayerName.ZUHUR, azan.minusSeconds(10 * 60L))), starts)
        assertTrue(starts.none { it.startAt == azan.minusSeconds(15 * 60L) })
    }
}
