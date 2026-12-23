package com.alhikmah.smms.domain.display

import com.alhikmah.smms.domain.model.SlideType

data class SlideConfig(
    val type: SlideType,
    val durationSeconds: Int,
    val enabled: Boolean = true,
    val order: Int,
)

data class SlideAvailability(
    val hasOfficers: Boolean = false,
    val hasFriday: Boolean = false,
    val hasTarawih: Boolean = false,
    val hasAnnouncements: Boolean = false,
    val hasMedia: Boolean = false,
    val hasPengajian: Boolean = false,
)

data class SlidePlan(val slides: List<SlideConfig>) {
    val totalSeconds: Int get() = slides.sumOf { it.durationSeconds }

    val isEmpty: Boolean get() = slides.isEmpty()
}

/**
 * Pure rotation planner. Timers stay in the UI layer; this object only decides which slides are
 * eligible and which one is active for a given elapsed time.
 */
object RotationEngine {
    private const val FALLBACK_PRAYER_SECONDS = 30

    fun plan(
        configs: List<SlideConfig>,
        availability: SlideAvailability,
    ): SlidePlan {
        val selected = configs
            .filter { it.enabled && it.durationSeconds > 0 && isAvailable(it.type, availability) }
            .sortedBy { it.order }

        val withoutPrayer = selected.filter { it.type != SlideType.PRAYER }
        val prayer = selected.firstOrNull { it.type == SlideType.PRAYER }
            ?: SlideConfig(
                type = SlideType.PRAYER,
                durationSeconds = FALLBACK_PRAYER_SECONDS,
                enabled = true,
                order = -1,
            )

        return SlidePlan((listOf(prayer) + withoutPrayer).sortedBy { it.order })
    }

    fun current(plan: SlidePlan, elapsedMillis: Long): SlideConfig? {
        if (plan.isEmpty) return null
        val totalMillis = plan.totalSeconds * 1_000L
        if (totalMillis <= 0) return null
        var position = elapsedMillis % totalMillis
        if (position < 0) position += totalMillis

        var consumed = 0L
        for (slide in plan.slides) {
            val duration = slide.durationSeconds * 1_000L
            if (position < consumed + duration) return slide
            consumed += duration
        }
        return plan.slides.lastOrNull()
    }

    fun millisUntilNextSlide(plan: SlidePlan, elapsedMillis: Long): Long {
        if (plan.isEmpty) return 0L
        val current = current(plan, elapsedMillis) ?: return 0L
        val totalMillis = plan.totalSeconds * 1_000L
        if (totalMillis <= 0) return 0L
        var position = elapsedMillis % totalMillis
        if (position < 0) position += totalMillis

        var consumed = 0L
        for (slide in plan.slides) {
            val duration = slide.durationSeconds * 1_000L
            if (position < consumed + duration) {
                return (consumed + duration) - position
            }
            consumed += duration
        }
        return current.durationSeconds * 1_000L
    }

    private fun isAvailable(type: SlideType, availability: SlideAvailability): Boolean =
        when (type) {
            SlideType.PRAYER -> true
            SlideType.OFFICERS -> availability.hasOfficers
            SlideType.FRIDAY -> availability.hasFriday
            SlideType.TARAWIH -> availability.hasTarawih
            SlideType.ANNOUNCEMENTS -> availability.hasAnnouncements
            SlideType.MEDIA -> availability.hasMedia
            SlideType.PENGAJIAN -> availability.hasPengajian
        }
}
