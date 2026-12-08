package com.alhikmah.smms.domain.display

import com.alhikmah.smms.domain.model.AudioMarker
import com.alhikmah.smms.domain.model.AudioMarkerSlot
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

class ImsakAudioSchedulerTest {
    private val zone = ZoneId.of("Asia/Makassar")
    private val date = LocalDate.of(2027, 2, 18)
    private val imsak = date.atTime(4, 8).atZone(zone).toInstant()
    private val prayerTimes = mapOf(PrayerName.SUBUH to LocalTime.parse("04:18"))
    private val asset20 = asset("a20", "Imsak 20")
    private val asset10 = asset("a10", "Imsak 10")
    private val asset5 = asset("a5", "Imsak 5")
    private val assetNow = asset("anow", "Imsak tiba")
    private val assets = listOf(asset20, asset10, asset5, assetNow).associateBy { it.id }
    private val schedule = ImsakSchedule(
        imsakAt = imsak,
        audio20AssetId = asset20.id,
        audio10AssetId = asset10.id,
        audio5AssetId = asset5.id,
        audioNowAssetId = assetNow.id,
    )

    @Test
    fun `imsak audio fires at twenty ten five and zero minutes`() {
        val twenty = cueAt(imsak.minusSeconds(20 * 60))
        val ten = cueAt(imsak.minusSeconds(10 * 60))
        val five = cueAt(imsak.minusSeconds(5 * 60))
        val now = cueAt(imsak)

        assertEquals("Imsak 20 menit lagi", twenty?.eventLabel)
        assertEquals("Imsak 10 menit lagi", ten?.eventLabel)
        assertEquals("Imsak 5 menit lagi", five?.eventLabel)
        assertEquals("Waktu Imsak", now?.eventLabel)
        assertEquals(AudioCueKind.IMSAK_COUNTDOWN, now?.kind)
        assertEquals(PrayerName.SUBUH, now?.prayer)
    }

    @Test
    fun `silence between countdown points`() {
        assertNull(cueAt(imsak.minusSeconds(19 * 60)))
        assertNull(cueAt(imsak.minusSeconds(15 * 60)))
        assertNull(cueAt(imsak.minusSeconds(6 * 60)))
    }

    @Test
    fun `marker wins over imsak at-time audio`() {
        val marker = AudioMarker(
            slot = AudioMarkerSlot.AZAN_SUBUH,
            assetId = asset20.id,
            enabled = true,
        )
        val cue = AudioEventScheduler.resolve(
            now = imsak,
            zone = zone,
            date = date,
            prayerTimes = mapOf(PrayerName.SUBUH to LocalTime.parse("04:08")),
            events = emptyList(),
            assets = assets,
            markers = listOf(marker),
            imsakSchedule = schedule,
        )

        assertEquals(AudioCueKind.AZAN_MARKER, cue?.kind)
    }

    @Test
    fun `missing imsak asset is skipped`() {
        val cue = AudioEventScheduler.resolve(
            now = imsak,
            zone = zone,
            date = date,
            prayerTimes = prayerTimes,
            events = emptyList(),
            assets = assets - assetNow.id,
            imsakSchedule = schedule,
        )

        assertNull(cue)
    }

    @Test
    fun `no schedule means no imsak cue`() {
        assertNull(cueAt(imsak.minusSeconds(10 * 60), schedule = null))
    }

    private fun cueAt(at: Instant, schedule: ImsakSchedule? = this.schedule): AudioCue? =
        AudioEventScheduler.resolve(
            now = at,
            zone = zone,
            date = date,
            prayerTimes = prayerTimes,
            events = emptyList(),
            assets = assets,
            imsakSchedule = schedule,
        )

    private fun asset(id: String, title: String): MediaAsset = MediaAsset(
        id = id,
        kind = MediaKind.AUDIO,
        title = title,
        sourceType = MediaSourceType.URL,
        url = "https://example.com/$id.mp3",
        durationMs = 60_000,
    )
}
