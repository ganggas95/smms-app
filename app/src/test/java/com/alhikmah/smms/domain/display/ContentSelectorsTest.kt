package com.alhikmah.smms.domain.display

import com.alhikmah.smms.domain.model.AudioEvent
import com.alhikmah.smms.domain.model.InspirationCategory
import com.alhikmah.smms.domain.model.InspirationItem
import com.alhikmah.smms.domain.model.MediaAsset
import com.alhikmah.smms.domain.model.MediaKind
import com.alhikmah.smms.domain.model.MediaPresentation
import com.alhikmah.smms.domain.model.MediaSlide
import com.alhikmah.smms.domain.model.MediaSourceType
import com.alhikmah.smms.domain.model.PrayerName
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ContentSelectorsTest {
    private val zone = ZoneId.of("Asia/Makassar")
    private val date = LocalDate.of(2026, 12, 5)
    private val asset = MediaAsset(
        id = "audio-1",
        kind = MediaKind.AUDIO,
        title = "Tarhim",
        sourceType = MediaSourceType.URL,
        url = "https://example.com/tarhim.mp3",
    )

    @Test
    fun `audio cue starts before azan and stops at azan`() {
        val azan = date.atTime(LocalTime.parse("04:45")).atZone(zone).toInstant()
        val event = AudioEvent(
            prayer = PrayerName.SUBUH,
            assetId = asset.id,
            leadMinutes = 15,
            enabled = true,
        )
        val times = mapOf(PrayerName.SUBUH to LocalTime.parse("04:45"))

        val before = AudioEventScheduler.resolve(
            azan.minusSeconds(901), zone, date, times, listOf(event), mapOf(asset.id to asset),
        )
        val inside = AudioEventScheduler.resolve(
            azan.minusSeconds(900), zone, date, times, listOf(event), mapOf(asset.id to asset),
        )
        val atAzan = AudioEventScheduler.resolve(
            azan, zone, date, times, listOf(event), mapOf(asset.id to asset),
        )

        assertNull(before)
        assertTrue(inside != null)
        assertEquals(PrayerName.SUBUH, inside?.prayer)
        assertNull(atAzan)
    }

    @Test
    fun `audio cue ignores disabled and missing asset events`() {
        val azan = date.atTime(LocalTime.parse("04:45")).atZone(zone).toInstant()
        val times = mapOf(PrayerName.SUBUH to LocalTime.parse("04:45"))
        val disabled = AudioEvent(PrayerName.SUBUH, asset.id, 15, enabled = false)
        val missing = AudioEvent(PrayerName.SUBUH, "missing", 15, enabled = true)
        val now = azan.minusSeconds(300)

        assertNull(AudioEventScheduler.resolve(now, zone, date, times, listOf(disabled), mapOf(asset.id to asset)))
        assertNull(AudioEventScheduler.resolve(now, zone, date, times, listOf(missing), emptyMap()))
    }

    @Test
    fun `media selector respects window and priority`() {
        val now = Instant.parse("2026-12-05T10:00:00Z")
        val low = MediaSlide(
            id = "low",
            title = "Low",
            sourceType = MediaSourceType.URL,
            url = "https://example.com/low.m3u8",
            presentation = MediaPresentation.ROTATION,
            durationSeconds = 30,
            priority = 1,
            activeFrom = now.minusSeconds(60).toEpochMilli(),
            activeUntil = now.plusSeconds(600).toEpochMilli(),
        )
        val high = low.copy(
            id = "high",
            title = "High",
            presentation = MediaPresentation.TAKEOVER,
            priority = 10,
        )
        val inactive = low.copy(id = "inactive", activeUntil = now.minusSeconds(1).toEpochMilli())

        val selected = MediaSlideSelector.active(listOf(low, high, inactive), emptyMap(), now)

        assertEquals("high", selected?.slide?.id)
        assertTrue(MediaSlideSelector.isTakeover(selected))
    }

    @Test
    fun `inspiration formatter includes Arabic source and active items`() {
        val items = listOf(
            InspirationItem(
                id = "1",
                category = InspirationCategory.QURAN,
                arabicText = "إِنَّ مَعَ الْعُسْرِ يُسْرًا",
                text = "Sesungguhnya bersama kesulitan ada kemudahan.",
                source = "QS. Al-Insyirah: 6",
                sortOrder = 1,
            ),
            InspirationItem(
                id = "2",
                category = InspirationCategory.HADITH,
                text = "Sebaik-baik manusia adalah yang paling bermanfaat.",
                source = "HR. Ahmad",
                sortOrder = 2,
                isActive = false,
            ),
        )

        val ticker = InspirationFormatter.ticker(items)

        assertTrue(ticker != null)
        assertTrue(ticker.contains("Qur'an"))
        assertTrue(ticker.contains("Al-Insyirah"))
        assertTrue(ticker.contains("إِنَّ"))
        assertTrue(!ticker.contains("HR. Ahmad"))
    }
}
