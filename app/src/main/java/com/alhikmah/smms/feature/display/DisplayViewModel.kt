package com.alhikmah.smms.feature.display

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.alhikmah.smms.domain.display.PriorityThresholds
import com.alhikmah.smms.domain.model.Announcement
import com.alhikmah.smms.domain.model.DisplayBackground
import com.alhikmah.smms.domain.model.DisplayConfig
import com.alhikmah.smms.domain.model.FridayAssignment
import com.alhikmah.smms.domain.model.FridayService
import com.alhikmah.smms.domain.model.IqamahOverride
import com.alhikmah.smms.domain.model.IqamahRule
import com.alhikmah.smms.domain.model.MosqueProfile
import com.alhikmah.smms.domain.model.Officer
import com.alhikmah.smms.domain.model.OfficerAssignment
import com.alhikmah.smms.domain.model.PrayerSchedule
import com.alhikmah.smms.domain.repository.AnnouncementRepository
import com.alhikmah.smms.domain.repository.AssignmentRepository
import com.alhikmah.smms.domain.repository.DisplayBackgroundRepository
import com.alhikmah.smms.domain.repository.DisplayConfigRepository
import com.alhikmah.smms.domain.repository.FridayRepository
import com.alhikmah.smms.domain.repository.IqamahRepository
import com.alhikmah.smms.domain.repository.MosqueRepository
import com.alhikmah.smms.domain.repository.OfficerRepository
import com.alhikmah.smms.domain.repository.PrayerRepository
import com.alhikmah.smms.domain.repository.SettingsRepository
import com.alhikmah.smms.domain.settings.AppSettingKeys
import com.alhikmah.smms.platform.AppClock
import com.alhikmah.smms.platform.AppContainer
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class DisplayViewModel(
    private val mosques: MosqueRepository,
    private val prayers: PrayerRepository,
    private val iqamah: IqamahRepository,
    private val officers: OfficerRepository,
    private val assignments: AssignmentRepository,
    private val friday: FridayRepository,
    private val announcements: AnnouncementRepository,
    private val displayConfigs: DisplayConfigRepository,
    private val backgrounds: DisplayBackgroundRepository,
    private val settings: SettingsRepository,
    private val clock: AppClock,
) : ViewModel() {
    private val _frame = MutableStateFlow(DisplayFrame())
    val frame: StateFlow<DisplayFrame> = _frame.asStateFlow()

    val background: StateFlow<DisplayBackground> = backgrounds.observe()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = DisplayBackground(),
        )

    private val data = MutableStateFlow(DisplayData())
    private var thresholds = PriorityThresholds()
    private var fridayShowFromWeekday: DayOfWeek = DayOfWeek.FRIDAY
    private var rotationStartedAt: Instant? = null
    private var lastPlanSignature: String = ""
    private var lastPriorityActive: Boolean = false
    private val clockMonitor = ClockMonitor()

    private val zoneFlow = mosques.observeProfile()
        .map { zoneOf(it) }
        .distinctUntilChanged()

    private val dateTicker = flow {
        while (true) {
            emit(Unit)
            delay(30_000)
        }
    }

    private val todayFlow = combine(dateTicker, zoneFlow) { _, zone ->
        clock.now().atZone(zone).toLocalDate()
    }.distinctUntilChanged()

    private val scheduleFlow = todayFlow.flatMapLatest { date ->
        prayers.observeRange(date, date.plusDays(2))
    }
    private val assignmentFlow = todayFlow.flatMapLatest { date ->
        assignments.observeDay(date)
    }
    private val overrideFlow = todayFlow.flatMapLatest { date ->
        combine(
            iqamah.observeOverrides(date),
            iqamah.observeOverrides(date.plusDays(1)),
        ) { todayOverrides, tomorrowOverrides -> todayOverrides + tomorrowOverrides }
    }
    private val fridayFlow = todayFlow.flatMapLatest { date ->
        friday.observeUpcoming(date, 5)
    }
    private val fridayAssignmentsFlow = fridayFlow.flatMapLatest { services ->
        if (services.isEmpty()) {
            flowOf(emptyMap())
        } else {
            combine(services.map { service -> friday.observeAssignments(service.id) }) { arrays ->
                services.mapIndexed { index, service -> service.id to arrays[index] }.toMap()
            }
        }
    }

    private val coreFlow = combine(
        mosques.observeProfile(),
        scheduleFlow,
        iqamah.observeRules(),
        overrideFlow,
    ) { profile, schedules, rules, overrides ->
        CoreData(profile, schedules, rules, overrides)
    }

    private val peopleFlow = combine(
        coreFlow,
        assignmentFlow,
        officers.observeAll(),
    ) { core, dayAssignments, allOfficers ->
        PeopleData(core, dayAssignments, allOfficers)
    }

    private val fridayDataFlow = combine(
        peopleFlow,
        fridayFlow,
        fridayAssignmentsFlow,
    ) { people, services, assignmentsByService ->
        FridayData(people, services, assignmentsByService)
    }

    private val dataFlow: Flow<DisplayData> = combine(
        fridayDataFlow,
        announcements.observeAll(),
        displayConfigs.observeAll(),
    ) { fridayData, allAnnouncements, configs ->
        DisplayData(fridayData, allAnnouncements, configs)
    }

    init {
        viewModelScope.launch {
            thresholds = loadThresholds()
            fridayShowFromWeekday = loadFridayWeekday()
            recompute()
        }
        viewModelScope.launch {
            dataFlow.collect {
                data.value = it
                recompute()
            }
        }
        viewModelScope.launch {
            while (true) {
                recompute()
                delay(500)
            }
        }
    }

    private fun recompute() {
        val snapshot = data.value
        val profile = snapshot.friday.people.core.profile
        val zone = zoneOf(profile)
        val now = clock.now()
        val today = now.atZone(zone).toLocalDate()
        val service = snapshot.friday.services.firstOrNull { candidate ->
            candidate.date == today ||
                (fridayShowFromWeekday == DayOfWeek.THURSDAY &&
                    today.dayOfWeek == DayOfWeek.THURSDAY &&
                    candidate.date == today.plusDays(1))
        }
        val fridayAssignments = service?.let { snapshot.friday.assignments[it.id].orEmpty() }.orEmpty()
        val hijri = profile?.let { HijriDateProvider.format(today, it.hijriOffsetDays) }

        val elapsed = rotationStartedAt?.let { Duration.between(it, now).toMillis() } ?: 0L
        var frame = DisplayFrameBuilder.build(
            now = now,
            zone = zone,
            profile = profile,
            schedules = snapshot.friday.people.core.schedules,
            rules = snapshot.friday.people.core.rules,
            overrides = snapshot.friday.people.core.overrides,
            assignments = snapshot.friday.people.assignments,
            officers = snapshot.friday.people.officers,
            fridayService = service,
            fridayAssignments = fridayAssignments,
            announcements = snapshot.announcements,
            configs = snapshot.configs,
            thresholds = thresholds,
            rotationElapsedMillis = elapsed,
            hijriDate = hijri,
        )

        val signatureChanged = frame.planSignature != lastPlanSignature
        if (signatureChanged) {
            rotationStartedAt = now
            lastPlanSignature = frame.planSignature
        }
        if (frame.priority.isPriority) {
            rotationStartedAt = null
            lastPriorityActive = true
        } else if (lastPriorityActive) {
            rotationStartedAt = now
            lastPriorityActive = false
        }
        if (rotationStartedAt == null) {
            rotationStartedAt = now
        }
        if (signatureChanged) {
            frame = DisplayFrameBuilder.build(
                now = now,
                zone = zone,
                profile = profile,
                schedules = snapshot.friday.people.core.schedules,
                rules = snapshot.friday.people.core.rules,
                overrides = snapshot.friday.people.core.overrides,
                assignments = snapshot.friday.people.assignments,
                officers = snapshot.friday.people.officers,
                fridayService = service,
                fridayAssignments = fridayAssignments,
                announcements = snapshot.announcements,
                configs = snapshot.configs,
                thresholds = thresholds,
                rotationElapsedMillis = 0L,
                hijriDate = hijri,
            )
        }
        clockMonitor.sample(clock.nowMillis(), System.nanoTime() / 1_000_000L)
        _frame.value = frame.copy(clockWarning = clockMonitor.warning)
    }

    private suspend fun loadThresholds(): PriorityThresholds {
        suspend fun int(key: String, default: Int): Int =
            settings.get(key)?.toIntOrNull()?.coerceAtLeast(0) ?: default

        return PriorityThresholds(
            preAzanMinutes = int(AppSettingKeys.PRIORITY_PRE_AZAN_MINUTES, 10),
            azanMinutes = int(AppSettingKeys.PRIORITY_AZAN_MINUTES, 2),
            iqamahMinutes = int(AppSettingKeys.PRIORITY_IQAMAH_MINUTES, 5),
            recoveryMinutes = int(AppSettingKeys.PRIORITY_RECOVERY_MINUTES, 5),
        )
    }

    private suspend fun loadFridayWeekday(): DayOfWeek {
        val raw = settings.get(AppSettingKeys.FRIDAY_SHOW_FROM_WEEKDAY)?.uppercase()
        return runCatching { DayOfWeek.valueOf(raw.orEmpty()) }.getOrDefault(DayOfWeek.FRIDAY)
    }

    private fun zoneOf(profile: MosqueProfile?): ZoneId =
        runCatching { ZoneId.of(profile?.timezone.orEmpty()) }
            .getOrElse { clock.zone() }

    private data class CoreData(
        val profile: MosqueProfile? = null,
        val schedules: List<PrayerSchedule> = emptyList(),
        val rules: List<IqamahRule> = emptyList(),
        val overrides: List<IqamahOverride> = emptyList(),
    )

    private data class PeopleData(
        val core: CoreData = CoreData(),
        val assignments: List<OfficerAssignment> = emptyList(),
        val officers: List<Officer> = emptyList(),
    )

    private data class FridayData(
        val people: PeopleData = PeopleData(),
        val services: List<FridayService> = emptyList(),
        val assignments: Map<String, List<FridayAssignment>> = emptyMap(),
    )

    private data class DisplayData(
        val friday: FridayData = FridayData(),
        val announcements: List<Announcement> = emptyList(),
        val configs: List<DisplayConfig> = emptyList(),
    )
}

class DisplayViewModelFactory(
    private val container: AppContainer,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(DisplayViewModel::class.java)) {
            return DisplayViewModel(
                mosques = container.mosqueRepository,
                prayers = container.prayerRepository,
                iqamah = container.iqamahRepository,
                officers = container.officerRepository,
                assignments = container.assignmentRepository,
                friday = container.fridayRepository,
                announcements = container.announcementRepository,
                displayConfigs = container.displayConfigRepository,
                backgrounds = container.displayBackgroundRepository,
                settings = container.settingsRepository,
                clock = container.clock,
            ) as T
        }
        throw IllegalArgumentException("Unknown ViewModel: ${modelClass.name}")
    }
}
