package com.alhikmah.smms.feature.display

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.alhikmah.smms.domain.display.AudioEventScheduler
import com.alhikmah.smms.domain.display.CountdownWordingConfig
import com.alhikmah.smms.domain.display.FridayDisplaySelector
import com.alhikmah.smms.domain.display.PengajianDisplayState
import com.alhikmah.smms.domain.display.PengajianResolver
import com.alhikmah.smms.domain.display.PriorityThresholds
import com.alhikmah.smms.domain.display.RamadhanDisplayState
import com.alhikmah.smms.domain.display.RamadhanResolver
import com.alhikmah.smms.domain.model.Announcement
import com.alhikmah.smms.domain.model.AudioEvent
import com.alhikmah.smms.domain.model.AudioMarker
import com.alhikmah.smms.domain.model.AudioPriorityEvent
import com.alhikmah.smms.domain.model.AuxiliaryTime
import com.alhikmah.smms.domain.model.AuxiliaryTimeName
import com.alhikmah.smms.domain.model.DisplayBackground
import com.alhikmah.smms.domain.model.DisplayConfig
import com.alhikmah.smms.domain.model.DisplayThemeId
import com.alhikmah.smms.domain.model.FridayAssignment
import com.alhikmah.smms.domain.model.FridayConfig
import com.alhikmah.smms.domain.model.FridayService
import com.alhikmah.smms.domain.model.IqamahOverride
import com.alhikmah.smms.domain.model.IqamahRule
import com.alhikmah.smms.domain.model.InspirationItem
import com.alhikmah.smms.domain.model.LowPowerConfig
import com.alhikmah.smms.domain.model.MediaAsset
import com.alhikmah.smms.domain.model.MediaSlide
import com.alhikmah.smms.domain.model.MosqueProfile
import com.alhikmah.smms.domain.model.Officer
import com.alhikmah.smms.domain.model.OfficerAssignment
import com.alhikmah.smms.domain.model.PrayerSchedule
import com.alhikmah.smms.domain.model.PengajianEvent
import com.alhikmah.smms.domain.power.PowerAutomationConfig
import com.alhikmah.smms.domain.power.PowerAutomationController
import com.alhikmah.smms.domain.power.PowerPrayerThresholds
import com.alhikmah.smms.domain.power.PrayerPowerWindowPlanner
import com.alhikmah.smms.domain.model.RamadhanConfig
import com.alhikmah.smms.domain.model.RamadhanOfficerAssignment
import com.alhikmah.smms.domain.repository.AnnouncementRepository
import com.alhikmah.smms.domain.repository.AssignmentRepository
import com.alhikmah.smms.domain.repository.DisplayBackgroundRepository
import com.alhikmah.smms.domain.repository.DisplayConfigRepository
import com.alhikmah.smms.domain.repository.FridayRepository
import com.alhikmah.smms.domain.repository.InspirationRepository
import com.alhikmah.smms.domain.repository.IqamahRepository
import com.alhikmah.smms.domain.repository.MediaRepository
import com.alhikmah.smms.domain.repository.MosqueRepository
import com.alhikmah.smms.domain.repository.OfficerRepository
import com.alhikmah.smms.domain.repository.PrayerRepository
import com.alhikmah.smms.domain.repository.PengajianRepository
import com.alhikmah.smms.domain.repository.RamadhanRepository
import com.alhikmah.smms.domain.repository.SettingsRepository
import com.alhikmah.smms.domain.settings.AppSettingKeys
import com.alhikmah.smms.platform.AppClock
import com.alhikmah.smms.platform.AppContainer
import java.io.File
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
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
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

