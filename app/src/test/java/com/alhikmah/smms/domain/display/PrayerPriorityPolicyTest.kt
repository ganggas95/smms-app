package com.alhikmah.smms.domain.display

import com.alhikmah.smms.domain.model.FridayConfig
import com.alhikmah.smms.domain.model.PrayerName
import com.alhikmah.smms.domain.schedule.IqamahSettings
import com.alhikmah.smms.domain.schedule.PrayerTimeline
import com.alhikmah.smms.domain.schedule.PrayerTimelineResolver
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PrayerPriorityPolicyTest {
    private val zone = ZoneId.of("Asia/Makassar")
    private val date = LocalDate.of(2026, 12, 5)
    private val resolver = PrayerTimelineResolver()
    private val policy = PrayerPriorityPolicy()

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

    private fun timeline(now: Instant): PrayerTimeline =
        resolver.resolve(now, zone, { times }, iqamah)

    private fun moment(localTime: String): PriorityMoment =
        policy.evaluate(at(localTime), timeline(at(localTime)))

    @Test
    fun `normal rotation outside prayer windows`() {
        val moment = moment("09:00")

        assertEquals(PriorityState.NORMAL_ROTATION, moment.state)
        assertFalse(moment.isPriority)
        assertEquals(PrayerName.ZUHUR, moment.upcoming?.prayer)
    }

    @Test
    fun `pre azan starts ten minutes before azan`() {
        val before = moment("04:34")
        val start = moment("04:35")

        assertEquals(PriorityState.NORMAL_ROTATION, before.state)
        assertEquals(PriorityState.PRE_AZAN, start.state)
        assertEquals(PrayerName.SUBUH, start.prayer)
        assertEquals(at("04:45"), start.windowEnd)
    }

    @Test
    fun `azan time starts exactly at azan`() {
        val moment = moment("04:45")

        assertEquals(PriorityState.AZAN_TIME, moment.state)
        assertEquals(at("04:47"), moment.windowEnd)
    }

    @Test
    fun `pre iqamah fills the waiting interval`() {
        val moment = moment("05:00")

        assertEquals(PriorityState.PRE_IQAMAH, moment.state)
        assertEquals(at("05:05"), moment.windowEnd)
    }

    @Test
    fun `iqamah time follows iqamah instant`() {
        val moment = moment("05:05")

        assertEquals(PriorityState.IQAMAH_TIME, moment.state)
        assertEquals(at("05:10"), moment.windowEnd)
    }

    @Test
    fun `recovery then normal rotation`() {
        val recovery = moment("05:11")
        val normal = moment("05:15")

        assertEquals(PriorityState.RECOVERY, recovery.state)
        assertEquals(PriorityState.NORMAL_ROTATION, normal.state)
    }

    @Test
    fun `custom thresholds are respected`() {
        val custom = PrayerPriorityPolicy(
            PriorityThresholds(
                preAzanMinutes = 20,
                azanMinutes = 1,
                iqamahMinutes = 7,
                recoveryMinutes = 3,
            ),
        )
        val now = at("04:25")
        val moment = custom.evaluate(now, timeline(now))

        assertEquals(PriorityState.PRE_AZAN, moment.state)
        assertEquals(at("04:45"), moment.windowEnd)
    }

    @Test
    fun `missing schedule keeps normal rotation`() {
        val now = at("04:35")
        val timeline = resolver.resolve(now, zone, { emptyMap() }, iqamah)

        val moment = policy.evaluate(now, timeline)

        assertEquals(PriorityState.NORMAL_ROTATION, moment.state)
        assertTrue(moment.upcoming == null)
    }

    @Test
    fun `next day subuh pre azan is evaluated after midnight`() {
        val now = date.plusDays(1).atTime(4, 40).atZone(zone).toInstant()
        val moment = policy.evaluate(now, timeline(now))

        assertEquals(PriorityState.PRE_AZAN, moment.state)
        assertEquals(PrayerName.SUBUH, moment.prayer)
        assertEquals(date.plusDays(1), moment.prayerDate)
    }
}

