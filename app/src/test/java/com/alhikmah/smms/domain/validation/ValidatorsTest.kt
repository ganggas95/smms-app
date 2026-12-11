package com.alhikmah.smms.domain.validation

import com.alhikmah.smms.domain.model.Announcement
import com.alhikmah.smms.domain.model.DisplayConfig
import com.alhikmah.smms.domain.model.FridayConfig
import com.alhikmah.smms.domain.model.IqamahRule
import com.alhikmah.smms.domain.model.MosqueProfile
import com.alhikmah.smms.domain.model.Officer
import com.alhikmah.smms.domain.model.OfficerCategory
import com.alhikmah.smms.domain.model.PrayerName
import com.alhikmah.smms.domain.model.SlideType
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class ValidatorsTest {
    @Test
    fun `friday timing ranges are enforced`() {
        assertNull(
            Validators.fridayConfig(
                FridayConfig(
                    preAzanSeconds = 30,
                    azanMinutes = 5,
                    khutbahMinutes = 15,
                    shalatMinutes = 5,
                ),
            ),
        )
        assertNull(
            Validators.fridayConfig(
                FridayConfig(
                    preAzanSeconds = 60,
                    azanMinutes = 30,
                    khutbahMinutes = 20,
                    shalatMinutes = 10,
                ),
            ),
        )
        assertNotNull(Validators.fridayConfig(FridayConfig(preAzanSeconds = 29)))
        assertNotNull(Validators.fridayConfig(FridayConfig(preAzanSeconds = 61)))
        assertNotNull(Validators.fridayConfig(FridayConfig(azanMinutes = 4)))
        assertNotNull(Validators.fridayConfig(FridayConfig(azanMinutes = 31)))
        assertNotNull(Validators.fridayConfig(FridayConfig(khutbahMinutes = 14)))
        assertNotNull(Validators.fridayConfig(FridayConfig(khutbahMinutes = 21)))
        assertNotNull(Validators.fridayConfig(FridayConfig(shalatMinutes = 4)))
        assertNotNull(Validators.fridayConfig(FridayConfig(shalatMinutes = 11)))
    }

    @Test
    fun `valid mosque profile passes`() {
        val profile = MosqueProfile(
            name = "Masjid Al-Hikmah",
            latitude = -5.1477,
            longitude = 119.4327,
            timezone = "Asia/Makassar",
        )

        assertNull(Validators.mosque(profile))
    }

    @Test
    fun `mosque rejects invalid coordinates and timezone`() {
        assertNotNull(Validators.mosque(MosqueProfile(name = "A", latitude = 91.0)))
        assertNotNull(Validators.mosque(MosqueProfile(name = "A", longitude = -181.0)))
        assertNotNull(Validators.mosque(MosqueProfile(name = "A", timezone = "Mars/Olympus")))
    }

    @Test
    fun `mosque rejects empty name and hijri offset out of range`() {
        assertNotNull(Validators.mosque(MosqueProfile(name = "  ")))
        assertNotNull(Validators.mosque(MosqueProfile(name = "A", hijriOffsetDays = 3)))
    }

    @Test
    fun `iqamah interval is bounded`() {
        assertNull(Validators.iqamah(IqamahRule(PrayerName.SUBUH, 20)))
        assertNotNull(Validators.iqamah(IqamahRule(PrayerName.SUBUH, -1)))
        assertNotNull(Validators.iqamah(IqamahRule(PrayerName.SUBUH, 61)))
    }

    @Test
    fun `officer name and notes are validated`() {
        val valid = Officer(id = "1", name = "Ustaz Ahmad", category = OfficerCategory.IMAM)
        assertNull(Validators.officer(valid))
        assertNotNull(Validators.officer(valid.copy(name = "A")))
        assertNotNull(Validators.officer(valid.copy(notes = "x".repeat(501))))
    }

    @Test
    fun `announcement window must be coherent`() {
        val valid = Announcement(
            id = "1",
            title = "Kajian",
            content = "Kajian rutin",
            startAt = 1_000L,
            endAt = 2_000L,
        )
        assertNull(Validators.announcement(valid))
        assertNotNull(Validators.announcement(valid.copy(endAt = 500L)))
        assertNotNull(Validators.announcement(valid.copy(title = " ")))
        assertNotNull(Validators.announcement(valid.copy(priority = 101)))
    }

    @Test
    fun `display duration is bounded`() {
        assertNull(Validators.displayConfig(DisplayConfig(SlideType.PRAYER, 30, true, 0)))
        assertNotNull(Validators.displayConfig(DisplayConfig(SlideType.PRAYER, 4, true, 0)))
        assertNotNull(Validators.displayConfig(DisplayConfig(SlideType.PRAYER, 3601, true, 0)))
    }

    @Test
    fun `prayer time parser accepts HH mm only`() {
        assertNotNull(Validators.parsePrayerTime("04:45"))
        assertNull(Validators.parsePrayerTime("25:00"))
        assertNull(Validators.parsePrayerTime("bukan waktu"))
    }
}
