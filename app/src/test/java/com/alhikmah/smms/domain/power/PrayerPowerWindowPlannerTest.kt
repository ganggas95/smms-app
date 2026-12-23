package com.alhikmah.smms.domain.power

import com.alhikmah.smms.domain.model.FridayConfig
import com.alhikmah.smms.domain.model.PrayerName
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals

class PrayerPowerWindowPlannerTest {
    private val zone = ZoneId.of("Asia/Makassar")
    private val saturday = LocalDate.of(2026, 12, 5)
    private val friday = LocalDate.of(2026, 12, 4)

    @Test
    fun `normal prayer ends after iqamah hold and recovery`() {
        val azan = saturday.atTime(LocalTime.parse("12:05")).atZone(zone).toInstant()
        val iqamah = azan.plusSeconds(10 * 60L)
        val windows = PrayerPowerWindowPlanner.windows(
            date = saturday,
            zone = zone,
            prayerTimes = mapOf(PrayerName.ZUHUR to LocalTime.parse("12:05")),
            iqamahTimes = mapOf(PrayerName.ZUHUR to iqamah),
            fridayConfig = FridayConfig(),
            thresholds = PowerPrayerThresholds(iqamahMinutes = 5, recoveryMinutes = 5),
        )

        assertEquals(1, windows.size)
        assertEquals(azan, windows.single().start)
        assertEquals(iqamah.plusSeconds(10 * 60L), windows.single().end)
    }

    @Test
    fun `friday zuhur uses khutbah and shalat duration instead of iqamah`() {
        val azan = friday.atTime(LocalTime.parse("12:05")).atZone(zone).toInstant()
        val config = FridayConfig(
            enabled = true,
            azanMinutes = 15,
            khutbahMinutes = 20,
            shalatMinutes = 10,
        )
        val windows = PrayerPowerWindowPlanner.windows(
            date = friday,
            zone = zone,
            prayerTimes = mapOf(PrayerName.ZUHUR to LocalTime.parse("12:05")),
            iqamahTimes = mapOf(PrayerName.ZUHUR to azan.plusSeconds(10 * 60L)),
            fridayConfig = config,
        )

        assertEquals(
            azan.plusSeconds((15 + 20 + 10) * 60L),
            windows.single().end,
        )
    }
}
