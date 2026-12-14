package com.alhikmah.smms.domain.display

import com.alhikmah.smms.domain.model.AudioEvent
import com.alhikmah.smms.domain.model.AudioPriorityEvent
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
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AudioPlaylistSchedulerTest {
    private val zone = ZoneId.of("Asia/Makassar")
    private val date = LocalDate.of(2026, 12, 5)
    private val azan = date.atTime(LocalTime.parse("04:45")).atZone(zone).toInstant()
    private val times = mapOf(PrayerName.SUBUH to LocalTime.parse("04:45"))
    private val start = azan.minusSeconds(15 * 60)

    private fun asset(
        id: String,
        title: String = id,
        durationMs: Long = 20_000L,
    ): MediaAsset = MediaAsset(
        id = id,
        kind = MediaKind.AUDIO,
        title = title,
        sourceType = MediaSourceType.URL,
        url = "https://example.com/$id.mp3",
        durationMs = durationMs,
    )

    @Test
    fun `multiple selected assets become a stable playlist in random order`() {
        val assets = mapOf(
            "a" to asset("a", "Audio A"),
            "b" to asset("b", "Audio B"),
            "c" to asset("c", "Audio C"),
        )
        val event = AudioEvent(
            prayer = PrayerName.SUBUH,
            leadMinutes = 15,
            loop = true,
            enabled = true,
            assetIds = listOf("a", "b", "c"),
        )

        val first = resolve(event, assets, start.plusSeconds(1))
        val second = resolve(event, assets, start.plusSeconds(2))

        assertNotNull(first)
        assertEquals(3, first.tracks.size)
        assertEquals("3 audio", first.title)
        assertEquals(first.key, second?.key)
        assertEquals(
            first.tracks.map { it.assetId },
            second?.tracks?.map { it.assetId },
        )
    }

    @Test
    fun `legacy single asset keeps its title and is deduplicated`() {
        val assets = mapOf("a" to asset("a", "Tarhim"), "b" to asset("b"))
        val event = AudioEvent(
            prayer = PrayerName.SUBUH,
            assetId = "a",
            leadMinutes = 15,
            loop = true,
            enabled = true,
            assetIds = listOf("a", "a", "missing", "b"),
        )

        val cue = assertNotNull(resolve(event, assets, start.plusSeconds(1)))

        assertEquals(2, cue.tracks.size)
        assertEquals("2 audio", cue.title)
        assertEquals(setOf("a", "b"), cue.tracks.map { it.assetId }.toSet())
    }

    @Test
    fun `non looping playlist ends after the summed duration`() {
        val assets = mapOf(
            "a" to asset("a"),
            "b" to asset("b"),
            "c" to asset("c"),
        )
        val event = AudioEvent(
            prayer = PrayerName.SUBUH,
            leadMinutes = 15,
            loop = false,
            enabled = true,
            assetIds = listOf("a", "b", "c"),
        )

        assertNotNull(resolve(event, assets, start.plusSeconds(59)))
        assertNull(resolve(event, assets, start.plusSeconds(61)))
    }

    @Test
    fun `looping playlist stays active until azan`() {
        val assets = mapOf(
            "a" to asset("a"),
            "b" to asset("b"),
            "c" to asset("c"),
        )
        val event = AudioEvent(
            prayer = PrayerName.SUBUH,
            leadMinutes = 15,
            loop = true,
            enabled = true,
            assetIds = listOf("a", "b", "c"),
        )

        val cue = assertNotNull(resolve(event, assets, start.plusSeconds(61)))

        assertEquals(azan, cue.stopAt)
        assertTrue(cue.loop)
    }

    @Test
    fun `non looping priority playlist still holds the priority window`() {
        val assets = mapOf(
            "a" to asset("a"),
            "b" to asset("b"),
        )
        val priority = AudioPriorityEvent(
            prayer = PrayerName.SUBUH,
            leadMinutes = 15,
            loop = false,
            enabled = true,
            assetIds = listOf("a", "b"),
        )

        val cue = AudioEventScheduler.resolve(
            now = start.plusSeconds(61),
            zone = zone,
            date = date,
            prayerTimes = times,
            events = emptyList(),
            assets = assets,
            priorityEvents = listOf(priority),
        )

        assertNotNull(cue)
        assertTrue(cue.priority)
        assertEquals(azan, cue.stopAt)
        assertEquals(2, cue.tracks.size)
    }

    @Test
    fun `friday tarhim playlist is active and stops at azan`() {
        val assets = mapOf(
            "a" to asset("a"),
            "b" to asset("b"),
        )
        val friday = LocalDate.of(2026, 12, 4)
        val fridayAzan = friday.atTime(LocalTime.parse("12:05")).atZone(zone).toInstant()
        val config = FridayConfig(
            enabled = true,
            audioEnabled = true,
            audioLeadMinutes = 15,
            audioLoop = true,
            audioAssetIds = listOf("a", "b"),
        )

        val cue = AudioEventScheduler.resolve(
            now = fridayAzan.minusSeconds(5 * 60),
            zone = zone,
            date = friday,
            prayerTimes = mapOf(PrayerName.ZUHUR to LocalTime.parse("12:05")),
            events = emptyList(),
            assets = assets,
            fridayConfig = config,
            isFriday = true,
        )

        assertNotNull(cue)
        assertEquals(AudioCueKind.FRIDAY_AUDIO, cue.kind)
        assertTrue(cue.priority)
        assertEquals(2, cue.tracks.size)
        assertEquals(fridayAzan, cue.stopAt)
    }

    private fun resolve(
        event: AudioEvent,
        assets: Map<String, MediaAsset>,
        now: Instant,
    ): AudioCue? = AudioEventScheduler.resolve(
        now = now,
        zone = zone,
        date = date,
        prayerTimes = times,
        events = listOf(event),
        assets = assets,
    )
}
