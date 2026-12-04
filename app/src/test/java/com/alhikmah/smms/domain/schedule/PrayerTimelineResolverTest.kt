package com.alhikmah.smms.domain.schedule

import com.alhikmah.smms.domain.model.PrayerName
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PrayerTimelineResolverTest {
    private val zone = ZoneId.of("Asia/Makassar")
    private val date = LocalDate.of(2026, 12, 5)
    private val resolver = PrayerTimelineResolver()

    private val times = mapOf(
        PrayerName.SUBUH to LocalTime.parse("04:45"),
        PrayerName.ZUHUR to LocalTime.parse("12:05"),
        PrayerName.ASAR to LocalTime.parse("15:20"),
        PrayerName.MAGRIB to LocalTime.parse("18:05"),
        PrayerName.ISYA to LocalTime.parse("19:15"),
    )

    private val iqamah = IqamahSettings(
        intervals = mapOf(
            PrayerName.SUBUH to 20,
            PrayerName.ZUHUR to 10,
            PrayerName.ASAR to 10,
            PrayerName.MAGRIB to 5,
            PrayerName.ISYA to 10,
        ),
    )

    private fun at(localTime: String): Instant =
        date.atTime(LocalTime.parse(localTime)).atZone(zone).toInstant()

    private fun resolve(now: Instant, schedule: Map<PrayerName, LocalTime> = times): PrayerTimeline =
        resolver.resolve(now, zone, { schedule }, iqamah)

    @Test
    fun `builds five slots with absolute azan and iqamah instants`() {
        val timeline = resolve(at("08:00"))

        assertEquals(5, timeline.slots.size)
        assertEquals(date, timeline.date)
        val subuh = timeline.slots.first { it.prayer == PrayerName.SUBUH }
        assertEquals(at("04:45"), subuh.azan)
        assertEquals(at("05:05"), subuh.iqamah)
        val magrib = timeline.slots.first { it.prayer == PrayerName.MAGRIB }
        assertEquals(at("18:05"), magrib.azan)
        assertEquals(at("18:10"), magrib.iqamah)
        assertTrue(timeline.isComplete)
    }

    @Test
    fun `next prayer is the first event after now`() {
        val timeline = resolve(at("08:00"))

        assertEquals(PrayerName.ZUHUR, timeline.upcoming?.prayer)
        assertEquals(at("12:05"), timeline.upcoming?.azan)
    }

    @Test
    fun `at exact azan time the prayer is still upcoming`() {
        val timeline = resolve(at("12:05"))

        assertEquals(PrayerName.ZUHUR, timeline.upcoming?.prayer)
    }

    @Test
    fun `after isya next prayer is tomorrow subuh`() {
        val timeline = resolve(at("23:00"))

        assertEquals(PrayerName.SUBUH, timeline.upcoming?.prayer)
        assertEquals(date.plusDays(1), timeline.upcoming?.date)
        assertEquals(date.plusDays(1).atTime(4, 45).atZone(zone).toInstant(), timeline.upcoming?.azan)
    }

    @Test
    fun `missing schedule rows are reported and do not invent times`() {
        val partial = mapOf(PrayerName.SUBUH to LocalTime.parse("04:45"))
        val timeline = resolver.resolve(
            at("08:00"),
            zone,
            { day -> if (day == date) partial else emptyMap() },
            iqamah,
        )

        assertEquals(setOf(PrayerName.ZUHUR, PrayerName.ASAR, PrayerName.MAGRIB, PrayerName.ISYA), timeline.missing)
        assertNull(timeline.slots.first { it.prayer == PrayerName.ZUHUR }.azan)
        assertNull(timeline.upcoming)
    }

    @Test
    fun `date override changes only the requested prayer`() {
        val overrides = mapOf((date to PrayerName.SUBUH) to 30)
        val timeline = resolver.resolve(
            at("08:00"),
            zone,
            { times },
            iqamah.copy(overrides = overrides),
        )

        assertEquals(at("05:15"), timeline.slots.first { it.prayer == PrayerName.SUBUH }.iqamah)
        assertEquals(at("12:15"), timeline.slots.first { it.prayer == PrayerName.ZUHUR }.iqamah)
    }

    @Test
    fun `timezone changes the absolute instants of the same wall clock`() {
        val jakarta = ZoneId.of("Asia/Jakarta")
        val makassarTimeline = resolver.resolve(at("08:00"), zone, { times }, iqamah)
        val jakartaTimeline = resolver.resolve(
            date.atTime(8, 0).atZone(jakarta).toInstant(),
            jakarta,
            { times },
            iqamah,
        )

        assertEquals(
            makassarTimeline.slots.first().azan!!.plusSeconds(3600),
            jakartaTimeline.slots.first().azan,
        )
    }

    @Test
    fun `no schedule yields missing slots and no upcoming prayer`() {
        val timeline = resolve(at("08:00"), schedule = emptyMap())

        assertEquals(PrayerName.entries.toSet(), timeline.missing)
        assertNull(timeline.upcoming)
    }
}
