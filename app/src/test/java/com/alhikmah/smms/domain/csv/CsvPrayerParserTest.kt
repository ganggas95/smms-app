package com.alhikmah.smms.domain.csv

import com.alhikmah.smms.domain.model.PrayerName
import java.time.LocalDate
import java.time.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CsvPrayerParserTest {
    private val header = "prayer_date,prayer_name,prayer_time"

    @Test
    fun `parses valid rows and round trips`() {
        val csv = """
            $header
            2026-12-05,SUBUH,04:45
            2026-12-05,ZUHUR,12:05
        """.trimIndent()

        val result = CsvPrayerParser.parse(csv)
        assertTrue(result.ok)
        assertEquals(2, result.rows.size)
        assertEquals(LocalDate.of(2026, 12, 5), result.rows[0].date)
        assertEquals(PrayerName.SUBUH, result.rows[0].prayer)
        assertEquals(LocalTime.parse("04:45"), result.rows[0].time)

        val exported = CsvPrayerParser.toCsv(result.rows)
        assertTrue(exported.startsWith(header))
        assertTrue(exported.contains("2026-12-05,SUBUH,04:45"))
    }

    @Test
    fun `reports header and row errors together`() {
        val badHeader = CsvPrayerParser.parse("date,prayer,time\n2026-12-05,SUBUH,04:45")
        assertFalse(badHeader.ok)
        assertTrue(badHeader.issues.first().message.contains("Header"))

        val result = CsvPrayerParser.parse(
            """
            $header
            2026-12-05,NGAWUR,04:45
            2026-13-01,SUBUH,25:00
            2026-12-06,SUBUH,25:00
            2026-12-05,SUBUH,04:45
            2026-12-05,SUBUH,04:46
            """.trimIndent(),
        )
        assertFalse(result.ok)
        assertEquals(4, result.issues.size)
        assertTrue(result.issues.any { it.message.contains("Nama shalat") })
        assertTrue(result.issues.any { it.message.contains("Tanggal") })
        assertTrue(result.issues.any { it.message.contains("Waktu") })
        assertTrue(result.issues.any { it.message.contains("Duplikat") })
    }

    @Test
    fun `empty data is rejected`() {
        val result = CsvPrayerParser.parse(header)
        assertFalse(result.ok)
        assertTrue(result.issues.single().message.contains("Tidak ada"))
    }

    @Test
    fun `limit is one thousand data rows`() {
        val rows = buildString {
            appendLine(header)
            repeat(CsvPrayerParser.MAX_ROWS + 1) { index ->
                val day = (index % 28) + 1
                appendLine("2026-12-${day.toString().padStart(2, '0')},SUBUH,04:4${index % 10}")
            }
        }
        // Duplicates are reported as well; the important assertion is that the row limit fires.
        val result = CsvPrayerParser.parse(rows)
        assertFalse(result.ok)
        assertTrue(result.issues.any { it.message.contains("Maksimal") })
    }
}
