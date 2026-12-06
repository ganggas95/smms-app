package com.alhikmah.smms.domain.display

import com.alhikmah.smms.domain.model.AudioEvent
import com.alhikmah.smms.domain.model.AudioMarker
import com.alhikmah.smms.domain.model.AudioMarkerSlot
import com.alhikmah.smms.domain.model.FridayConfig
import com.alhikmah.smms.domain.model.MediaAsset
import com.alhikmah.smms.domain.model.MediaKind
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

class AudioMarkerSchedulerTest {
    private val zone = ZoneId.of("Asia/Makassar")
    private val friday = LocalDate.of(2026, 12, 4)
    private val saturday = LocalDate.of(2026, 12, 5)

    private fun asset(id: String, title: String, durationMs: Long = 20_000): MediaAsset =
        MediaAsset(
            id = id,
            kind = MediaKind.AUDIO,
            title = title,
            sourceType = MediaSourceType.URL,
            url = "https://example.com/$id.mp3",
            durationMs = durationMs,
        )

    @Test
    fun `azan marker per prayer fires exactly at azan and wins over pre-prayer audio`() {
        val azan = saturday.atTime(LocalTime.parse("04:45")).atZone(zone).toInstant()
        val assets = mapOf(
            "azan" to asset("azan", "Azan Subuh"),
            "tarhim" to asset("tarhim", "Tarhim", 30 * 60_000L),
        )
        val marker = AudioMarker(
            slot = AudioMarkerSlot.AZAN_SUBUH,
            assetId = "azan",
            enabled = true,
        )
        val before = AudioEventScheduler.resolve(
            now = azan.minusSeconds(1),
            zone = zone,
            date = saturday,
            prayerTimes = mapOf(PrayerName.SUBUH to LocalTime.parse("04:45")),
            events = listOf(
                AudioEvent(PrayerName.SUBUH, "tarhim", 15, enabled = true),
            ),
            assets = assets,
            markers = listOf(marker),
        )
        val atAzan = AudioEventScheduler.resolve(
            now = azan,
            zone = zone,
            date = saturday,
            prayerTimes = mapOf(PrayerName.SUBUH to LocalTime.parse("04:45")),
            events = listOf(
                AudioEvent(PrayerName.SUBUH, "tarhim", 15, enabled = true),
            ),
            assets = assets,
            markers = listOf(marker),
        )
        val afterMarker = AudioEventScheduler.resolve(
            now = azan.plusSeconds(21),
            zone = zone,
            date = saturday,
            prayerTimes = mapOf(PrayerName.SUBUH to LocalTime.parse("04:45")),
            events = emptyList(),
            assets = assets,
            markers = listOf(marker),
        )

        assertEquals(AudioCueKind.PRE_PRAYER, before?.kind)
        assertEquals(AudioCueKind.AZAN_MARKER, atAzan?.kind)
        assertEquals("Azan Subuh", atAzan?.title)
        assertNull(afterMarker)
    }

    @Test
    fun `shared iqamah marker fires at each iqamah`() {
        val azan = saturday.atTime(LocalTime.parse("12:05")).atZone(zone).toInstant()
        val iqamah = azan.plusSeconds(10 * 60L)
        val assets = mapOf("iqamah" to asset("iqamah", "Iqamah", 10_000))
        val marker = AudioMarker(
            slot = AudioMarkerSlot.IQAMAH,
            assetId = "iqamah",
            enabled = true,
        )

        val cue = AudioEventScheduler.resolve(
            now = iqamah,
            zone = zone,
            date = saturday,
            prayerTimes = mapOf(PrayerName.ZUHUR to LocalTime.parse("12:05")),
            events = emptyList(),
            assets = assets,
            markers = listOf(marker),
            iqamahTimes = mapOf(PrayerName.ZUHUR to iqamah),
        )

        assertEquals(AudioCueKind.IQAMAH_MARKER, cue?.kind)
        assertEquals(PrayerName.ZUHUR, cue?.prayer)
    }

