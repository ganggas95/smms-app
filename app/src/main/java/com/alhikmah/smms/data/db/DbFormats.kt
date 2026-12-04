package com.alhikmah.smms.data.db

import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

object DbFormats {
    private val TIME_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

    fun formatDate(date: LocalDate): String = date.toString()

    fun parseDate(value: String): LocalDate = LocalDate.parse(value)

    fun formatTime(time: LocalTime): String = time.format(TIME_FORMAT)

    fun parseTime(value: String): LocalTime = LocalTime.parse(value)
}
