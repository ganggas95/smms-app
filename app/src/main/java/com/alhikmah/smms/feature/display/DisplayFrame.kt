package com.alhikmah.smms.feature.display

import androidx.compose.runtime.Immutable
import com.alhikmah.smms.domain.display.AudioCue
import com.alhikmah.smms.domain.display.CountdownWordingConfig
import com.alhikmah.smms.domain.display.InspirationFormatter
import com.alhikmah.smms.domain.display.LowPowerPolicy
import com.alhikmah.smms.domain.display.MediaSlideSelector
import com.alhikmah.smms.domain.display.PengajianDisplayState
import com.alhikmah.smms.domain.media.MediaDisplay
import com.alhikmah.smms.domain.display.PrayerPriorityPolicy
import com.alhikmah.smms.domain.display.PriorityMoment
import com.alhikmah.smms.domain.display.PriorityState
import com.alhikmah.smms.domain.display.PriorityThresholds
import com.alhikmah.smms.domain.display.RamadhanDisplayState
import com.alhikmah.smms.domain.display.RotationEngine
import com.alhikmah.smms.domain.display.SlideAvailability
import com.alhikmah.smms.domain.display.SlideConfig
import com.alhikmah.smms.domain.display.SlidePlan
import com.alhikmah.smms.domain.model.Announcement
import com.alhikmah.smms.domain.model.AuxiliaryTime
import com.alhikmah.smms.domain.model.AuxiliaryTimeName
import com.alhikmah.smms.domain.model.FridayConfig
import com.alhikmah.smms.domain.model.InspirationItem
import com.alhikmah.smms.domain.model.LowPowerConfig
import com.alhikmah.smms.domain.model.LowPowerState
import com.alhikmah.smms.domain.model.DisplayConfig
import com.alhikmah.smms.domain.model.FridayAssignment
import com.alhikmah.smms.domain.model.FridayRole
import com.alhikmah.smms.domain.model.FridayService
import com.alhikmah.smms.domain.model.IqamahOverride
import com.alhikmah.smms.domain.model.IqamahRule
import com.alhikmah.smms.domain.model.MosqueProfile
import com.alhikmah.smms.domain.model.Officer
import com.alhikmah.smms.domain.model.OfficerAssignment
import com.alhikmah.smms.domain.model.MediaPresentation
import com.alhikmah.smms.domain.model.PrayerName
import com.alhikmah.smms.domain.model.PrayerSchedule
import com.alhikmah.smms.domain.model.PrayerSource
import com.alhikmah.smms.domain.model.MediaSlide
import com.alhikmah.smms.domain.model.SlideType
import com.alhikmah.smms.domain.schedule.IqamahSettings
import com.alhikmah.smms.domain.schedule.PrayerTimelineResolver
import com.alhikmah.smms.domain.schedule.UpcomingPrayer
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

@Immutable
data class DisplayClockState(
    val now: ZonedDateTime = ZonedDateTime.now(),
    val countdownSeconds: Long? = null,
)

@Immutable
data class PrayerRow(
    val prayer: PrayerName,
    val time: LocalTime?,
    val isNext: Boolean,
    val isMissing: Boolean,
)

@Immutable
data class AuxiliaryRow(
    val name: AuxiliaryTimeName,
    val time: LocalTime,
)

@Immutable
data class OfficerRow(
    val prayer: PrayerName,
    val imam: String?,
    val muazin: String?,
)

@Immutable
data class FridayDisplay(
    val date: LocalDate,
    val topic: String?,
    val roles: Map<FridayRole, String?>,
)

@Immutable
data class AnnouncementDisplay(
    val title: String,
    val content: String,
)