    @Test
    fun `friday suppresses iqamah marker and normal Zuhur audio but keeps azan marker`() {
        val azan = friday.atTime(LocalTime.parse("12:05")).atZone(zone).toInstant()
        val iqamah = azan.plusSeconds(10 * 60L)
        val assets = mapOf(
            "azan" to asset("azan", "Azan Jumat"),
            "iqamah" to asset("iqamah", "Iqamah"),
            "quran" to asset("quran", "Qur'an", 60 * 60_000L),
        )
        val markers = listOf(
            AudioMarker(AudioMarkerSlot.AZAN_ZUHUR, "azan", enabled = true),
            AudioMarker(AudioMarkerSlot.IQAMAH, "iqamah", enabled = true),
        )
        val fridayConfig = FridayConfig(enabled = true, audioEnabled = true)

        val azanCue = AudioEventScheduler.resolve(
            now = azan,
            zone = zone,
            date = friday,
            prayerTimes = mapOf(PrayerName.ZUHUR to LocalTime.parse("12:05")),
            events = listOf(AudioEvent(PrayerName.ZUHUR, "quran", 15, enabled = true)),
            assets = assets,
            markers = markers,
            iqamahTimes = mapOf(PrayerName.ZUHUR to iqamah),
            fridayConfig = fridayConfig,
            isFriday = true,
        )
        val iqamahCue = AudioEventScheduler.resolve(
            now = iqamah,
            zone = zone,
            date = friday,
            prayerTimes = mapOf(PrayerName.ZUHUR to LocalTime.parse("12:05")),
            events = emptyList(),
            assets = assets,
            markers = markers,
            iqamahTimes = mapOf(PrayerName.ZUHUR to iqamah),
            fridayConfig = fridayConfig,
            isFriday = true,
        )
        val beforeAzan = AudioEventScheduler.resolve(
            now = azan.minusSeconds(5 * 60),
            zone = zone,
            date = friday,
            prayerTimes = mapOf(PrayerName.ZUHUR to LocalTime.parse("12:05")),
            events = listOf(AudioEvent(PrayerName.ZUHUR, "quran", 15, enabled = true)),
            assets = assets,
            markers = markers,
            iqamahTimes = mapOf(PrayerName.ZUHUR to iqamah),
            fridayConfig = fridayConfig,
            isFriday = true,
        )

        assertEquals(AudioCueKind.AZAN_MARKER, azanCue?.kind)
        assertNull(iqamahCue)
        assertNull(beforeAzan)
    }

    @Test
    fun `friday audio starts before azan and stops at azan`() {
        val azan = friday.atTime(LocalTime.parse("12:05")).atZone(zone).toInstant()
        val assets = mapOf("friday" to asset("friday", "Audio Jumat", 60 * 60_000L))
        val config = FridayConfig(
            enabled = true,
            audioEnabled = true,
            audioAssetId = "friday",
            audioLeadMinutes = 15,
            audioLoop = true,
        )
        val times = mapOf(PrayerName.ZUHUR to LocalTime.parse("12:05"))

        val before = AudioEventScheduler.resolve(
            now = azan.minusSeconds(16 * 60),
            zone = zone,
            date = friday,
            prayerTimes = times,
            events = emptyList(),
            assets = assets,
            fridayConfig = config,
            isFriday = true,
        )
        val inside = AudioEventScheduler.resolve(
            now = azan.minusSeconds(60),
            zone = zone,
            date = friday,
            prayerTimes = times,
            events = emptyList(),
            assets = assets,
            fridayConfig = config,
            isFriday = true,
        )
        val atAzan = AudioEventScheduler.resolve(
            now = azan,
            zone = zone,
            date = friday,
            prayerTimes = times,
            events = emptyList(),
            assets = assets,
            fridayConfig = config,
            isFriday = true,
        )

        assertNull(before)
        assertEquals(AudioCueKind.FRIDAY_AUDIO, inside?.kind)
        assertTrue(inside?.loop == true)
        assertNull(atAzan)
    }

    @Test
    fun `disabled and missing markers are ignored`() {
        val azan = saturday.atTime(LocalTime.parse("04:45")).atZone(zone).toInstant()
        val assets = mapOf("azan" to asset("azan", "Azan"))
        val disabled = AudioMarker(AudioMarkerSlot.AZAN_SUBUH, "azan", enabled = false)
        val missing = AudioMarker(AudioMarkerSlot.AZAN_SUBUH, "missing", enabled = true)

        assertNull(
            AudioEventScheduler.resolve(
                now = azan,
                zone = zone,
                date = saturday,
                prayerTimes = mapOf(PrayerName.SUBUH to LocalTime.parse("04:45")),
                events = emptyList(),
                assets = assets,
                markers = listOf(disabled),
            ),
        )
        assertNull(
            AudioEventScheduler.resolve(
                now = azan,
                zone = zone,
                date = saturday,
                prayerTimes = mapOf(PrayerName.SUBUH to LocalTime.parse("04:45")),
                events = emptyList(),
                assets = assets,
                markers = listOf(missing),
            ),
        )
    }
}
