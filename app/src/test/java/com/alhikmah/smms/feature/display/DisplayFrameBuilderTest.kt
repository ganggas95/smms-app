package com.alhikmah.smms.feature.display

import com.alhikmah.smms.domain.display.CountdownCopy
import com.alhikmah.smms.domain.display.CountdownWordingConfig
import com.alhikmah.smms.domain.display.PengajianBanner
import com.alhikmah.smms.domain.display.PengajianDisplayState
import com.alhikmah.smms.domain.display.PriorityState
import com.alhikmah.smms.domain.display.RamadhanDisplayState
import com.alhikmah.smms.domain.display.RamadhanImsakDisplay
import com.alhikmah.smms.domain.display.TarawihNightDisplay
import com.alhikmah.smms.domain.model.Announcement
import com.alhikmah.smms.domain.model.AuxiliaryTime
import com.alhikmah.smms.domain.model.AuxiliaryTimeName
import com.alhikmah.smms.domain.model.DisplayConfig
import com.alhikmah.smms.domain.model.FridayConfig
import com.alhikmah.smms.domain.model.FridayAssignment
import com.alhikmah.smms.domain.model.FridayRole
import com.alhikmah.smms.domain.model.FridayService
import com.alhikmah.smms.domain.model.InspirationCategory
import com.alhikmah.smms.domain.model.InspirationItem
import com.alhikmah.smms.domain.model.IqamahRule
import com.alhikmah.smms.domain.model.LowPowerConfig
import com.alhikmah.smms.domain.model.MosqueProfile
import com.alhikmah.smms.domain.model.Officer
import com.alhikmah.smms.domain.model.OfficerAssignment
import com.alhikmah.smms.domain.model.OfficerCategory
import com.alhikmah.smms.domain.model.PrayerName
import com.alhikmah.smms.domain.model.PrayerSchedule
import com.alhikmah.smms.domain.model.PrayerSource
import com.alhikmah.smms.domain.model.RamadhanRole
import com.alhikmah.smms.domain.model.SlideType
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DisplayFrameBuilderTest {
    private val zone = ZoneId.of("Asia/Makassar")
    private val date = LocalDate.of(2026, 12, 5)
    private val now = Instant.parse("2026-12-05T00:00:00Z") // 08:00 WITA

    private val profile = MosqueProfile(
        name = "Masjid Al-Hikmah",
        timezone = "Asia/Makassar",
        hijriOffsetDays = 0,
    )

    private val rules = listOf(
        IqamahRule(PrayerName.SUBUH, 20),
        IqamahRule(PrayerName.ZUHUR, 10),
        IqamahRule(PrayerName.ASAR, 10),
        IqamahRule(PrayerName.MAGRIB, 5),
        IqamahRule(PrayerName.ISYA, 10),
    )

    private val schedules = listOf(
        schedule(PrayerName.SUBUH, "04:45"),
        schedule(PrayerName.ZUHUR, "12:05"),
        schedule(PrayerName.ASAR, "15:20"),
        schedule(PrayerName.MAGRIB, "18:05"),
        schedule(PrayerName.ISYA, "19:15"),
        schedule(PrayerName.SUBUH, "04:45", date.plusDays(1)),
    )

    private val configs = listOf(
        DisplayConfig(SlideType.PRAYER, 30, true, 0),
        DisplayConfig(SlideType.OFFICERS, 15, true, 1),
        DisplayConfig(SlideType.FRIDAY, 15, true, 2),
        DisplayConfig(SlideType.ANNOUNCEMENTS, 20, true, 3),
    )

    @Test
    fun `prayer slide contains rows and next prayer`() {
        val frame = build()

        assertEquals("Masjid Al-Hikmah", frame.mosqueName)
        assertTrue(frame.hasData)
        assertEquals(PrayerName.ZUHUR, frame.nextPrayer?.prayer)
        assertEquals(5, frame.prayerRows.size)
        assertEquals(LocalTime.parse("12:05"), frame.prayerRows.first { it.prayer == PrayerName.ZUHUR }.time)
        assertEquals(14_700L, frame.countdownSeconds) // 4h5m
        assertEquals(SlideType.PRAYER, frame.currentSlide)
        assertFalse(frame.priority.isPriority)
    }

    @Test
    fun `mosque logo is exposed to the TV header`() {
        val frame = build(profile = profile.copy(logoPath = "/data/user/0/com.alhikmah.smms/files/logo/logo-1.png"))

        assertEquals(
            "/data/user/0/com.alhikmah.smms/files/logo/logo-1.png",
            frame.logoPath,
        )
    }

    @Test
    fun `countdown wording is forwarded to the frame`() {
        val wording = CountdownWordingConfig(
            preAzan = CountdownCopy(title = "Judul azan"),
            preIqamah = CountdownCopy(title = "Judul iqamah"),
        )

        val frame = build(countdownWording = wording)

        assertEquals(wording, frame.countdownWording)
    }

    @Test
    fun `missing schedule is explicit and has no countdown`() {
        val frame = build(schedules = emptyList())

        assertFalse(frame.hasData)
        assertEquals(5, frame.missingPrayers.size)
        assertNull(frame.nextPrayer)
        assertNull(frame.countdownSeconds)
        assertTrue(frame.prayerRows.all { it.isMissing })
    }

    @Test
    fun `untrusted clock suppresses every time-derived display value`() {
        val frame = build(clockTrusted = false)

        assertFalse(frame.hasData)
        assertNull(frame.nextPrayer)
        assertNull(frame.countdownSeconds)
        assertNull(frame.hijriDate)
        assertTrue(frame.prayerRows.all { it.time == null && !it.isNext && !it.isMissing })
        assertTrue(frame.missingPrayers.isEmpty())
        assertFalse(frame.priority.isPriority)
        assertFalse(frame.lowPower.active)
        assertEquals(SlideType.PRAYER, frame.currentSlide)
        assertTrue(frame.announcements.isEmpty())
        assertNull(frame.media)
        assertNull(frame.audioCue)
        assertNull(frame.runningText)
        assertNull(frame.attribution)
        assertTrue(frame.fridays.isEmpty())
    }

    @Test
    fun `priority window is reflected in the frame`() {
        val beforeAzan = Instant.parse("2026-12-04T20:35:00Z") // 04:35 WITA
        val frame = build(now = beforeAzan)

        assertEquals(PriorityState.PRE_AZAN, frame.priority.state)
        assertEquals(PrayerName.SUBUH, frame.priority.prayer)
        assertEquals(SlideType.PRAYER, frame.currentSlide)
    }

    @Test
    fun `rotation follows configured durations`() {
        val first = build(rotationElapsed = 0, assignments = officersAndAssignments())
        val second = build(rotationElapsed = 30_000, assignments = officersAndAssignments())

        assertEquals(SlideType.PRAYER, first.currentSlide)
        assertEquals(SlideType.OFFICERS, second.currentSlide)
    }

    @Test
    fun `empty slides are skipped`() {
        val frame = build(rotationElapsed = 30_000, configs = configs, assignments = emptyList())

        assertEquals(SlideType.PRAYER, frame.currentSlide)
    }

    @Test
    fun `officer names are resolved and missing assignments are blank`() {
        val frame = build(assignments = officersAndAssignments())

        val subuh = frame.officerRows.first { it.prayer == PrayerName.SUBUH }
        assertEquals("Ustaz Ahmad", subuh.imam)
        assertEquals("Bilal Hasan", subuh.muazin)
        val zuhur = frame.officerRows.first { it.prayer == PrayerName.ZUHUR }
        assertNull(zuhur.imam)
        assertNull(zuhur.muazin)
    }

    @Test
    fun `friday and active announcements are included`() {
        val friday = FridayService(
            id = "f1",
            date = date,
            khutbahTopic = "Sabar",
        )
        val assignments = listOf(
            FridayAssignment("fa1", "f1", "officer-imam", FridayRole.KHATIB),
        )
        val announcements = listOf(
            announcement("Aktif", now.toEpochMilli() - 1000, now.toEpochMilli() + 100_000),
            announcement("Kedaluwarsa", now.toEpochMilli() - 1000, now.toEpochMilli() - 1),
        )

        val frame = build(
            friday = friday,
            fridayAssignments = assignments,
            announcements = announcements,
        )

        assertEquals(1, frame.fridays.size)
        assertEquals("Sabar", frame.friday?.topic)
        assertEquals("Ustaz Ahmad", frame.friday?.roles?.get(FridayRole.KHATIB))
        assertEquals(listOf("Aktif"), frame.announcements.map { it.title })
    }

    @Test
    fun `enabled auxiliary times are shown and disabled ones hidden`() {
        val frame = build(
            auxiliaryTimes = listOf(
                AuxiliaryTime("a1", date, AuxiliaryTimeName.IMSAK, LocalTime.parse("04:08")),
                AuxiliaryTime("a2", date, AuxiliaryTimeName.TERBIT, LocalTime.parse("05:36")),
                AuxiliaryTime("a3", date, AuxiliaryTimeName.DHUHA, LocalTime.parse("06:05")),
            ),
            enabledAuxiliary = setOf(AuxiliaryTimeName.IMSAK, AuxiliaryTimeName.DHUHA),
        )

        assertEquals(
            listOf(AuxiliaryTimeName.IMSAK, AuxiliaryTimeName.DHUHA),
            frame.auxiliaryRows.map { it.name },
        )
        assertEquals(LocalTime.parse("04:08"), frame.auxiliaryRows.first().time)
        assertEquals(5, frame.prayerRows.size)
    }

    @Test
    fun `friday only running text appears only on friday`() {
        val items = listOf(
            InspirationItem(
                id = "i1",
                category = InspirationCategory.QUOTE,
                text = "Setiap hari",
                isActive = true,
            ),
            InspirationItem(
                id = "i2",
                category = InspirationCategory.QUOTE,
                text = "Hanya Jumat",
                isActive = true,
                fridayOnly = true,
            ),
        )
        val fridayNow = Instant.parse("2026-12-04T00:00:00Z") // Friday 08:00 WITA
        val saturdayNow = Instant.parse("2026-12-05T00:00:00Z")

        val fridayFrame = build(now = fridayNow, inspirations = items)
        val saturdayFrame = build(now = saturdayNow, inspirations = items)

        assertTrue(fridayFrame.isFriday)
        assertTrue(fridayFrame.runningText?.contains("Hanya Jumat") == true)
        assertTrue(saturdayFrame.runningText?.contains("Setiap hari") == true)
        assertFalse(saturdayFrame.runningText?.contains("Hanya Jumat") == true)
    }

    @Test
    fun `low power shows prayer slide and keeps priority above it`() {
        val lowPowerNow = Instant.parse("2026-12-04T16:30:00Z") // 00:30 WITA Dec 5
        val config = LowPowerConfig(
            enabled = true,
            start = LocalTime.MIDNIGHT,
            durationMinutes = 360,
            dimPercent = 30,
        )
        val frame = build(now = lowPowerNow, lowPowerConfig = config)

        assertTrue(frame.lowPower.active)
        assertEquals(SlideType.PRAYER, frame.currentSlide)
        assertEquals(30, frame.lowPower.dimPercent)

        val preAzan = build(
            now = Instant.parse("2026-12-04T20:35:00Z"), // 04:35 WITA Dec 5
            lowPowerConfig = config,
        )
        assertTrue(preAzan.lowPower.active)
        assertEquals(PriorityState.PRE_AZAN, preAzan.priority.state)
    }

    @Test
    fun `synced schedule exposes attribution`() {
        val frame = build(
            schedules = schedules.map { if (it.date == date) it.copy(source = PrayerSource.SYNC) else it },
        )

        assertTrue(frame.attribution?.contains("EQuran.id") == true)
    }

    @Test
    fun `ramadhan only running text is shown only during ramadhan`() {
        val items = listOf(
            InspirationItem(
                id = "normal",
                category = InspirationCategory.QUOTE,
                text = "Teks harian",
            ),
            InspirationItem(
                id = "ramadhan",
                category = InspirationCategory.QUOTE,
                text = "Teks Ramadhan",
                ramadhanOnly = true,
            ),
        )

        val normal = build(inspirations = items)
        val ramadhan = build(
            inspirations = items,
            ramadhan = RamadhanDisplayState(active = true),
        )

        assertTrue(normal.runningText?.contains("Teks harian") == true)
        assertTrue(normal.runningText?.contains("Teks Ramadhan") == false)
        assertTrue(ramadhan.runningText?.contains("Teks harian") == true)
        assertTrue(ramadhan.runningText?.contains("Teks Ramadhan") == true)
    }

    @Test
    fun `ramadhan imsak row replaces global auxiliary imsak`() {
        val frame = build(
            auxiliaryTimes = listOf(
                AuxiliaryTime(
                    id = "aux-imsak",
                    date = date,
                    name = AuxiliaryTimeName.IMSAK,
                    time = LocalTime.parse("04:08"),
                ),
            ),
            enabledAuxiliary = setOf(AuxiliaryTimeName.IMSAK),
            ramadhan = RamadhanDisplayState(
                active = true,
                imsak = RamadhanImsakDisplay(time = LocalTime.parse("04:08")),
            ),
        )

        assertEquals(LocalTime.parse("04:08"), frame.ramadhan.imsak?.time)
        assertTrue(frame.auxiliaryRows.none { it.name == AuxiliaryTimeName.IMSAK })
    }

    @Test
    fun `tarawih slide enters rotation only when roster exists`() {
        val tarawihConfigs = listOf(
            DisplayConfig(SlideType.PRAYER, 30, true, 0),
            DisplayConfig(SlideType.TARAWIH, 15, true, 1),
        )
        val withoutData = build(configs = tarawihConfigs, rotationElapsed = 30_000)
        val withData = build(
            configs = tarawihConfigs,
            rotationElapsed = 30_000,
            ramadhan = RamadhanDisplayState(
                active = true,
                tarawih = listOf(
                    TarawihNightDisplay(
                        date = date,
                        nightIndex = 1,
                        roles = mapOf(RamadhanRole.IMAM to "Ustaz Ahmad"),
                    ),
                ),
            ),
        )

        assertEquals(SlideType.PRAYER, withoutData.currentSlide)
        assertEquals(SlideType.TARAWIH, withData.currentSlide)
    }

    private fun pengajianBanner(
        id: String = "p1",
        title: String = "Maulid Nabi 1448 H",
        startHour: Int = 19,
        endHour: Int = 21,
    ): PengajianBanner = PengajianBanner(
        id = id,
        title = title,
        imagePath = "/data/pengajian/pengajian-$id-1.jpg",
        imageVersion = 1L,
        windowStart = date.atTime(startHour, 0).atZone(zone).toInstant(),
        windowEnd = date.atTime(endHour, 0).atZone(zone).toInstant(),
    )

    @Test
    fun `pengajian focus forces the full screen banner slide`() {
        val frame = build(
            now = Instant.parse("2026-12-05T11:30:00Z"), // 19:30 WITA
            pengajian = PengajianDisplayState(banner = pengajianBanner(), focusActive = true),
        )

        assertTrue(frame.pengajian.focusActive)
        assertEquals(SlideType.PENGAJIAN, frame.currentSlide)
        assertEquals("Maulid Nabi 1448 H", frame.pengajian.banner?.title)
    }

    @Test
    fun `pengajian focus beats the prayer priority state`() {
        val frame = build(
            now = Instant.parse("2026-12-05T10:00:00Z"), // 18:00 WITA, pre-azan Magrib
            pengajian = PengajianDisplayState(banner = pengajianBanner(), focusActive = true),
        )

        assertTrue(frame.priority.isPriority)
        assertEquals(SlideType.PENGAJIAN, frame.currentSlide)
    }

    @Test
    fun `pengajian focus beats night low power`() {
        val frame = build(
            now = Instant.parse("2026-12-05T11:30:00Z"), // 19:30 WITA
            lowPowerConfig = LowPowerConfig(
                enabled = true,
                start = LocalTime.of(19, 0),
                durationMinutes = 240,
            ),
            pengajian = PengajianDisplayState(banner = pengajianBanner(), focusActive = true),
        )

        assertTrue(frame.lowPower.active)
        assertEquals(SlideType.PENGAJIAN, frame.currentSlide)
    }

    @Test
    fun `pengajian without focus stays a rotation slide`() {
        val frame = build(
            now = Instant.parse("2026-12-05T06:00:00Z"), // 14:00 WITA, outside every focus window
            configs = listOf(
                DisplayConfig(SlideType.PRAYER, 30, true, 0),
                DisplayConfig(SlideType.PENGAJIAN, 20, true, 1),
            ),
            rotationElapsed = 30_000L,
            pengajian = PengajianDisplayState(banner = pengajianBanner(), focusActive = false),
        )

        assertFalse(frame.pengajian.focusActive)
        assertEquals(SlideType.PENGAJIAN, frame.currentSlide)
    }

    @Test
    fun `pengajian slide is skipped when no banner is available`() {
        val frame = build(
            configs = listOf(
                DisplayConfig(SlideType.PRAYER, 30, true, 0),
                DisplayConfig(SlideType.PENGAJIAN, 20, true, 1),
            ),
            rotationElapsed = 30_000L,
        )

        assertEquals(SlideType.PRAYER, frame.currentSlide)
        assertNull(frame.pengajian.banner)
    }

    @Test
    fun `untrusted clock hides the pengajian banner`() {
        val frame = build(
            clockTrusted = false,
            pengajian = PengajianDisplayState(banner = pengajianBanner(), focusActive = true),
        )

        assertNull(frame.pengajian.banner)
        assertFalse(frame.pengajian.focusActive)
        assertEquals(SlideType.PRAYER, frame.currentSlide)
    }

    @Test
    fun `plan signature changes with the pengajian banner`() {
        val withoutBanner = build()
        val withBanner = build(
            pengajian = PengajianDisplayState(banner = pengajianBanner()),
        )

        assertTrue(withoutBanner.planSignature != withBanner.planSignature)
    }

    private fun build(
        now: Instant = this.now,
        profile: MosqueProfile = this.profile,
        schedules: List<PrayerSchedule> = this.schedules,
        assignments: List<OfficerAssignment> = emptyList(),
        friday: FridayService? = null,
        fridayAssignments: List<FridayAssignment> = emptyList(),
        announcements: List<Announcement> = emptyList(),
        configs: List<DisplayConfig> = this.configs,
        rotationElapsed: Long = 0L,
        inspirations: List<InspirationItem> = emptyList(),
        auxiliaryTimes: List<AuxiliaryTime> = emptyList(),
        enabledAuxiliary: Set<AuxiliaryTimeName> = emptySet(),
        fridayConfig: FridayConfig = FridayConfig(),
        lowPowerConfig: LowPowerConfig = LowPowerConfig(),
        ramadhan: RamadhanDisplayState = RamadhanDisplayState(),
        pengajian: PengajianDisplayState = PengajianDisplayState(),
        countdownWording: CountdownWordingConfig = CountdownWordingConfig.DEFAULT,
        clockTrusted: Boolean = true,
    ): DisplayFrame = DisplayFrameBuilder.build(
        now = now,
        zone = zone,
        profile = profile,
        schedules = schedules,
        rules = rules,
        overrides = emptyList(),
        assignments = assignments,
        officers = officers,
        fridayServices = listOfNotNull(friday),
        fridayAssignments = if (friday == null) emptyMap() else mapOf(friday.id to fridayAssignments),
        announcements = announcements,
        inspirations = inspirations,
        mediaSlides = emptyList(),
        mediaAssets = emptyMap(),
        audioCue = null,
        configs = configs,
        thresholds = com.alhikmah.smms.domain.display.PriorityThresholds(),
        rotationElapsedMillis = rotationElapsed,
        hijriDate = "16 Jumadil Akhir 1448 H",
        auxiliaryTimes = auxiliaryTimes,
        enabledAuxiliary = enabledAuxiliary,
        fridayConfig = fridayConfig,
        lowPowerConfig = lowPowerConfig,
        ramadhan = ramadhan,
        pengajian = pengajian,
        countdownWording = countdownWording,
        clockTrusted = clockTrusted,
    )

    private fun schedule(
        prayer: PrayerName,
        time: String,
        onDate: LocalDate = date,
    ): PrayerSchedule = PrayerSchedule(
        id = "$prayer-$onDate",
        date = onDate,
        prayer = prayer,
        time = LocalTime.parse(time),
        source = PrayerSource.MANUAL,
    )

    private val officers = listOf(
        Officer("officer-imam", "Ustaz Ahmad", OfficerCategory.IMAM),
        Officer("officer-muazin", "Bilal Hasan", OfficerCategory.MUAZIN),
    )

    private fun officersAndAssignments(): List<OfficerAssignment> = listOf(
        OfficerAssignment(
            id = "a1",
            date = date,
            prayer = PrayerName.SUBUH,
            imamId = "officer-imam",
            muazinId = "officer-muazin",
        ),
    )

    private fun announcement(title: String, start: Long, end: Long): Announcement =
        Announcement(
            id = title,
            title = title,
            content = "Isi $title",
            startAt = start,
            endAt = end,
        )
}
