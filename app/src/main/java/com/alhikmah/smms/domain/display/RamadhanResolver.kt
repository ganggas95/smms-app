package com.alhikmah.smms.domain.display

import com.alhikmah.smms.domain.model.PrayerName
import com.alhikmah.smms.domain.model.RamadhanConfig
import com.alhikmah.smms.domain.model.RamadhanOfficerAssignment
import com.alhikmah.smms.domain.model.RamadhanRole
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

data class ImsakSchedule(
    val imsakAt: Instant,
    val audio20AssetId: String? = null,
    val audio10AssetId: String? = null,
    val audio5AssetId: String? = null,
    val audioNowAssetId: String? = null,
)

data class RamadhanImsakDisplay(
    val time: LocalTime,
    val countdownTarget: Instant? = null,
)

data class TarawihNightDisplay(
    val date: LocalDate,
    val nightIndex: Int,
    val roles: Map<RamadhanRole, String?>,
) {
    val hasAnyOfficer: Boolean get() = roles.values.any { !it.isNullOrBlank() }
}

data class RamadhanDisplayState(
    val active: Boolean = false,
    val imsak: RamadhanImsakDisplay? = null,
    val imsakSchedule: ImsakSchedule? = null,
    val tarawih: List<TarawihNightDisplay> = emptyList(),
) {
    val hasTarawih: Boolean get() = tarawih.any { it.hasAnyOfficer }
}

/**
 * Pure Ramadhan state resolver. The date anchor is the first Tarawih night; the first Imsak is
 * the following morning and the month ends after the last fasting day.
 */
object RamadhanResolver {
    fun resolve(
        config: RamadhanConfig?,
        today: LocalDate,
        now: Instant,
        zone: ZoneId,
        prayerTimes: Map<PrayerName, LocalTime>,
        auxiliaryImsak: LocalTime?,
        assignments: List<RamadhanOfficerAssignment>,
        officerNames: Map<String, String>,
    ): RamadhanDisplayState {
        if (config == null || !config.enabled || !config.isConfigured) {
            return RamadhanDisplayState()
        }
        val imsakTime = if (config.isImsakDay(today)) {
            auxiliaryImsak ?: prayerTimes[PrayerName.SUBUH]
                ?.minusMinutes(config.imsakOffsetMinutes.toLong())
        } else {
            null
        }
        val imsakAt = imsakTime?.let { today.atTime(it).atZone(zone).toInstant() }
        val countdownTarget = imsakAt?.takeIf { target ->
            !now.isBefore(target.minusSeconds(COUNTDOWN_WINDOW_MINUTES * 60L)) &&
                now.isBefore(target)
        }
        val imsak = if (imsakTime != null) {
            RamadhanImsakDisplay(time = imsakTime, countdownTarget = countdownTarget)
        } else {
            null
        }
        val imsakSchedule = if (imsakAt != null && config.hasAnyImsakAudio) {
            ImsakSchedule(
                imsakAt = imsakAt,
                audio20AssetId = config.imsak20AssetId,
                audio10AssetId = config.imsak10AssetId,
                audio5AssetId = config.imsak5AssetId,
                audioNowAssetId = config.imsakNowAssetId,
            )
        } else {
            null
        }
        val active = config.isActiveOn(today)
        val tarawih = if (active) {
            config.nightDates()
                .filter { !it.isBefore(today) }
                .take(2)
                .mapNotNull { date ->
                    val index = config.nightIndex(date) ?: return@mapNotNull null
                    TarawihNightDisplay(
                        date = date,
                        nightIndex = index,
                        roles = RamadhanRole.entries.associateWith { role ->
                            assignments
                                .firstOrNull { it.date == date && it.role == role }
                                ?.let { officerNames[it.officerId] }
                        },
                    )
                }
        } else {
            emptyList()
        }
        return RamadhanDisplayState(
            active = active,
            imsak = imsak,
            imsakSchedule = imsakSchedule,
            tarawih = tarawih,
        )
    }

    const val COUNTDOWN_WINDOW_MINUTES = 20
}
