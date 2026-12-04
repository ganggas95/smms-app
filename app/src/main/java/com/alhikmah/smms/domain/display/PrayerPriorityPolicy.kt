package com.alhikmah.smms.domain.display

import com.alhikmah.smms.domain.model.PrayerName
import com.alhikmah.smms.domain.schedule.PrayerTimeline
import com.alhikmah.smms.domain.schedule.UpcomingPrayer
import java.time.Instant
import java.time.LocalDate

enum class PriorityState {
    NORMAL_ROTATION,
    PRE_AZAN,
    AZAN_TIME,
    PRE_IQAMAH,
    IQAMAH_TIME,
    RECOVERY,
}

data class PriorityThresholds(
    val preAzanMinutes: Int = 10,
    val azanMinutes: Int = 2,
    val iqamahMinutes: Int = 5,
    val recoveryMinutes: Int = 5,
) {
    init {
        require(preAzanMinutes >= 0) { "preAzanMinutes must be >= 0" }
        require(azanMinutes >= 0) { "azanMinutes must be >= 0" }
        require(iqamahMinutes >= 0) { "iqamahMinutes must be >= 0" }
        require(recoveryMinutes >= 0) { "recoveryMinutes must be >= 0" }
    }
}

data class PriorityMoment(
    val state: PriorityState,
    val prayer: PrayerName? = null,
    val prayerDate: LocalDate? = null,
    val windowStart: Instant? = null,
    val windowEnd: Instant? = null,
    val upcoming: UpcomingPrayer? = null,
) {
    val isPriority: Boolean get() = state != PriorityState.NORMAL_ROTATION
}

/**
 * Visual priority state machine. It only decides what should be shown; it never plays audio and
 * never blocks the server or the countdown.
 */
class PrayerPriorityPolicy(
    private val thresholds: PriorityThresholds = PriorityThresholds(),
) {
    fun evaluate(now: Instant, timeline: PrayerTimeline): PriorityMoment {
        for (event in timeline.events) {
            val moment = evaluateEvent(now, event)
            if (moment != null) {
                return PriorityMoment(
                    state = moment.first,
                    prayer = event.prayer,
                    prayerDate = event.date,
                    windowStart = moment.second,
                    windowEnd = moment.third,
                    upcoming = timeline.upcoming,
                )
            }
        }
        return PriorityMoment(
            state = PriorityState.NORMAL_ROTATION,
            upcoming = timeline.upcoming,
        )
    }

    private fun evaluateEvent(
        now: Instant,
        event: UpcomingPrayer,
    ): Triple<PriorityState, Instant, Instant>? {
        val preAzanStart = event.azan.minusSeconds(thresholds.preAzanMinutes * 60L)
        val azanEnd = event.azan.plusSeconds(thresholds.azanMinutes * 60L)
        val iqamahEnd = event.iqamah.plusSeconds(thresholds.iqamahMinutes * 60L)
        val recoveryEnd = iqamahEnd.plusSeconds(thresholds.recoveryMinutes * 60L)

        val windows = buildList {
            add(Triple(PriorityState.PRE_AZAN, preAzanStart, event.azan))
            add(Triple(PriorityState.AZAN_TIME, event.azan, azanEnd))
            if (event.iqamah.isAfter(azanEnd)) {
                add(Triple(PriorityState.PRE_IQAMAH, azanEnd, event.iqamah))
            }
            add(Triple(PriorityState.IQAMAH_TIME, event.iqamah, iqamahEnd))
            add(Triple(PriorityState.RECOVERY, iqamahEnd, recoveryEnd))
        }

        return windows.firstOrNull { (_, start, end) ->
            !now.isBefore(start) && now.isBefore(end)
        }
    }
}
