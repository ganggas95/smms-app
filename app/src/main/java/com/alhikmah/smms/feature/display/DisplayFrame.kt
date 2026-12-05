package com.alhikmah.smms.feature.display

import com.alhikmah.smms.domain.display.PrayerPriorityPolicy
import com.alhikmah.smms.domain.display.PriorityMoment
import com.alhikmah.smms.domain.display.PriorityState
import com.alhikmah.smms.domain.display.PriorityThresholds
import com.alhikmah.smms.domain.display.RotationEngine
import com.alhikmah.smms.domain.display.SlideAvailability
import com.alhikmah.smms.domain.display.SlideConfig
import com.alhikmah.smms.domain.display.SlidePlan
import com.alhikmah.smms.domain.model.Announcement
import com.alhikmah.smms.domain.model.DisplayConfig
import com.alhikmah.smms.domain.model.FridayAssignment
import com.alhikmah.smms.domain.model.FridayRole
import com.alhikmah.smms.domain.model.FridayService
import com.alhikmah.smms.domain.model.IqamahOverride
import com.alhikmah.smms.domain.model.IqamahRule
import com.alhikmah.smms.domain.model.MosqueProfile
import com.alhikmah.smms.domain.model.Officer
import com.alhikmah.smms.domain.model.OfficerAssignment
import com.alhikmah.smms.domain.model.PrayerName
import com.alhikmah.smms.domain.model.PrayerSchedule
import com.alhikmah.smms.domain.model.PrayerSource
import com.alhikmah.smms.domain.model.SlideType
import com.alhikmah.smms.domain.schedule.IqamahSettings
import com.alhikmah.smms.domain.schedule.PrayerTimelineResolver
import com.alhikmah.smms.domain.schedule.UpcomingPrayer
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

data class PrayerRow(
    val prayer: PrayerName,
    val time: LocalTime?,
    val isNext: Boolean,
    val isMissing: Boolean,
)

data class OfficerRow(
    val prayer: PrayerName,
    val imam: String?,
    val muazin: String?,
)

data class FridayDisplay(
    val date: LocalDate,
    val topic: String?,
    val roles: Map<FridayRole, String?>,
)

data class AnnouncementDisplay(
    val title: String,
    val content: String,
)

data class DisplayFrame(
    val mosqueName: String = "SMMS",
    val now: ZonedDateTime = ZonedDateTime.now(),
    val hijriDate: String? = null,
    val prayerRows: List<PrayerRow> = emptyList(),
    val nextPrayer: UpcomingPrayer? = null,
    val countdownSeconds: Long? = null,
    val priority: PriorityMoment = PriorityMoment(PriorityState.NORMAL_ROTATION),
    val currentSlide: SlideType = SlideType.PRAYER,
    val officerRows: List<OfficerRow> = emptyList(),
    val fridays: List<FridayDisplay> = emptyList(),
    val announcements: List<AnnouncementDisplay> = emptyList(),
    val missingPrayers: Set<PrayerName> = emptySet(),
    val hasData: Boolean = false,
    val attribution: String? = null,
    val planSignature: String = "",
    val clockWarning: Boolean = false,
) {
    val friday: FridayDisplay? get() = fridays.firstOrNull()
}

/**
 * Pure mapping from stored data to the TV frame. Timers/rotation state stay in the ViewModel.
 */
object DisplayFrameBuilder {
    private const val ATTRIBUTION = "Sumber jadwal: EQuran.id — Bimas Islam Kemenag"