@Immutable
data class DisplayFrame(
    val mosqueName: String = "SMMS",
    val mosqueAddress: String? = null,
    val logoPath: String? = null,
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
    val runningText: String? = null,
    val runningTextBoldRanges: List<IntRange> = emptyList(),
    val media: MediaDisplay? = null,
    val audioCue: AudioCue? = null,
    val missingPrayers: Set<PrayerName> = emptySet(),
    val auxiliaryRows: List<AuxiliaryRow> = emptyList(),
    val isFriday: Boolean = false,
    val lowPower: LowPowerState = LowPowerState(),
    val ramadhan: RamadhanDisplayState = RamadhanDisplayState(),
    val pengajian: PengajianDisplayState = PengajianDisplayState(),
    val countdownWording: CountdownWordingConfig = CountdownWordingConfig.DEFAULT,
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
        inspirations: List<InspirationItem>,
        mediaSlides: List<MediaSlide>,
        mediaAssets: Map<String, com.alhikmah.smms.domain.model.MediaAsset>,
        audioCue: AudioCue?,
        configs: List<DisplayConfig>,
        thresholds: PriorityThresholds,
        rotationElapsedMillis: Long,
        hijriDate: String?,
        auxiliaryTimes: List<AuxiliaryTime> = emptyList(),
        enabledAuxiliary: Set<AuxiliaryTimeName> = emptySet(),
        fridayConfig: FridayConfig = FridayConfig(),
        lowPowerConfig: LowPowerConfig = LowPowerConfig(),
        existingFilePaths: Set<String>? = null,
        ramadhan: RamadhanDisplayState = RamadhanDisplayState(),
        pengajian: PengajianDisplayState = PengajianDisplayState(),
        countdownWording: CountdownWordingConfig = CountdownWordingConfig.DEFAULT,
        clockTrusted: Boolean = true,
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
        val isFriday = today.dayOfWeek == DayOfWeek.FRIDAY
        val lowPower = LowPowerPolicy.evaluate(now, zone, lowPowerConfig)
        val priority = PrayerPriorityPolicy(thresholds).evaluate(now, timeline, fridayConfig)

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

        val activeMedia = MediaSlideSelector.active(mediaSlides, mediaAssets, now, existingFilePaths)
        val mediaConfig = configs.firstOrNull { it.slide == SlideType.MEDIA }
        val media = activeMedia?.takeIf { mediaConfig?.enabled == true }?.let { active ->
            MediaDisplay(
                title = active.slide.title,
                source = active.source,
                youtube = active.youtube,
                file = active.file,
                presentation = active.slide.presentation,
                durationSeconds = active.slide.durationSeconds,
            )
        }
        val planConfigs = configs.map { config ->
            if (config.slide == SlideType.MEDIA && activeMedia != null) {
                config.copy(durationSeconds = activeMedia.slide.durationSeconds)
            } else {
                config
            }
        }
        val availability = SlideAvailability(
            hasOfficers = assignments.any { it.imamId != null || it.muazinId != null },
            hasFriday = fridays.isNotEmpty(),
            hasTarawih = ramadhan.hasTarawih,
            hasAnnouncements = activeAnnouncements.isNotEmpty(),
            hasMedia = media != null,
            hasPengajian = pengajian.banner != null,
        )
        val plan: SlidePlan = RotationEngine.plan(
            configs = planConfigs.map { SlideConfig(it.slide, it.durationSeconds, it.enabled, it.order) },
            availability = availability,
        )
        val currentSlide = when {
            // The pengajian focus is the strongest override: it beats the prayer focus screens,
            // night low power, media takeover, and the normal rotation.
            pengajian.focusActive && pengajian.banner != null -> SlideType.PENGAJIAN
            priority.isPriority -> SlideType.PRAYER
            lowPower.active -> SlideType.PRAYER
            media?.presentation == MediaPresentation.TAKEOVER -> SlideType.MEDIA
            else -> RotationEngine.current(plan, rotationElapsedMillis)?.type ?: SlideType.PRAYER
        }

        val upcoming = timeline.upcoming
        val countdownTarget = if (priority.isPriority) priority.windowEnd else upcoming?.azan
        val countdown = countdownTarget?.let {
            Duration.between(now, it).seconds.coerceAtLeast(0)
        }

        val nextKey = upcoming?.let { it.date to it.prayer }
        val auxiliaryRows = AuxiliaryTimeName.entries.mapNotNull { name ->
            if (name !in enabledAuxiliary) return@mapNotNull null
            if (ramadhan.imsak != null && name == AuxiliaryTimeName.IMSAK) return@mapNotNull null
            val time = auxiliaryTimes
                .firstOrNull { it.date == today && it.name == name }
                ?.time
                ?: return@mapNotNull null
            AuxiliaryRow(name = name, time = time)
        }

        val rows = if (clockTrusted) {
            timeline.slots.map { slot ->
                PrayerRow(
                    prayer = slot.prayer,
                    time = slot.azan?.atZone(zone)?.toLocalTime(),
                    isNext = nextKey == (slot.date to slot.prayer),
                    isMissing = slot.azan == null,
                )
            }
        } else {
            // Keep the five-row layout stable but do not expose any time derived from an
            // unverified date.
            PrayerName.entries.map { prayer ->
                PrayerRow(prayer = prayer, time = null, isNext = false, isMissing = false)
            }
        }

        val mosqueAddress = profile?.address?.trim()?.takeIf { it.isNotEmpty() }
            ?: listOf(profile?.village, profile?.district, profile?.regency, profile?.province)
                .mapNotNull { it?.trim()?.takeIf(String::isNotEmpty) }
                .joinToString(", ")
                .takeIf { it.isNotEmpty() }

        val tickerContent = if (clockTrusted) {
            InspirationFormatter.tickerContent(
                items = inspirations,
                isFriday = isFriday,
                isRamadhan = ramadhan.active,
                seed = today.toEpochDay(),
            )
        } else {
            null
        }

        return DisplayFrame(
            mosqueName = profile?.name?.takeIf { it.isNotBlank() } ?: "SMMS",
            mosqueAddress = mosqueAddress,
            logoPath = profile?.logoPath?.trim()?.takeIf { it.isNotEmpty() },
            now = now.atZone(zone),
            hijriDate = if (clockTrusted) hijriDate else null,
            prayerRows = rows,
            nextPrayer = if (clockTrusted) upcoming else null,
            countdownSeconds = if (clockTrusted) countdown else null,
            priority = if (clockTrusted) priority else PriorityMoment(PriorityState.NORMAL_ROTATION),
            currentSlide = if (clockTrusted) currentSlide else SlideType.PRAYER,
            officerRows = if (clockTrusted) officerRows else emptyList(),
            fridays = if (clockTrusted) fridays else emptyList(),
            announcements = if (clockTrusted) {
                activeAnnouncements.map { AnnouncementDisplay(it.title, it.content) }
            } else {
                emptyList()
            },
            runningText = tickerContent?.text,
            runningTextBoldRanges = tickerContent?.boldRanges.orEmpty(),
            media = if (clockTrusted) media else null,
            audioCue = if (clockTrusted) audioCue else null,
            missingPrayers = if (clockTrusted) timeline.missing else emptySet(),
            auxiliaryRows = if (clockTrusted) auxiliaryRows else emptyList(),
            isFriday = clockTrusted && isFriday,
            lowPower = if (clockTrusted) lowPower else LowPowerState(),
            ramadhan = if (clockTrusted) ramadhan else RamadhanDisplayState(),
            pengajian = if (clockTrusted) pengajian else PengajianDisplayState(),
            countdownWording = countdownWording,
            hasData = clockTrusted && todaySchedules.isNotEmpty(),
            attribution = if (clockTrusted &&
                todaySchedules.any { it.source == PrayerSource.SYNC }
            ) {
                ATTRIBUTION
            } else {
                null
            },
            planSignature = plan.slides.joinToString("|") { "${it.type.id}:${it.durationSeconds}" } +
                "|media:${media?.source ?: "-"}:${media?.durationSeconds ?: 0}" +
                "|tarawih:${ramadhan.hasTarawih}" +
                "|pengajian:${pengajian.banner?.imagePath ?: "-"}:${pengajian.focusActive}",
        )
    }
}
