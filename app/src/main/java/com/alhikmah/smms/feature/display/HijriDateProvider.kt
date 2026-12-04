package com.alhikmah.smms.feature.display

import android.icu.util.IslamicCalendar
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Locale

/**
 * Umm al-Qura Hijri date via Android ICU. The configured offset lets the mosque adjust the
 * displayed date without changing the Gregorian schedule.
 */
object HijriDateProvider {
    private val MONTHS = listOf(
        "Muharram",
        "Safar",
        "Rabiul Awal",
        "Rabiul Akhir",
        "Jumadil Awal",
        "Jumadil Akhir",
        "Rajab",
        "Sya'ban",
        "Ramadan",
        "Syawal",
        "Zulkaidah",
        "Zulhijjah",
    )

    fun format(date: LocalDate, offsetDays: Int): String? =
        runCatching {
            val calendar = IslamicCalendar().apply {
                setCalculationType(IslamicCalendar.CalculationType.ISLAMIC_UMALQURA)
                timeZone = android.icu.util.TimeZone.getTimeZone("UTC")
            }
            calendar.timeInMillis = date.plusDays(offsetDays.toLong())
                .atStartOfDay(ZoneOffset.UTC)
                .toInstant()
                .toEpochMilli()
            val day = calendar.get(IslamicCalendar.DAY_OF_MONTH)
            val month = MONTHS.getOrNull(calendar.get(IslamicCalendar.MONTH))
                ?: return@runCatching null
            val year = calendar.get(IslamicCalendar.YEAR)
            String.format(Locale.forLanguageTag("id-ID"), "%d %s %d H", day, month, year)
        }.getOrNull()
}
