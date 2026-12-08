package com.alhikmah.smms.domain.display

import com.alhikmah.smms.domain.model.PrayerName
import com.alhikmah.smms.domain.model.RamadhanConfig
import com.alhikmah.smms.domain.model.RamadhanOfficerAssignment
import com.alhikmah.smms.domain.model.RamadhanRole
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RamadhanResolverTest {
    private val zone = ZoneId.of("Asia/Makassar")
    private val firstNight = LocalDate.of(2027, 2, 17)
    private val config = RamadhanConfig(
        firstNightDate = firstNight,
        nights = 30,
        imsakOffsetMinutes = 10,
        imsak20AssetId = "audio-20",
        imsak10AssetId = "audio-10",
        imsak5AssetId = "audio-5",
        imsakNowAssetId = "audio-now",
    )
    private val prayerTimes = mapOf(PrayerName.SUBUH to LocalTime.parse("04:18"))
    private val assignments = listOf(
        RamadhanOfficerAssignment("a1", firstNight, RamadhanRole.IMAM, "o-imam"),
        RamadhanOfficerAssignment("a2", firstNight, RamadhanRole.BILAL, "o-bilal"),
        RamadhanOfficerAssignment("a3", firstNight.plusDays(1), RamadhanRole.DOA, "o-doa"),
    )
    private val officerNames = mapOf(
        "o-imam" to "Ustaz Ahmad",
        "o-bilal" to "Bilal Hasan",
        "o-doa" to "Ustaz Yusuf",
    )

    @Test
    fun `active range starts on first tarawih night and ends on last fasting day`() {
        assertTrue(config.isActiveOn(firstNight))
        assertTrue(config.isActiveOn(firstNight.plusDays(30)))
        assertFalse(config.isActiveOn(firstNight.minusDays(1)))
        assertFalse(config.isActiveOn(firstNight.plusDays(31)))
        assertFalse(config.copy(enabled = false).isActiveOn(firstNight))
    }

    @Test
    fun `imsak starts the morning after first night`() {
        assertFalse(config.isImsakDay(firstNight))
        assertTrue(config.isImsakDay(firstNight.plusDays(1)))
        assertTrue(config.isImsakDay(firstNight.plusDays(30)))
        assertFalse(config.isImsakDay(firstNight.plusDays(31)))
    }

    @Test
    fun `first night exposes tonight and next night rosters`() {
        val now = firstNight.atTime(20, 0).atZone(zone).toInstant()
        val state = RamadhanResolver.resolve(
            config = config,
            today = firstNight,
            now = now,
            zone = zone,
            prayerTimes = prayerTimes,
            auxiliaryImsak = null,
            assignments = assignments,
            officerNames = officerNames,
        )

        assertTrue(state.active)
        assertNull(state.imsak)
        assertNull(state.imsakSchedule)
        assertEquals(2, state.tarawih.size)
        assertEquals(1, state.tarawih[0].nightIndex)
        assertEquals("Ustaz Ahmad", state.tarawih[0].roles[RamadhanRole.IMAM])
        assertEquals("Bilal Hasan", state.tarawih[0].roles[RamadhanRole.BILAL])
        assertNull(state.tarawih[0].roles[RamadhanRole.DOA])
        assertEquals(2, state.tarawih[1].nightIndex)
        assertEquals("Ustaz Yusuf", state.tarawih[1].roles[RamadhanRole.DOA])
        assertTrue(state.hasTarawih)
    }

    @Test
    fun `imsak time and countdown use auxiliary data`() {
        val date = firstNight.plusDays(1)
        val now = date.atTime(3, 58).atZone(zone).toInstant() // 10 minutes before 04:08
        val state = RamadhanResolver.resolve(
            config = config,
            today = date,
            now = now,
            zone = zone,
            prayerTimes = prayerTimes,
            auxiliaryImsak = LocalTime.parse("04:08"),
            assignments = emptyList(),
            officerNames = emptyMap(),
        )

        val imsak = assertNotNull(state.imsak)
        assertEquals(LocalTime.parse("04:08"), imsak.time)
        assertEquals(date.atTime(4, 8).atZone(zone).toInstant(), imsak.countdownTarget)
        val schedule = assertNotNull(state.imsakSchedule)
        assertEquals("audio-20", schedule.audio20AssetId)
        assertEquals("audio-now", schedule.audioNowAssetId)
    }

    @Test
    fun `imsak countdown is hidden outside the twenty minute window`() {
        val date = firstNight.plusDays(1)
        val early = RamadhanResolver.resolve(
            config = config,
            today = date,
            now = date.atTime(3, 47).atZone(zone).toInstant(),
            zone = zone,
            prayerTimes = prayerTimes,
            auxiliaryImsak = LocalTime.parse("04:08"),
            assignments = emptyList(),
            officerNames = emptyMap(),
        )
        val atImsak = RamadhanResolver.resolve(
            config = config,
            today = date,
            now = date.atTime(4, 8).atZone(zone).toInstant(),
            zone = zone,
            prayerTimes = prayerTimes,
            auxiliaryImsak = LocalTime.parse("04:08"),
            assignments = emptyList(),
            officerNames = emptyMap(),
        )

        assertNull(early.imsak?.countdownTarget)
        assertNull(atImsak.imsak?.countdownTarget)
    }

    @Test
    fun `imsak falls back to subuh offset`() {
        val date = firstNight.plusDays(2)
        val state = RamadhanResolver.resolve(
            config = config,
            today = date,
            now = date.atTime(4, 0).atZone(zone).toInstant(),
            zone = zone,
            prayerTimes = prayerTimes,
            auxiliaryImsak = null,
            assignments = emptyList(),
            officerNames = emptyMap(),
        )

        assertEquals(LocalTime.parse("04:08"), state.imsak?.time)
        val schedule = assertNotNull(state.imsakSchedule)
        assertEquals(date.atTime(4, 8).atZone(zone).toInstant(), schedule.imsakAt)
    }

    @Test
    fun `missing prayer schedule omits imsak without crashing`() {
        val date = firstNight.plusDays(1)
        val state = RamadhanResolver.resolve(
            config = config,
            today = date,
            now = Instant.parse("2027-02-18T20:00:00Z"),
            zone = zone,
            prayerTimes = emptyMap(),
            auxiliaryImsak = null,
            assignments = emptyList(),
            officerNames = emptyMap(),
        )

        assertNull(state.imsak)
        assertNull(state.imsakSchedule)
    }

    @Test
    fun `unconfigured ramadhan is inactive`() {
        val state = RamadhanResolver.resolve(
            config = RamadhanConfig(firstNightDate = null),
            today = firstNight,
            now = Instant.parse("2027-02-17T13:00:00Z"),
            zone = zone,
            prayerTimes = prayerTimes,
            auxiliaryImsak = null,
            assignments = emptyList(),
            officerNames = emptyMap(),
        )

        assertFalse(state.active)
        assertTrue(state.tarawih.isEmpty())
        assertNull(state.imsak)
    }
}
