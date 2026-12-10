package com.alhikmah.smms.feature.display

import com.alhikmah.smms.domain.display.PriorityState
import com.alhikmah.smms.domain.model.AuxiliaryTimeName
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import kotlin.comparisons.nullsLast

/**
 * Mode label shown in the hero template's status chip. Derived from the same frame the rest of the
 * display uses so the chip never claims a mode the TV is not actually in.
 */
internal enum class DisplayModeChip(val label: String) {
    NORMAL("Mode Normal"),
    MUADZIN("Mode Muadzin"),
    AZAN("Mode Azan"),
    IQAMAH("Mode Iqamah"),
    SHALAT("Mode Shalat"),
    KHUTBAH("Mode Khutbah"),
    JUMAT("Mode Jumat"),
    RAMADHAN("Mode Ramadhan"),
}

internal data class PrayerStripEntry(
    val key: String,
    val label: String,
    val time: LocalTime?,
    val isNext: Boolean = false,
    val isTomorrow: Boolean = false,
)

/**
 * Pure component policy for the full-bleed "Sinematik" template. Keeping this outside Compose
 * makes the chip, banner and bottom strip rules testable with fixed frames.
 */
internal object DisplayTemplatePolicy {
    fun modeChip(frame: DisplayFrame): DisplayModeChip = when (frame.priority.state) {
        PriorityState.PRE_AZAN,
        PriorityState.AZAN_TIME,
        -> if (frame.priority.friday) DisplayModeChip.JUMAT else DisplayModeChip.AZAN

        PriorityState.PRE_IQAMAH,
        PriorityState.IQAMAH_TIME,
        -> DisplayModeChip.IQAMAH

        PriorityState.RECOVERY -> DisplayModeChip.SHALAT
        PriorityState.FRIDAY_KHUTBAH -> DisplayModeChip.KHUTBAH
        PriorityState.FRIDAY_SHALAT -> DisplayModeChip.JUMAT

        PriorityState.NORMAL_ROTATION -> when {
            frame.isFriday -> DisplayModeChip.JUMAT
            frame.ramadhan.active -> DisplayModeChip.RAMADHAN
            frame.audioCue != null -> DisplayModeChip.MUADZIN
            else -> DisplayModeChip.NORMAL
        }
    }

    /**
     * Red info pill above the prayer strip. Active announcements always win; otherwise show the
     * nearest upcoming Friday with a day count. No new event/calendar data is required.
     */
    fun eventBanner(frame: DisplayFrame): String? {
        val announcement = frame.announcements
            .firstOrNull()
            ?.title
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
        if (announcement != null) return announcement

        val today = frame.now.toLocalDate()
        val friday = frame.fridays
            .firstOrNull { !it.date.isBefore(today) }
            ?: return null
        val days = ChronoUnit.DAYS.between(today, friday.date)
        val topic = friday.topic?.trim()?.takeIf { it.isNotEmpty() } ?: "Khutbah Jumat"
        val whenText = when (days) {
            0L -> "Jumat hari ini"
            1L -> "Jumat besok"
            else -> "$days hari menuju Jumat"
        }
        return "$whenText · $topic"
    }

    /**
     * Merges the five prayers with enabled auxiliary times and the Ramadhan Imsak into one
     * chronological bottom strip. When the next prayer is after midnight, the Subuh entry is
     * replaced with tomorrow's time so the strip keeps a live highlight after Isya.
     */
    fun prayerStrip(frame: DisplayFrame): List<PrayerStripEntry> {
        val hasRamadhanImsak = frame.ramadhan.imsak != null
        val entries = buildList {
            frame.prayerRows.forEach { row ->
                add(
                    PrayerStripEntry(
                        key = "prayer:${row.prayer.id}",
                        label = row.prayer.label,
                        time = row.time,
                    ),
                )
            }
            frame.auxiliaryRows.forEach { row ->
                if (hasRamadhanImsak && row.name == AuxiliaryTimeName.IMSAK) return@forEach
                add(
                    PrayerStripEntry(
                        key = "aux:${row.name.id}",
                        label = row.name.label,
                        time = row.time,
                    ),
                )
            }
            frame.ramadhan.imsak?.let { imsak ->
                add(
                    PrayerStripEntry(
                        key = "aux:${AuxiliaryTimeName.IMSAK.id}",
                        label = AuxiliaryTimeName.IMSAK.label,
                        time = imsak.time,
                    ),
                )
            }
        }

        val next = frame.nextPrayer
        val today = frame.now.toLocalDate()
        val nextIsAfterToday = next != null && next.date.isAfter(today)
        val nextIsTomorrow = next != null && next.date == today.plusDays(1)
        val nextTime = if (nextIsAfterToday) {
            next?.azan?.atZone(frame.now.zone)?.toLocalTime()
        } else {
            null
        }

        return entries
            .map { entry ->
                val isNext = next != null && entry.key == "prayer:${next.prayer.id}"
                entry.copy(
                    time = if (isNext && nextTime != null) nextTime else entry.time,
                    isNext = isNext,
                    isTomorrow = isNext && nextIsTomorrow,
                )
            }
            .sortedWith(compareBy(nullsLast()) { it.time })
    }
}
