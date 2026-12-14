package com.alhikmah.smms.domain.display

import com.alhikmah.smms.domain.model.AudioEvent
import com.alhikmah.smms.domain.model.AudioPriorityEvent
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
    fun `priority audio replaces a main cue that is already playing`() {
        val azan = date.atTime(LocalTime.parse("04:45")).atZone(zone).toInstant()
        val times = mapOf(PrayerName.SUBUH to LocalTime.parse("04:45"))
        val quran = asset.copy(
            id = "quran",
            title = "Qur'an",
            durationMs = 3_600_000,
        )
        val tarhim = asset.copy(
            id = "tarhim",
            title = "Tarhim",
            durationMs = 300_000,
        )
        val main = AudioEvent(PrayerName.SUBUH, quran.id, 60, loop = true, enabled = true)
        val priority = AudioPriorityEvent(PrayerName.SUBUH, tarhim.id, 15, loop = true, enabled = true)
        val assets = mapOf(quran.id to quran, tarhim.id to tarhim)
        val beforePriority = AudioEventScheduler.resolve(
            azan.minusSeconds(20 * 60), zone, date, times, listOf(main), assets, listOf(priority),
        )
        val afterPriority = AudioEventScheduler.resolve(
            azan.minusSeconds(10 * 60), zone, date, times, listOf(main), assets, listOf(priority),
        )

        assertEquals("Qur'an", beforePriority?.title)
        assertEquals(false, beforePriority?.priority)
        assertEquals("Tarhim", afterPriority?.title)
        assertEquals(true, afterPriority?.priority)
        assertTrue(afterPriority?.key?.contains(":PRIORITY:") == true)

        val lateMain = AudioEvent(PrayerName.SUBUH, quran.id, 5, loop = true, enabled = true)
        assertEquals("Tarhim", AudioEventScheduler.resolve(
            azan.minusSeconds(15 * 60), zone, date, times, listOf(lateMain), assets, listOf(priority),
        )?.title)
        assertNull(AudioEventScheduler.resolve(
            azan, zone, date, times, listOf(main), assets, listOf(priority),
        ))
    }

    @Test
    fun `priority audio falls back to main when disabled or missing`() {
        val azan = date.atTime(LocalTime.parse("04:45")).atZone(zone).toInstant()
        val times = mapOf(PrayerName.SUBUH to LocalTime.parse("04:45"))
        val main = AudioEvent(PrayerName.SUBUH, asset.id, 60, loop = true, enabled = true)
        val disabled = AudioPriorityEvent(PrayerName.SUBUH, asset.id, 15, enabled = false)
        val missing = AudioPriorityEvent(PrayerName.SUBUH, "missing", 15, enabled = true)
        val now = azan.minusSeconds(10 * 60)

        assertEquals("Tarhim", AudioEventScheduler.resolve(
            now, zone, date, times, listOf(main), mapOf(asset.id to asset), listOf(disabled),
        )?.title)
        assertEquals("Tarhim", AudioEventScheduler.resolve(
            now, zone, date, times, listOf(main), mapOf(asset.id to asset), listOf(missing),
        )?.title)
    }

    @Test
    fun `non looping priority keeps the priority window until azan`() {
        val azan = date.atTime(LocalTime.parse("04:45")).atZone(zone).toInstant()
        val times = mapOf(PrayerName.SUBUH to LocalTime.parse("04:45"))
        val main = AudioEvent(PrayerName.SUBUH, asset.id, 60, loop = true, enabled = true)
        val shortAsset = asset.copy(id = "short", durationMs = 60_000)
        val shortPriority = AudioPriorityEvent(
            prayer = PrayerName.SUBUH,
            assetId = shortAsset.id,
            leadMinutes = 15,
            loop = false,
            enabled = true,
        )
        val assets = mapOf(asset.id to asset, shortAsset.id to shortAsset)
        val priorityStart = azan.minusSeconds(15 * 60)
        val during = AudioEventScheduler.resolve(
            priorityStart.plusSeconds(30), zone, date, times, listOf(main), assets,
            listOf(shortPriority),
        )
        val after = AudioEventScheduler.resolve(
            priorityStart.plusSeconds(61), zone, date, times, listOf(main), assets,
            listOf(shortPriority),
        )

        assertEquals(true, during?.priority)
        assertEquals(true, after?.priority)
        assertEquals(shortAsset.title, after?.title)
    }

    @Test
    fun `priority and main use different cue keys for the same asset`() {
        val azan = date.atTime(LocalTime.parse("04:45")).atZone(zone).toInstant()
        val times = mapOf(PrayerName.SUBUH to LocalTime.parse("04:45"))
        val main = AudioEvent(PrayerName.SUBUH, asset.id, 60, loop = true, enabled = true)
        val priority = AudioPriorityEvent(PrayerName.SUBUH, asset.id, 15, loop = true, enabled = true)
        val now = azan.minusSeconds(10 * 60)

        val selected = AudioEventScheduler.resolve(
            now, zone, date, times, listOf(main), mapOf(asset.id to asset), listOf(priority),
        )
        val mainOnly = AudioEventScheduler.resolve(
            now, zone, date, times, listOf(main), mapOf(asset.id to asset), emptyList(),
        )

        assertTrue(selected?.key != mainOnly?.key)
        assertTrue(selected?.key?.contains(":PRIORITY:") == true)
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

    @Test
    fun `ticker content marks the Arabic original and source as bold`() {
        val items = listOf(
            InspirationItem(
                id = "quran-1",
                category = InspirationCategory.QURAN,
                arabicText = "إِنَّ مَعَ الْعُسْرِ يُسْرًا",
                text = "Sesungguhnya bersama kesulitan ada kemudahan.",
                source = "QS. Al-Insyirah: 6",
                sortOrder = 1,
            ),
        )

        val content = requireNotNull(InspirationFormatter.tickerContent(items))
        val boldTexts = content.boldRanges.map { content.text.substring(it) }

        assertTrue(boldTexts.contains("إِنَّ مَعَ الْعُسْرِ يُسْرًا"))
        assertTrue(boldTexts.contains("QS. Al-Insyirah: 6"))
        assertEquals(InspirationFormatter.ticker(items), content.text)
    }

    @Test
    fun `daily running text picks exactly three stable items with category variety`() {
        val items = InspirationCategory.entries.flatMapIndexed { categoryIndex, category ->
            (1..3).map { index ->
                InspirationItem(
                    id = "${category.id}-$index",
                    category = category,
                    text = "${category.label} nomor $index",
                    sortOrder = categoryIndex * 10 + index,
                )
            }
        }

        val first = InspirationFormatter.ticker(items, seed = 42L)
        val second = InspirationFormatter.ticker(items, seed = 42L)
        val selected = items.filter { first?.contains(it.text) == true }

        assertEquals(first, second)
        assertEquals(3, selected.size)
        assertEquals(InspirationCategory.entries.toSet(), selected.map { it.category }.toSet())
    }

    @Test
    fun `daily running text shows all items when fewer than three exist`() {
        val items = listOf(
            InspirationItem(
                id = "one",
                category = InspirationCategory.QUOTE,
                text = "Hanya satu",
            ),
            InspirationItem(
                id = "two",
                category = InspirationCategory.HADITH,
                text = "Hanya dua",
                sortOrder = 2,
            ),
        )

        val ticker = InspirationFormatter.ticker(items, seed = 7L)

        assertTrue(ticker?.contains("Hanya satu") == true)
        assertTrue(ticker?.contains("Hanya dua") == true)
    }

    @Test
    fun `friday only running text is filtered outside friday`() {
        val items = listOf(
            InspirationItem(
                id = "normal",
                category = InspirationCategory.QUOTE,
                text = "Setiap hari",
            ),
            InspirationItem(
                id = "friday",
                category = InspirationCategory.QUOTE,
                text = "Hanya Jumat",
                fridayOnly = true,
            ),
        )

        val weekday = InspirationFormatter.ticker(items, isFriday = false)
        val friday = InspirationFormatter.ticker(items, isFriday = true)

        assertTrue(weekday?.contains("Setiap hari") == true)
        assertTrue(weekday?.contains("Hanya Jumat") == false)
        assertTrue(friday?.contains("Setiap hari") == true)
        assertTrue(friday?.contains("Hanya Jumat") == true)
    }

    @Test
    fun `ramadhan only running text is filtered outside ramadhan`() {
        val items = listOf(
            InspirationItem(
                id = "normal",
                category = InspirationCategory.QUOTE,
                text = "Setiap hari",
            ),
            InspirationItem(
                id = "ramadhan",
                category = InspirationCategory.QUOTE,
                text = "Hanya Ramadhan",
                ramadhanOnly = true,
            ),
        )

        val normal = InspirationFormatter.ticker(items, isRamadhan = false)
        val ramadhan = InspirationFormatter.ticker(items, isRamadhan = true)

        assertTrue(normal?.contains("Setiap hari") == true)
        assertTrue(normal?.contains("Hanya Ramadhan") == false)
        assertTrue(ramadhan?.contains("Setiap hari") == true)
        assertTrue(ramadhan?.contains("Hanya Ramadhan") == true)
    }
}
