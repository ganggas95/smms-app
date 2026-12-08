package com.alhikmah.smms.domain.model

import java.time.LocalDate

/**
 * Fixed roles for the nightly Tarawih roster. Unlike Friday roles these are not tied to the
 * officer category stored on the officer itself; any active officer can fill any role.
 */
enum class RamadhanRole(val id: String, val label: String) {
    IMAM("IMAM", "Imam"),
    BILAL("BILAL", "Bilal"),
    DOA("DOA", "Do'a"),
    KULTUM("KULTUM", "Kultum/Pidato"),
    ;

    companion object {
        fun fromId(value: String?): RamadhanRole? =
            entries.firstOrNull { it.id.equals(value.orEmpty().trim(), ignoreCase = true) }

        fun fromIdOrThrow(value: String): RamadhanRole =
            fromId(value) ?: throw IllegalArgumentException("Peran Ramadhan tidak dikenal: $value")
    }
}

/**
 * Single-row Ramadhan configuration. The admin enters the date of the first Tarawih night; the
 * first Imsak falls on the following morning and the last Imsak on the morning after the last
 * night. Running text stays active from the first night through the last fasting day.
 */
data class RamadhanConfig(
    val enabled: Boolean = true,
    val firstNightDate: LocalDate? = null,
    val nights: Int = 30,
    val imsakOffsetMinutes: Int = 10,
    val imsak20AssetId: String? = null,
    val imsak10AssetId: String? = null,
    val imsak5AssetId: String? = null,
    val imsakNowAssetId: String? = null,
    val updatedAt: Long = 0L,
) {
    val isConfigured: Boolean get() = firstNightDate != null

    fun isActiveOn(date: LocalDate): Boolean {
        val start = firstNightDate ?: return false
        if (!enabled) return false
        val end = start.plusDays(effectiveNights.toLong())
        return !date.isBefore(start) && !date.isAfter(end)
    }

    fun isImsakDay(date: LocalDate): Boolean {
        val start = firstNightDate ?: return false
        if (!enabled) return false
        val first = start.plusDays(1)
        val last = start.plusDays(effectiveNights.toLong())
        return !date.isBefore(first) && !date.isAfter(last)
    }

    /** Evening dates of the Tarawih nights, Malam 1 first. */
    fun nightDates(): List<LocalDate> {
        val start = firstNightDate ?: return emptyList()
        return (0 until effectiveNights).map { start.plusDays(it.toLong()) }
    }

    fun nightIndex(date: LocalDate): Int? {
        val start = firstNightDate ?: return null
        val index = java.time.temporal.ChronoUnit.DAYS.between(start, date).toInt() + 1
        return index.takeIf { it in 1..effectiveNights }
    }

    val effectiveNights: Int get() = nights.coerceIn(MIN_NIGHTS, MAX_NIGHTS)

    val firstImsakDate: LocalDate? get() = firstNightDate?.plusDays(1)
    val lastImsakDate: LocalDate? get() = firstNightDate?.plusDays(effectiveNights.toLong())
    val lastFastDate: LocalDate? get() = lastImsakDate

    val hasAnyImsakAudio: Boolean
        get() = listOf(imsak20AssetId, imsak10AssetId, imsak5AssetId, imsakNowAssetId)
            .any { !it.isNullOrBlank() }

    companion object {
        const val DEFAULT_ID = "default"
        const val MIN_NIGHTS = 29
        const val MAX_NIGHTS = 30
        const val DEFAULT_NIGHTS = 30
        const val DEFAULT_IMSAK_OFFSET_MINUTES = 10
        const val MIN_IMSAK_OFFSET_MINUTES = 1
        const val MAX_IMSAK_OFFSET_MINUTES = 30
        const val MAX_ASSIGNMENTS = 4 * MAX_NIGHTS
    }
}

data class RamadhanOfficerAssignment(
    val id: String,
    val date: LocalDate,
    val role: RamadhanRole,
    val officerId: String,
)
