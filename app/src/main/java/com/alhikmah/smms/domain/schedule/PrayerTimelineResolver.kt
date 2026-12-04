package com.alhikmah.smms.domain.schedule

import com.alhikmah.smms.domain.model.PrayerName
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

data class IqamahSettings(
    val intervals: Map<PrayerName, Int> = emptyMap(),
    val overrides: Map<Pair<LocalDate, PrayerName>, Int> = emptyMap(),
) {
    fun intervalFor(date: LocalDate, prayer: PrayerName): Int =
        overrides[date to prayer] ?: intervals[prayer] ?: 0
}

data class PrayerSlot(
    val prayer: PrayerName,
    val date: LocalDate,
    val azan: Instant?,
    val iqamah: Instant?,
)

data class UpcomingPrayer(
    val prayer: PrayerName,
    val date: LocalDate,
    val azan: Instant,
    val iqamah: Instant,
)

data class PrayerTimeline(
    val date: LocalDate,
    val zone: ZoneId,
    val slots: List<PrayerSlot>,
    val upcoming: UpcomingPrayer?,
    val events: List<UpcomingPrayer>,
    val missing: Set<PrayerName>,
) {
    val isComplete: Boolean get() = missing.isEmpty()
}

/**
 * Pure resolver for the five daily prayers. It receives a schedule lookup instead of repositories
 * so it can be tested with fixed clocks and arbitrary dates.
 */
class PrayerTimelineResolver {
    fun resolve(
        now: Instant,
        zone: ZoneId,
        timesForDate: (LocalDate) -> Map<PrayerName, LocalTime>,
        iqamah: IqamahSettings,
    ): PrayerTimeline {
        val today = now.atZone(zone).toLocalDate()
        val slots = PrayerName.entries.map { prayer ->
            val time = timesForDate(today)[prayer]
            if (time == null) {
                PrayerSlot(prayer = prayer, date = today, azan = null, iqamah = null)
            } else {
                val azan = today.atTime(time).atZone(zone).toInstant()
                PrayerSlot(
                    prayer = prayer,
                    date = today,
                    azan = azan,
                    iqamah = azan.plusSeconds(iqamah.intervalFor(today, prayer) * 60L),
                )
            }
        }

        val todayEvents = slots.mapNotNull { slot ->
            val azan = slot.azan ?: return@mapNotNull null
            UpcomingPrayer(
                prayer = slot.prayer,
                date = slot.date,
                azan = azan,
                iqamah = slot.iqamah ?: azan,
            )
        }

        val tomorrow = today.plusDays(1)
        val tomorrowEvents = PrayerName.entries.mapNotNull { prayer ->
            val time = timesForDate(tomorrow)[prayer] ?: return@mapNotNull null
            val azan = tomorrow.atTime(time).atZone(zone).toInstant()
            UpcomingPrayer(
                prayer = prayer,
                date = tomorrow,
                azan = azan,
                iqamah = azan.plusSeconds(iqamah.intervalFor(tomorrow, prayer) * 60L),
            )
        }

        val events = (todayEvents + tomorrowEvents).sortedBy { it.azan }
        val upcoming = events.firstOrNull { !it.azan.isBefore(now) }
        return PrayerTimeline(
            date = today,
            zone = zone,
            slots = slots,
            upcoming = upcoming,
            events = events,
            missing = slots.filter { it.azan == null }.map { it.prayer }.toSet(),
        )
    }
}
