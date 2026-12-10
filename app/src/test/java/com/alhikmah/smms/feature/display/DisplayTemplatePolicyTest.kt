package com.alhikmah.smms.feature.display

import com.alhikmah.smms.domain.display.AudioCue
import com.alhikmah.smms.domain.display.AudioCueKind
import com.alhikmah.smms.domain.display.PriorityMoment
import com.alhikmah.smms.domain.display.PriorityState
import com.alhikmah.smms.domain.display.RamadhanDisplayState
import com.alhikmah.smms.domain.display.RamadhanImsakDisplay
import com.alhikmah.smms.domain.model.AuxiliaryTimeName
import com.alhikmah.smms.domain.model.FridayRole
import com.alhikmah.smms.domain.model.PrayerName
import com.alhikmah.smms.domain.schedule.UpcomingPrayer
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DisplayTemplatePolicyTest {
    private val zone: ZoneId = ZoneId.of("Asia/Makassar")
    private val today: LocalDate = LocalDate.of(2026, 12, 10)
    private val now: ZonedDateTime = today.atTime(10, 0).atZone(zone)

    private val dailyRows = listOf(
        row(PrayerName.SUBUH, LocalTime.of(4, 30)),
        row(PrayerName.ZUHUR, LocalTime.of(12, 3)),
        row(PrayerName.ASAR, LocalTime.of(15, 3)),
        row(PrayerName.MAGRIB, LocalTime.of(17, 58)),
        row(PrayerName.ISYA, LocalTime.of(18, 59)),
    )

    @Test
    fun `prayer strip merges auxiliary times in chronological order`() {
        val frame = frame(
            auxiliaryRows = listOf(
                auxiliary(AuxiliaryTimeName.IMSAK, LocalTime.of(4, 16)),
                auxiliary(AuxiliaryTimeName.TERBIT, LocalTime.of(5, 50)),
            ),
            next = upcoming(PrayerName.ZUHUR, today, LocalTime.of(12, 3)),
        )

        val entries = DisplayTemplatePolicy.prayerStrip(frame)

        assertEquals(
            listOf("Imsak", "Subuh", "Terbit", "Zuhur", "Asar", "Magrib", "Isya"),
            entries.map { it.label },
        )
        assertEquals("Zuhur", entries.first { it.isNext }.label)
        assertTrue(entries.first { it.label == "Zuhur" }.time == LocalTime.of(12, 3))
    }

    @Test
    fun `ramadhan imsak replaces the auxiliary imsak entry`() {
        val frame = frame(
            auxiliaryRows = listOf(
                auxiliary(AuxiliaryTimeName.IMSAK, LocalTime.of(4, 16)),
                auxiliary(AuxiliaryTimeName.TERBIT, LocalTime.of(5, 50)),
            ),
            ramadhan = RamadhanDisplayState(
                active = true,
                imsak = RamadhanImsakDisplay(time = LocalTime.of(4, 10)),
            ),
        )

        val entries = DisplayTemplatePolicy.prayerStrip(frame)

        assertEquals(1, entries.count { it.label == "Imsak" })
        assertEquals(LocalTime.of(4, 10), entries.first { it.label == "Imsak" }.time)
    }

    @Test
    fun `after isya the subuh entry shows tomorrow time and stays highlighted`() {
        val tomorrow = today.plusDays(1)
        val next = UpcomingPrayer(
            prayer = PrayerName.SUBUH,
            date = tomorrow,
            azan = tomorrow.atTime(4, 31).atZone(zone).toInstant(),
            iqamah = tomorrow.atTime(4, 36).atZone(zone).toInstant(),
        )
        val frame = frame(next = next)

        val subuh = DisplayTemplatePolicy.prayerStrip(frame).first { it.label == "Subuh" }

        assertTrue(subuh.isNext)
        assertTrue(subuh.isTomorrow)
        assertEquals(LocalTime.of(4, 31), subuh.time)
    }

    @Test
    fun `mode chip follows priority friday ramadhan audio and normal states`() {
        assertEquals(
            DisplayModeChip.AZAN,
            DisplayTemplatePolicy.modeChip(frame(priority = moment(PriorityState.AZAN_TIME))),
        )
        assertEquals(
            DisplayModeChip.JUMAT,
            DisplayTemplatePolicy.modeChip(
                frame(priority = moment(PriorityState.AZAN_TIME, friday = true)),
            ),
        )
        assertEquals(
            DisplayModeChip.IQAMAH,
            DisplayTemplatePolicy.modeChip(frame(priority = moment(PriorityState.IQAMAH_TIME))),
        )
        assertEquals(
            DisplayModeChip.KHUTBAH,
            DisplayTemplatePolicy.modeChip(frame(priority = moment(PriorityState.FRIDAY_KHUTBAH))),
        )
        assertEquals(
            DisplayModeChip.JUMAT,
            DisplayTemplatePolicy.modeChip(frame(isFriday = true)),
        )
        assertEquals(
            DisplayModeChip.RAMADHAN,
            DisplayTemplatePolicy.modeChip(
                frame(ramadhan = RamadhanDisplayState(active = true)),
            ),
        )
        assertEquals(
            DisplayModeChip.MUADZIN,
            DisplayTemplatePolicy.modeChip(frame(audioCue = audioCue())),
        )
        assertEquals(DisplayModeChip.NORMAL, DisplayTemplatePolicy.modeChip(frame()))
    }

    @Test
    fun `event banner prefers announcements then nearest friday`() {
        val withAnnouncement = frame(
            announcements = listOf(AnnouncementDisplay("Kerja bakti", "Minggu pagi")),
            fridays = listOf(friday(today.plusDays(2), "Adab bertetangga")),
        )
        assertEquals("Kerja bakti", DisplayTemplatePolicy.eventBanner(withAnnouncement))

        val withFriday = frame(fridays = listOf(friday(today.plusDays(2), "Adab bertetangga")))
        assertEquals(
            "2 hari menuju Jumat · Adab bertetangga",
            DisplayTemplatePolicy.eventBanner(withFriday),
        )

        assertNull(DisplayTemplatePolicy.eventBanner(frame()))
    }

    @Test
    fun `past friday stays out of the event banner`() {
        val frame = frame(fridays = listOf(friday(today.minusDays(7), "Sudah lewat")))

        assertNull(DisplayTemplatePolicy.eventBanner(frame))
    }

    @Test
    fun `empty schedule does not crash the strip`() {
        val frame = frame(prayerRows = emptyList(), next = null)

        assertTrue(DisplayTemplatePolicy.prayerStrip(frame).isEmpty())
    }

    private fun frame(
        prayerRows: List<PrayerRow> = dailyRows,
        next: UpcomingPrayer? = upcoming(PrayerName.ZUHUR, today, LocalTime.of(12, 3)),
        auxiliaryRows: List<AuxiliaryRow> = emptyList(),
        ramadhan: RamadhanDisplayState = RamadhanDisplayState(),
        announcements: List<AnnouncementDisplay> = emptyList(),
        fridays: List<FridayDisplay> = emptyList(),
        priority: PriorityMoment = PriorityMoment(PriorityState.NORMAL_ROTATION),
        audioCue: AudioCue? = null,
        isFriday: Boolean = false,
    ): DisplayFrame = DisplayFrame(
        now = now,
        prayerRows = prayerRows,
        nextPrayer = next,
        countdownSeconds = 3_600,
        priority = priority,
        announcements = announcements,
        fridays = fridays,
        auxiliaryRows = auxiliaryRows,
        ramadhan = ramadhan,
        audioCue = audioCue,
        isFriday = isFriday,
        hasData = prayerRows.isNotEmpty(),
    )

    private fun row(prayer: PrayerName, time: LocalTime): PrayerRow =
        PrayerRow(prayer = prayer, time = time, isNext = false, isMissing = false)

    private fun auxiliary(name: AuxiliaryTimeName, time: LocalTime): AuxiliaryRow =
        AuxiliaryRow(name = name, time = time)

    private fun upcoming(
        prayer: PrayerName,
        date: LocalDate,
        time: LocalTime,
    ): UpcomingPrayer {
        val azan = date.atTime(time).atZone(zone).toInstant()
        return UpcomingPrayer(prayer = prayer, date = date, azan = azan, iqamah = azan.plusSeconds(300))
    }

    private fun friday(date: LocalDate, topic: String): FridayDisplay =
        FridayDisplay(date = date, topic = topic, roles = emptyMap<FridayRole, String?>())

    private fun moment(state: PriorityState, friday: Boolean = false): PriorityMoment =
        PriorityMoment(state = state, friday = friday)

    private fun audioCue(): AudioCue {
        val start = now.toInstant()
        return AudioCue(
            key = "test",
            title = "Tarhim",
            source = "/tmp/tarhim.mp3",
            loop = false,
            prayer = PrayerName.ZUHUR,
            startAt = start,
            stopAt = start.plusSeconds(60),
            kind = AudioCueKind.PRE_PRAYER,
        )
    }
}
