package com.alhikmah.smms.domain.csv

import com.alhikmah.smms.domain.model.PrayerName
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

data class CsvPrayerRow(
    val line: Int,
    val date: LocalDate,
    val prayer: PrayerName,
    val time: LocalTime,
)

data class CsvParseIssue(val line: Int, val message: String)

data class CsvParseResult(
    val rows: List<CsvPrayerRow> = emptyList(),
    val issues: List<CsvParseIssue> = emptyList(),
) {
    val ok: Boolean get() = issues.isEmpty() && rows.isNotEmpty()
}

/**
 * Parser for the documented V1 CSV format:
 * prayer_date,prayer_name,prayer_time
 *
 * Dates are YYYY-MM-DD, times are HH:mm, and at most 1000 data rows are accepted. The parser is
 * deliberately strict and reports every issue so the dashboard can show a useful dry-run report.
 */
object CsvPrayerParser {
    const val MAX_ROWS = 1_000
    const val HEADER = "prayer_date,prayer_name,prayer_time"
    private val TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm")

    fun parse(text: String): CsvParseResult {
        val normalized = text.removePrefix("\uFEFF").replace("\r\n", "\n").replace('\r', '\n')
        val lines = normalized.split('\n')
        if (lines.firstOrNull()?.trim()?.lowercase() != HEADER) {
            return CsvParseResult(
                issues = listOf(CsvParseIssue(1, "Header harus: $HEADER")),
            )
        }

        val rows = mutableListOf<CsvPrayerRow>()
        val issues = mutableListOf<CsvParseIssue>()
        val seen = mutableSetOf<String>()
        var dataRows = 0

        lines.drop(1).forEachIndexed { index, raw ->
            val lineNumber = index + 2
            if (raw.isBlank()) return@forEachIndexed
            dataRows += 1
            if (dataRows > MAX_ROWS) {
                issues += CsvParseIssue(lineNumber, "Maksimal $MAX_ROWS baris data")
                return@forEachIndexed
            }
            val columns = parseCsvLine(raw)
            if (columns == null) {
                issues += CsvParseIssue(lineNumber, "Kolom CSV tidak valid (periksa tanda kutip)")
                return@forEachIndexed
            }
            if (columns.size != 3) {
                issues += CsvParseIssue(lineNumber, "Harus tepat 3 kolom")
                return@forEachIndexed
            }
            val dateText = columns[0].trim()
            val prayerText = columns[1].trim()
            val timeText = columns[2].trim()
            val date = runCatching { LocalDate.parse(dateText) }.getOrNull()
            val prayer = PrayerName.fromId(prayerText)
            val time = runCatching { LocalTime.parse(timeText, TIME_FORMAT) }.getOrNull()
            if (date == null) {
                issues += CsvParseIssue(lineNumber, "Tanggal harus YYYY-MM-DD")
                return@forEachIndexed
            }
            if (prayer == null) {
                issues += CsvParseIssue(lineNumber, "Nama shalat tidak dikenal: $prayerText")
                return@forEachIndexed
            }
            if (time == null) {
                issues += CsvParseIssue(lineNumber, "Waktu harus HH:mm")
                return@forEachIndexed
            }
            val key = "$date:${prayer.id}"
            if (!seen.add(key)) {
                issues += CsvParseIssue(lineNumber, "Duplikat tanggal + shalat")
                return@forEachIndexed
            }
            rows += CsvPrayerRow(lineNumber, date, prayer, time)
        }

        if (rows.isEmpty() && issues.isEmpty()) {
            issues += CsvParseIssue(1, "Tidak ada baris data")
        }
        return CsvParseResult(rows, issues)
    }

    fun toCsv(rows: List<CsvPrayerRow>): String = buildString {
        appendLine(HEADER)
        rows.forEach { row ->
            append(row.date).append(',')
                .append(row.prayer.id).append(',')
                .append(row.time.format(TIME_FORMAT)).append('\n')
        }
    }

    private fun parseCsvLine(line: String): List<String>? {
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var quoted = false
        var index = 0
        while (index < line.length) {
            val char = line[index]
            when {
                char == '"' -> {
                    if (quoted && index + 1 < line.length && line[index + 1] == '"') {
                        current.append('"')
                        index += 1
                    } else {
                        quoted = !quoted
                    }
                }
                char == ',' && !quoted -> {
                    result += current.toString()
                    current.clear()
                }
                else -> current.append(char)
            }
            index += 1
        }
        if (quoted) return null
        result += current.toString()
        return result
    }
}
