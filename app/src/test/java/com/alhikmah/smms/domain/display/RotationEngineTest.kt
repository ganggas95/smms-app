package com.alhikmah.smms.domain.display

import com.alhikmah.smms.domain.model.SlideType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class RotationEngineTest {
    private val configs = listOf(
        SlideConfig(SlideType.PRAYER, 30, true, 0),
        SlideConfig(SlideType.OFFICERS, 15, true, 1),
        SlideConfig(SlideType.FRIDAY, 15, true, 2),
        SlideConfig(SlideType.ANNOUNCEMENTS, 20, true, 3),
    )

    @Test
    fun `skips slides without data`() {
        val plan = RotationEngine.plan(configs, SlideAvailability())

        assertEquals(listOf(SlideType.PRAYER), plan.slides.map { it.type })
    }

    @Test
    fun `includes slides that have data`() {
        val plan = RotationEngine.plan(
            configs,
            SlideAvailability(hasOfficers = true, hasFriday = true, hasAnnouncements = true),
        )

        assertEquals(
            listOf(SlideType.PRAYER, SlideType.OFFICERS, SlideType.FRIDAY, SlideType.ANNOUNCEMENTS),
            plan.slides.map { it.type },
        )
    }

    @Test
    fun `disabled and zero duration slides are skipped`() {
        val plan = RotationEngine.plan(
            configs.map {
                if (it.type == SlideType.OFFICERS) it.copy(enabled = false) else it
            } + SlideConfig(SlideType.PRAYER, 0, true, 4),
            SlideAvailability(hasOfficers = true, hasFriday = true, hasAnnouncements = true),
        )

        assertEquals(
            listOf(SlideType.PRAYER, SlideType.FRIDAY, SlideType.ANNOUNCEMENTS),
            plan.slides.map { it.type },
        )
    }

    @Test
    fun `prayer slide is always available as a fallback`() {
        val plan = RotationEngine.plan(
            listOf(SlideConfig(SlideType.OFFICERS, 15, false, 1)),
            SlideAvailability(hasOfficers = true),
        )

        assertEquals(listOf(SlideType.PRAYER), plan.slides.map { it.type })
        assertEquals(30, plan.slides.single().durationSeconds)
    }

    @Test
    fun `current slide follows durations and wraps`() {
        val plan = RotationEngine.plan(
            configs,
            SlideAvailability(hasOfficers = true, hasFriday = true, hasAnnouncements = true),
        )

        assertEquals(SlideType.PRAYER, RotationEngine.current(plan, 0)?.type)
        assertEquals(SlideType.PRAYER, RotationEngine.current(plan, 29_999)?.type)
        assertEquals(SlideType.OFFICERS, RotationEngine.current(plan, 30_000)?.type)
        assertEquals(SlideType.FRIDAY, RotationEngine.current(plan, 45_000)?.type)
        assertEquals(SlideType.ANNOUNCEMENTS, RotationEngine.current(plan, 60_000)?.type)
        assertEquals(SlideType.PRAYER, RotationEngine.current(plan, 80_000)?.type)
    }

    @Test
    fun `negative elapsed wraps safely`() {
        val plan = RotationEngine.plan(configs, SlideAvailability())

        assertEquals(SlideType.PRAYER, RotationEngine.current(plan, -1)?.type)
    }

    @Test
    fun `millis until next slide is the remaining duration`() {
        val plan = RotationEngine.plan(configs, SlideAvailability())

        assertEquals(10_000, RotationEngine.millisUntilNextSlide(plan, 20_000))
        assertEquals(30_000, RotationEngine.millisUntilNextSlide(plan, 0))
    }

    @Test
    fun `empty plan has no current slide`() {
        assertNull(RotationEngine.current(SlidePlan(emptyList()), 0))
    }

    @Test
    fun `tarawih slide is available only when data exists`() {
        val tarawihConfigs = listOf(
            SlideConfig(SlideType.PRAYER, 30, true, 0),
            SlideConfig(SlideType.TARAWIH, 15, true, 1),
        )

        val withoutData = RotationEngine.plan(tarawihConfigs, SlideAvailability())
        val withData = RotationEngine.plan(tarawihConfigs, SlideAvailability(hasTarawih = true))

        assertEquals(listOf(SlideType.PRAYER), withoutData.slides.map { it.type })
        assertEquals(listOf(SlideType.PRAYER, SlideType.TARAWIH), withData.slides.map { it.type })
    }

    @Test
    fun `pengajian slide is available only when a banner exists`() {
        val pengajianConfigs = listOf(
            SlideConfig(SlideType.PRAYER, 30, true, 0),
            SlideConfig(SlideType.PENGAJIAN, 20, true, 1),
        )

        val withoutBanner = RotationEngine.plan(pengajianConfigs, SlideAvailability())
        val withBanner = RotationEngine.plan(
            pengajianConfigs,
            SlideAvailability(hasPengajian = true),
        )

        assertEquals(listOf(SlideType.PRAYER), withoutBanner.slides.map { it.type })
        assertEquals(
            listOf(SlideType.PRAYER, SlideType.PENGAJIAN),
            withBanner.slides.map { it.type },
        )
    }
}