class FridayPriorityPolicyTest {
    private val zone = ZoneId.of("Asia/Makassar")
    private val friday = LocalDate.of(2026, 12, 4)
    private val resolver = PrayerTimelineResolver()
    private val policy = PrayerPriorityPolicy()
    private val times = mapOf(
        PrayerName.SUBUH to LocalTime.parse("04:45"),
        PrayerName.ZUHUR to LocalTime.parse("12:05"),
        PrayerName.ASAR to LocalTime.parse("15:20"),
        PrayerName.MAGRIB to LocalTime.parse("18:05"),
        PrayerName.ISYA to LocalTime.parse("19:15"),
    )
    private val iqamah = IqamahSettings(
        intervals = mapOf(PrayerName.ZUHUR to 10),
    )
    private val config = FridayConfig(
        enabled = true,
        preAzanSeconds = 60,
        azanMinutes = 15,
        khutbahMinutes = 20,
        shalatMinutes = 10,
    )

    private fun moment(time: String, cfg: FridayConfig = config): PriorityMoment {
        val now = friday.atTime(LocalTime.parse(time)).atZone(zone).toInstant()
        val timeline = resolver.resolve(now, zone, { times }, iqamah)
        return policy.evaluate(now, timeline, cfg)
    }

    @Test
    fun `friday runs pre azan, 15 minute azan, khutbah, then shalat`() {
        assertEquals(PriorityState.NORMAL_ROTATION, moment("12:00").state)
        assertEquals(PriorityState.PRE_AZAN, moment("12:04").state)
        assertEquals(PriorityState.AZAN_TIME, moment("12:05").state)
        assertEquals(PriorityState.AZAN_TIME, moment("12:08").state)
        assertEquals(PriorityState.AZAN_TIME, moment("12:19").state)

        val khutbah = moment("12:20")
        assertEquals(PriorityState.FRIDAY_KHUTBAH, khutbah.state)
        assertTrue(khutbah.friday)
        assertEquals(PrayerName.ZUHUR, khutbah.prayer)
        assertEquals(PriorityState.FRIDAY_KHUTBAH, moment("12:39").state)
        assertEquals(PriorityState.FRIDAY_SHALAT, moment("12:40").state)
        assertEquals(PriorityState.FRIDAY_SHALAT, moment("12:49").state)
        assertEquals(PriorityState.NORMAL_ROTATION, moment("12:50").state)
    }

    @Test
    fun `friday pre azan honors its configured seconds`() {
        val shortPre = config.copy(preAzanSeconds = 30)
        val now = friday.atTime(LocalTime.parse("12:04:29")).atZone(zone).toInstant()
        val timeline = resolver.resolve(now, zone, { times }, iqamah)
        assertEquals(PriorityState.NORMAL_ROTATION, policy.evaluate(now, timeline, shortPre).state)
        val atStart = friday.atTime(LocalTime.parse("12:04:30")).atZone(zone).toInstant()
        val startTimeline = resolver.resolve(atStart, zone, { times }, iqamah)
        assertEquals(PriorityState.PRE_AZAN, policy.evaluate(atStart, startTimeline, shortPre).state)
    }

    @Test
    fun `disabling friday mode restores normal iqamah flow`() {
        val moment = moment("12:08", config.copy(enabled = false))

        assertEquals(PriorityState.PRE_IQAMAH, moment.state)
        assertFalse(moment.friday)
    }

    @Test
    fun `friday phases do not apply on another weekday`() {
        val saturday = friday.plusDays(1)
        val now = saturday.atTime(12, 8).atZone(zone).toInstant()
        val timeline = resolver.resolve(now, zone, { times }, iqamah)

        assertEquals(PriorityState.PRE_IQAMAH, policy.evaluate(now, timeline, config).state)
    }
}