    fun build(
        now: Instant,
        zone: ZoneId,
        profile: MosqueProfile?,
        schedules: List<PrayerSchedule>,
        rules: List<IqamahRule>,
        overrides: List<IqamahOverride>,
        assignments: List<OfficerAssignment>,
        officers: List<Officer>,
        fridayServices: List<FridayService>,
        fridayAssignments: Map<String, List<FridayAssignment>>,
        announcements: List<Announcement>,
        configs: List<DisplayConfig>,
        thresholds: PriorityThresholds,
        rotationElapsedMillis: Long,
        hijriDate: String?,
    ): DisplayFrame {
        val today = now.atZone(zone).toLocalDate()
        val todaySchedules = schedules.filter { it.date == today }
        val scheduleByDate = schedules.groupBy { it.date }
            .mapValues { (_, rows) -> rows.associate { it.prayer to it.time } }
        val iqamah = IqamahSettings(
            intervals = rules.associate { it.prayer to it.intervalMinutes },
            overrides = overrides.associate { (it.date to it.prayer) to it.intervalMinutes },
        )
        val timeline = PrayerTimelineResolver().resolve(
            now = now,
            zone = zone,
            timesForDate = { date -> scheduleByDate[date].orEmpty() },
            iqamah = iqamah,
        )
        val priority = PrayerPriorityPolicy(thresholds).evaluate(now, timeline)

        val activeAnnouncements = announcements
            .filter { it.isVisibleAt(now.toEpochMilli()) }
            .sortedWith(compareByDescending<Announcement> { it.priority }.thenByDescending { it.startAt })
            .take(3)

        val officerNames = officers.associate { it.id to it.name }
        val assignmentByPrayer = assignments.associateBy { it.prayer }
        val officerRows = PrayerName.entries.map { prayer ->
            val assignment = assignmentByPrayer[prayer]
            OfficerRow(
                prayer = prayer,
                imam = assignment?.imamId?.let { officerNames[it] },
                muazin = assignment?.muazinId?.let { officerNames[it] },
            )
        }

        val fridays = fridayServices.map { service ->
            val serviceAssignments = fridayAssignments[service.id].orEmpty()
            FridayDisplay(
                date = service.date,
                topic = service.khutbahTopic,
                roles = FridayRole.entries.associateWith { role ->
                    serviceAssignments.firstOrNull { it.role == role }?.let { officerNames[it.officerId] }
                },
            )
        }

        val availability = SlideAvailability(
            hasOfficers = assignments.any { it.imamId != null || it.muazinId != null },
            hasFriday = fridays.isNotEmpty(),
            hasAnnouncements = activeAnnouncements.isNotEmpty(),
        )
        val plan: SlidePlan = RotationEngine.plan(
            configs = configs.map { SlideConfig(it.slide, it.durationSeconds, it.enabled, it.order) },
            availability = availability,
        )
        val currentSlide = if (priority.isPriority) {
            SlideType.PRAYER
        } else {
            RotationEngine.current(plan, rotationElapsedMillis)?.type ?: SlideType.PRAYER
        }

        val upcoming = timeline.upcoming
        val countdownTarget = if (priority.isPriority) priority.windowEnd else upcoming?.azan
        val countdown = countdownTarget?.let {
            Duration.between(now, it).seconds.coerceAtLeast(0)
        }

        val nextKey = upcoming?.let { it.date to it.prayer }
        val rows = timeline.slots.map { slot ->
            PrayerRow(
                prayer = slot.prayer,
                time = slot.azan?.atZone(zone)?.toLocalTime(),
                isNext = nextKey == (slot.date to slot.prayer),
                isMissing = slot.azan == null,
            )
        }

        return DisplayFrame(
            mosqueName = profile?.name?.takeIf { it.isNotBlank() } ?: "SMMS",
            now = now.atZone(zone),
            hijriDate = hijriDate,
            prayerRows = rows,
            nextPrayer = upcoming,
            countdownSeconds = countdown,
            priority = priority,
            currentSlide = currentSlide,
            officerRows = officerRows,
            fridays = fridays,
            announcements = activeAnnouncements.map { AnnouncementDisplay(it.title, it.content) },
            missingPrayers = timeline.missing,
            hasData = todaySchedules.isNotEmpty(),
            attribution = if (todaySchedules.any { it.source == PrayerSource.SYNC }) ATTRIBUTION else null,
            planSignature = plan.slides.joinToString("|") { "${it.type.id}:${it.durationSeconds}" },
        )
    }
}