@OptIn(ExperimentalCoroutinesApi::class)
class DisplayViewModel(
    private val mosques: MosqueRepository,
    private val prayers: PrayerRepository,
    private val iqamah: IqamahRepository,
    private val officers: OfficerRepository,
    private val assignments: AssignmentRepository,
    private val friday: FridayRepository,
    private val ramadhan: RamadhanRepository,
    private val pengajian: PengajianRepository,
    private val announcements: AnnouncementRepository,
    private val displayConfigs: DisplayConfigRepository,
    private val backgrounds: DisplayBackgroundRepository,
    private val inspirations: InspirationRepository,
    private val mediaRepository: MediaRepository,
    private val settings: SettingsRepository,
    private val clock: AppClock,
    private val powerAutomation: PowerAutomationController,
) : ViewModel() {
    private val _frame = MutableStateFlow(DisplayFrame())
    val frame: StateFlow<DisplayFrame> = _frame.asStateFlow()

    private val _clockState = MutableStateFlow(DisplayClockState())
    val clockState: StateFlow<DisplayClockState> = _clockState.asStateFlow()

    val background: StateFlow<DisplayBackground> = backgrounds.observe()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = DisplayBackground(),
        )

    val themeId: StateFlow<DisplayThemeId> = settings.observe(AppSettingKeys.DISPLAY_THEME)
        .map { DisplayThemeId.resolve(it) }
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = DisplayThemeId.DEFAULT,
        )

    private val data = MutableStateFlow(DisplayData())
    private val clockTrustedState = MutableStateFlow(true)
    private val powerAutomationConfig = MutableStateFlow(PowerAutomationConfig())
    private val recomputeMutex = Mutex()
    private var hasEmittedFrame = false
    private var thresholds = PriorityThresholds()
    private var rotationStartedAt: Instant? = null
    private var lastPlanSignature: String = ""
    private var lastPriorityActive: Boolean = false
    private var lastLowPowerActive: Boolean = false
    private var lastClockTrusted: Boolean? = null

    private val zoneFlow = mosques.observeProfile()
        .map { zoneOf(it) }
        .distinctUntilChanged()

    private val dateTicker = flow {
        while (true) {
            emit(Unit)
            delay(5_000)
        }
    }

    private val todayFlow = combine(dateTicker, zoneFlow, clockTrustedState) { _, zone, _ ->
        clock.now().atZone(zone).toLocalDate()
    }.distinctUntilChanged()

    private val scheduleFlow = todayFlow.flatMapLatest { date ->
        prayers.observeRange(date, date.plusDays(2))
    }
    private val auxiliaryTimesFlow = todayFlow.flatMapLatest { date ->
        prayers.observeAuxiliaryRange(date, date)
    }
    private val auxiliaryEnabledFlow = settings.observe(AppSettingKeys.DISPLAY_AUXILIARY_TIMES)
        .map { raw ->
            raw.orEmpty().split(',')
                .mapNotNull { AuxiliaryTimeName.fromId(it) }
                .toSet()
        }
        .distinctUntilChanged()
    private val lowPowerFlow = combine(
        settings.observe(AppSettingKeys.DISPLAY_LOW_POWER_ENABLED),
        settings.observe(AppSettingKeys.DISPLAY_LOW_POWER_START),
        settings.observe(AppSettingKeys.DISPLAY_LOW_POWER_DURATION_MINUTES),
        settings.observe(AppSettingKeys.DISPLAY_LOW_POWER_DIM_PERCENT),
    ) { enabled, start, duration, dim ->
        LowPowerConfig(
            enabled = enabled?.toBooleanStrictOrNull() ?: false,
            start = start?.let { runCatching { LocalTime.parse(it) }.getOrNull() }
                ?: LocalTime.MIDNIGHT,
            durationMinutes = duration?.toIntOrNull()
                ?.coerceIn(
                    LowPowerConfig.MIN_DURATION_MINUTES,
                    LowPowerConfig.MAX_DURATION_MINUTES,
                )
                ?: LowPowerConfig.DEFAULT_DURATION_MINUTES,
            dimPercent = dim?.toIntOrNull()
                ?.coerceIn(0, LowPowerConfig.MAX_DIM_PERCENT)
                ?: LowPowerConfig.DEFAULT_DIM_PERCENT,
        )
    }.distinctUntilChanged()
    private val countdownWordingFlow = settings.observe(AppSettingKeys.DISPLAY_COUNTDOWN_WORDING)
        .map { CountdownWordingConfig.decode(it) }
        .distinctUntilChanged()
    private val powerAutomationFlow = combine(
        settings.observe(AppSettingKeys.POWER_AUTO_ON_ENABLED),
        settings.observe(AppSettingKeys.POWER_AUTO_ON_LEAD_SECONDS),
        settings.observe(AppSettingKeys.POWER_AUTO_OFF_ENABLED),
    ) { autoOn, leadSeconds, autoOff ->
        PowerAutomationConfig(
            autoOnEnabled = autoOn?.toBooleanStrictOrNull() ?: false,
            autoOnLeadSeconds = (leadSeconds?.toIntOrNull()
                ?: PowerAutomationConfig.DEFAULT_AUTO_ON_LEAD_SECONDS)
                .coerceIn(
                    PowerAutomationConfig.MIN_AUTO_ON_LEAD_SECONDS,
                    PowerAutomationConfig.MAX_AUTO_ON_LEAD_SECONDS,
                ),
            autoOffEnabled = autoOff?.toBooleanStrictOrNull() ?: false,
        )
    }.distinctUntilChanged()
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

    private val ramadhanFlow = combine(
        ramadhan.observeConfig(),
        ramadhan.observeOfficers(),
    ) { config, officers -> RamadhanData(config, officers) }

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

    private val baseDataFlow: Flow<DisplayData> = combine(
        fridayDataFlow,
        announcements.observeAll(),
        displayConfigs.observeAll(),
        friday.observeConfig(),
        countdownWordingFlow,
    ) { fridayData, allAnnouncements, configs, fridayConfig, countdownWording ->
        DisplayData(
            friday = fridayData,
            announcements = allAnnouncements,
            configs = configs,
            fridayConfig = fridayConfig,
            countdownWording = countdownWording,
        )
    }

    private val audioContentFlow = combine(
        mediaRepository.observeAudioEvents(),
        mediaRepository.observeAudioPriorityEvents(),
        mediaRepository.observeAudioMarkers(),
    ) { audioEvents, priorityEvents, markers ->
        AudioContentData(audioEvents, priorityEvents, markers)
    }

    private val contentFlow = combine(
        inspirations.observeAll(),
        mediaRepository.observeAssets(),
        mediaRepository.observeMediaSlides(),
        audioContentFlow,
        pengajian.observeAll(),
    ) { allInspirations, allAssets, allSlides, audio, pengajianEvents ->
        val existingPaths = withContext(Dispatchers.IO) {
            allAssets.mapNotNull { asset ->
                val path = asset.filePath
                if (path != null && File(path).isFile) path else null
            }.toSet()
        }
        val pengajianPaths = withContext(Dispatchers.IO) {
            pengajianEvents.mapNotNull { event ->
                val path = event.imagePath
                if (path != null && File(path).isFile) path else null
            }.toSet()
        }
        ContentData(
            inspirations = allInspirations,
            assets = allAssets,
            mediaSlides = allSlides,
            audioEvents = audio.events,
            audioPriorityEvents = audio.priorityEvents,
            audioMarkers = audio.markers,
            existingFilePaths = existingPaths,
            pengajianEvents = pengajianEvents,
            pengajianPaths = pengajianPaths,
        )
    }

    private val auxiliaryFlow = combine(
        auxiliaryTimesFlow,
        auxiliaryEnabledFlow,
    ) { times, enabled ->
        AuxiliaryData(times = times, enabled = enabled)
    }

    private val dataFlow: Flow<DisplayData> = combine(
        baseDataFlow,
        contentFlow,
        auxiliaryFlow,
        lowPowerFlow,
        ramadhanFlow,
    ) { base, content, auxiliary, lowPower, ramadhanData ->
        base.copy(
            inspirations = content.inspirations,
            assets = content.assets,
            mediaSlides = content.mediaSlides,
            audioEvents = content.audioEvents,
            audioPriorityEvents = content.audioPriorityEvents,
            audioMarkers = content.audioMarkers,
            existingFilePaths = content.existingFilePaths,
            auxiliaryTimes = auxiliary.times,
            auxiliaryEnabled = auxiliary.enabled,
            lowPowerConfig = lowPower,
            ramadhan = ramadhanData,
            pengajianEvents = content.pengajianEvents,
            pengajianPaths = content.pengajianPaths,
        )
    }

    init {
        viewModelScope.launch(Dispatchers.Default) {
            thresholds = loadThresholds()
            recompute()
        }
        viewModelScope.launch(Dispatchers.Default) {
            dataFlow.collect {
                data.value = it
                recompute()
            }
        }
        viewModelScope.launch(Dispatchers.Default) {
            powerAutomationFlow.collect {
                powerAutomationConfig.value = it
                recompute()
            }
        }
        viewModelScope.launch(Dispatchers.Default) {
            while (true) {
                recompute()
                val millisInSecond = clock.nowMillis() % 1000L
                val nextDelay = (1000L - millisInSecond).coerceIn(200L, 1000L)
                delay(nextDelay)
            }
        }
    }

    private suspend fun recompute() = recomputeMutex.withLock {
        val snapshot = data.value
        val profile = snapshot.friday.people.core.profile
        val zone = zoneOf(profile)
        val now = clock.now()
        val today = now.atZone(zone).toLocalDate()
        val clockWarning = clock.timeInfo.isWarning
        val clockTrusted = !clockWarning
        if (lastClockTrusted != clockTrusted) {
            // A sync can move the clock by days. Restart the rotation timeline and force the date
            // flow to query the schedule for the new date immediately.
            rotationStartedAt = now
            lastClockTrusted = clockTrusted
            clockTrustedState.value = clockTrusted
        }
        val previousNow = _clockState.value.now.toInstant()
        if (Duration.between(previousNow, now).abs().toMillis() > CLOCK_JUMP_RESET_MILLIS) {
            rotationStartedAt = now
        }
        // Friday information is a normal rotation slide every day. The upcoming service is
        // selected from the repository flow (from today onward), not only on Friday/Thursday.
        val services = FridayDisplaySelector.upcoming(snapshot.friday.services, limit = 2)
        val fridayAssignments = services.associate { service ->
            service.id to snapshot.friday.assignments[service.id].orEmpty()
        }
        val assets = snapshot.assets.associateBy { it.id }
        val prayerTimes = snapshot.friday.people.core.schedules
            .filter { it.date == today }
            .associate { it.prayer to it.time }
        val isFriday = today.dayOfWeek == DayOfWeek.FRIDAY
        val officerNames = snapshot.friday.people.officers.associate { it.id to it.name }
        val auxiliaryImsak = snapshot.auxiliaryTimes
            .firstOrNull { it.date == today && it.name == AuxiliaryTimeName.IMSAK }
            ?.time
        val ramadhanState: RamadhanDisplayState = if (clockTrusted) {
            RamadhanResolver.resolve(
                config = snapshot.ramadhan.config,
                today = today,
                now = now,
                zone = zone,
                prayerTimes = prayerTimes,
                auxiliaryImsak = auxiliaryImsak,
                assignments = snapshot.ramadhan.officers,
                officerNames = officerNames,
            )
        } else {
            RamadhanDisplayState()
        }
        // A focus-mode pengajian suspends every other automation for the duration of its window.
        val pengajianState: PengajianDisplayState = if (clockTrusted) {
            PengajianResolver.resolve(
                events = snapshot.pengajianEvents,
                today = today,
                now = now,
                zone = zone,
                existingPaths = snapshot.pengajianPaths,
            )
        } else {
            PengajianDisplayState()
        }
        val pengajianFocus = pengajianState.focusActive
        val iqamahIntervals = snapshot.friday.people.core.rules.associate { it.prayer to it.intervalMinutes }
        val iqamahOverrides = snapshot.friday.people.core.overrides
            .filter { it.date == today }
            .associate { it.prayer to it.intervalMinutes }
        val iqamahTimes = prayerTimes.mapNotNull { (prayer, time) ->
            val minutes = iqamahOverrides[prayer] ?: iqamahIntervals[prayer] ?: 0
            prayer to today.atTime(time).atZone(zone).toInstant()
                .plusSeconds(minutes * 60L)
        }.toMap()
        val audioCue = if (clockTrusted && !pengajianFocus) {
            AudioEventScheduler.resolve(
                now = now,
                zone = zone,
                date = today,
                prayerTimes = prayerTimes,
                events = snapshot.audioEvents,
                assets = assets,
                priorityEvents = snapshot.audioPriorityEvents,
                markers = snapshot.audioMarkers,
                iqamahTimes = iqamahTimes,
                fridayConfig = snapshot.fridayConfig,
                isFriday = isFriday,
                existingFilePaths = snapshot.existingFilePaths,
                imsakSchedule = ramadhanState.imsakSchedule,
            )
        } else {
            null
        }
        val automationConfig = powerAutomationConfig.value
        // The relay is deliberately left untouched during a pengajian focus: no automatic ON/OFF
        // command is issued, so a manually powered sound system keeps working.
        val automationAllowed = clockTrusted && !pengajianFocus
        if (automationAllowed && (automationConfig.autoOnEnabled || automationConfig.autoOffEnabled)) {
            val audioStarts = if (automationConfig.autoOnEnabled) {
                AudioEventScheduler.audioStarts(
                    zone = zone,
                    date = today,
                    prayerTimes = prayerTimes,
                    events = snapshot.audioEvents,
                    assets = assets,
                    priorityEvents = snapshot.audioPriorityEvents,
                    markers = snapshot.audioMarkers,
                    iqamahTimes = iqamahTimes,
                    fridayConfig = snapshot.fridayConfig,
                    isFriday = isFriday,
                    existingFilePaths = snapshot.existingFilePaths,
                    imsakSchedule = ramadhanState.imsakSchedule,
                )
            } else {
                emptyList()
            }
            val powerWindows = PrayerPowerWindowPlanner.windows(
                date = today,
                zone = zone,
                prayerTimes = prayerTimes,
                iqamahTimes = iqamahTimes,
                fridayConfig = snapshot.fridayConfig,
                thresholds = PowerPrayerThresholds(
                    iqamahMinutes = thresholds.iqamahMinutes,
                    recoveryMinutes = thresholds.recoveryMinutes,
                ),
            )
            powerAutomation.onTick(
                now = now,
                date = today,
                config = automationConfig,
                audioStarts = audioStarts,
                prayerWindows = powerWindows,
                audioActive = audioCue != null,
            )
        } else {
            powerAutomation.onTick(
                now = now,
                date = today,
                config = if (automationAllowed) automationConfig else PowerAutomationConfig(),
                audioStarts = emptyList(),
                prayerWindows = emptyList(),
                audioActive = audioCue != null,
            )
        }
        val hijri = if (clockTrusted) {
            profile?.let { HijriDateProvider.format(today, it.hijriOffsetDays) }
        } else {
            null
        }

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
            fridayServices = services,
            fridayAssignments = fridayAssignments,
            announcements = snapshot.announcements,
            inspirations = snapshot.inspirations,
            mediaSlides = snapshot.mediaSlides,
            mediaAssets = assets,
            audioCue = audioCue,
            configs = snapshot.configs,
            thresholds = thresholds,
            rotationElapsedMillis = elapsed,
            hijriDate = hijri,
            auxiliaryTimes = snapshot.auxiliaryTimes,
            enabledAuxiliary = snapshot.auxiliaryEnabled,
            fridayConfig = snapshot.fridayConfig,
            lowPowerConfig = snapshot.lowPowerConfig,
            existingFilePaths = snapshot.existingFilePaths,
            ramadhan = ramadhanState,
            pengajian = pengajianState,
            countdownWording = snapshot.countdownWording,
            clockTrusted = clockTrusted,
        )

        val signatureChanged = frame.planSignature != lastPlanSignature
        if (signatureChanged) {
            rotationStartedAt = now
            lastPlanSignature = frame.planSignature
        }
        if (frame.priority.isPriority || frame.pengajian.focusActive) {
            rotationStartedAt = null
            lastPriorityActive = true
        } else if (lastPriorityActive) {
            rotationStartedAt = now
            lastPriorityActive = false
        }
        if (frame.lowPower.active != lastLowPowerActive) {
            rotationStartedAt = now
            lastLowPowerActive = frame.lowPower.active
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
                fridayServices = services,
                fridayAssignments = fridayAssignments,
                announcements = snapshot.announcements,
                inspirations = snapshot.inspirations,
                mediaSlides = snapshot.mediaSlides,
                mediaAssets = assets,
                audioCue = audioCue,
                configs = snapshot.configs,
                thresholds = thresholds,
                rotationElapsedMillis = 0L,
                hijriDate = hijri,
                auxiliaryTimes = snapshot.auxiliaryTimes,
                enabledAuxiliary = snapshot.auxiliaryEnabled,
                fridayConfig = snapshot.fridayConfig,
                lowPowerConfig = snapshot.lowPowerConfig,
                existingFilePaths = snapshot.existingFilePaths,
                ramadhan = ramadhanState,
                pengajian = pengajianState,
                countdownWording = snapshot.countdownWording,
                clockTrusted = clockTrusted,
            )
        }
        _clockState.value = DisplayClockState(
            now = frame.now,
            countdownSeconds = frame.countdownSeconds,
        )
        val currentFrame = _frame.value
        val normalizedFrame = if (!hasEmittedFrame) {
            hasEmittedFrame = true
            frame.copy(clockWarning = clockWarning)
        } else {
            // Preserve previous now/countdownSeconds on the structural frame so Compose
            // does not recompose the entire screen tree on every 1-second clock tick.
            frame.copy(
                now = currentFrame.now,
                countdownSeconds = currentFrame.countdownSeconds,
                clockWarning = clockWarning,
            )
        }
        if (normalizedFrame != currentFrame) {
            _frame.value = normalizedFrame
        }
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

    private data class AudioContentData(
        val events: List<AudioEvent> = emptyList(),
        val priorityEvents: List<AudioPriorityEvent> = emptyList(),
        val markers: List<AudioMarker> = emptyList(),
    )

    private data class AuxiliaryData(
        val times: List<AuxiliaryTime> = emptyList(),
        val enabled: Set<AuxiliaryTimeName> = emptySet(),
    )

    private data class RamadhanData(
        val config: RamadhanConfig = RamadhanConfig(),
        val officers: List<RamadhanOfficerAssignment> = emptyList(),
    )

    private data class ContentData(
        val inspirations: List<InspirationItem> = emptyList(),
        val assets: List<MediaAsset> = emptyList(),
        val mediaSlides: List<MediaSlide> = emptyList(),
        val audioEvents: List<AudioEvent> = emptyList(),
        val audioPriorityEvents: List<AudioPriorityEvent> = emptyList(),
        val audioMarkers: List<AudioMarker> = emptyList(),
        val existingFilePaths: Set<String> = emptySet(),
        val pengajianEvents: List<PengajianEvent> = emptyList(),
        val pengajianPaths: Set<String> = emptySet(),
    )

    private data class DisplayData(
        val friday: FridayData = FridayData(),
        val announcements: List<Announcement> = emptyList(),
        val configs: List<DisplayConfig> = emptyList(),
        val inspirations: List<InspirationItem> = emptyList(),
        val assets: List<MediaAsset> = emptyList(),
        val mediaSlides: List<MediaSlide> = emptyList(),
        val audioEvents: List<AudioEvent> = emptyList(),
        val audioPriorityEvents: List<AudioPriorityEvent> = emptyList(),
        val audioMarkers: List<AudioMarker> = emptyList(),
        val existingFilePaths: Set<String> = emptySet(),
        val auxiliaryTimes: List<AuxiliaryTime> = emptyList(),
        val auxiliaryEnabled: Set<AuxiliaryTimeName> = emptySet(),
        val fridayConfig: FridayConfig = FridayConfig(),
        val lowPowerConfig: LowPowerConfig = LowPowerConfig(),
        val ramadhan: RamadhanData = RamadhanData(),
        val countdownWording: CountdownWordingConfig = CountdownWordingConfig.DEFAULT,
        val pengajianEvents: List<PengajianEvent> = emptyList(),
        val pengajianPaths: Set<String> = emptySet(),
    )

    private companion object {
        const val CLOCK_JUMP_RESET_MILLIS = 5L * 60 * 1_000
    }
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
                ramadhan = container.ramadhanRepository,
                pengajian = container.pengajianRepository,
                announcements = container.announcementRepository,
                displayConfigs = container.displayConfigRepository,
                backgrounds = container.displayBackgroundRepository,
                inspirations = container.inspirationRepository,
                mediaRepository = container.mediaRepository,
                settings = container.settingsRepository,
                clock = container.clock,
                powerAutomation = container.powerAutomationController,
            ) as T
        }
        throw IllegalArgumentException("Unknown ViewModel: ${modelClass.name}")
    }
}
