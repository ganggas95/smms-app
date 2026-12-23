package com.alhikmah.smms.domain.model

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * One digital banner event ("pengajian"). The banner replaces the physical banner for Islamic
 * occasions such as Isra' Mi'raj, Maulid, or the monthly pengajian.
 *
 * [imagePath] is an internal file path and must never be sent to the API.
 */
data class PengajianEvent(
    val id: String,
    val title: String,
    val date: LocalDate,
    val startTime: LocalTime,
    val endTime: LocalTime,
    val focusMode: Boolean = false,
    val isEnabled: Boolean = true,
    val imageVersion: Long? = null,
    val imagePath: String? = null,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
) {
    val hasImage: Boolean get() = imageVersion != null && imagePath != null

    fun windowStart(zone: ZoneId): Instant = date.atTime(startTime).atZone(zone).toInstant()

    fun windowEnd(zone: ZoneId): Instant = date.atTime(endTime).atZone(zone).toInstant()

    /** The focus window is inclusive at the start and exclusive at the end. */
    fun isRunningAt(now: Instant, zone: ZoneId): Boolean =
        !now.isBefore(windowStart(zone)) && now.isBefore(windowEnd(zone))

    companion object {
        const val MAX_TITLE_LENGTH = 120
    }
}

/**
 * The Android TV screen resolution reported by the app. Used to validate that an uploaded
 * pengajian banner matches the TV exactly.
 */
data class DisplayResolution(
    val width: Int,
    val height: Int,
    val detectedAtMillis: Long? = null,
) {
    val detected: Boolean get() = width > 0 && height > 0

    val label: String get() = "$width×$height"

    companion object {
        val UNKNOWN = DisplayResolution(width = 0, height = 0)
    }
}
