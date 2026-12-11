package com.alhikmah.smms.feature.display

import com.alhikmah.smms.domain.display.CountdownCopy
import com.alhikmah.smms.domain.display.DEFAULT_AZAN_TITLE
import com.alhikmah.smms.domain.display.DEFAULT_FRIDAY_KHUTBAH_TITLE
import com.alhikmah.smms.domain.display.DEFAULT_FRIDAY_SHALAT_TITLE
import com.alhikmah.smms.domain.display.DEFAULT_IQAMAH_TITLE
import com.alhikmah.smms.domain.display.DEFAULT_PRE_AZAN_TITLE
import com.alhikmah.smms.domain.display.DEFAULT_PRE_IQAMAH_TITLE
import com.alhikmah.smms.domain.display.DEFAULT_RECOVERY_TITLE
import com.alhikmah.smms.domain.display.PriorityState
import com.alhikmah.smms.domain.model.FridayRole
import java.time.Instant

internal data class FocusOfficer(
    val label: String,
    val name: String,
)

internal data class FocusScreenContent(
    val copy: CountdownCopy,
    val fallbackTitle: String,
    val target: Instant?,
    val prayerLabel: String,
    val officers: List<FocusOfficer> = emptyList(),
)

/**
 * Chooses the copy, fallback title, target time and prayer label for every full-screen priority
 * state. Pre states count down to the event; the remaining states count down to the end of the
 * current phase, so `{jam}` points at the phase start.
 */
internal fun focusScreenContent(frame: DisplayFrame): FocusScreenContent? {
    val state = frame.priority.state
    if (state == PriorityState.NORMAL_ROTATION) return null
    val prayerLabel = if (frame.priority.friday) {
        "Jumat"
    } else {
        frame.priority.prayer?.label ?: "Shalat"
    }
    val fridayRoles = if (frame.priority.friday) {
        frame.fridays.firstOrNull { it.date == frame.priority.prayerDate }?.roles
    } else {
        null
    }
    val normalRow = frame.officerRows.firstOrNull { it.prayer == frame.priority.prayer }
    fun officer(label: String, name: String?): List<FocusOfficer> =
        name?.trim()?.takeIf { it.isNotEmpty() }?.let { listOf(FocusOfficer(label, it)) }.orEmpty()

    val officers = when (state) {
        PriorityState.PRE_AZAN,
        PriorityState.AZAN_TIME,
        PriorityState.PRE_IQAMAH,
        PriorityState.IQAMAH_TIME,
        -> officer(
            "Muazin",
            if (frame.priority.friday) fridayRoles?.get(FridayRole.MUAZIN) else normalRow?.muazin,
        )

        PriorityState.RECOVERY -> officer(
            "Imam",
            if (frame.priority.friday) fridayRoles?.get(FridayRole.IMAM) else normalRow?.imam,
        )

        PriorityState.FRIDAY_KHUTBAH -> officer("Khatib", fridayRoles?.get(FridayRole.KHATIB))
        PriorityState.FRIDAY_SHALAT -> officer("Imam", fridayRoles?.get(FridayRole.IMAM))
        PriorityState.NORMAL_ROTATION -> emptyList()
    }

    fun content(
        copy: CountdownCopy,
        fallbackTitle: String,
        target: Instant?,
    ): FocusScreenContent = FocusScreenContent(
        copy = copy,
        fallbackTitle = fallbackTitle,
        target = target,
        prayerLabel = prayerLabel,
        officers = officers,
    )
    val start = frame.priority.windowStart ?: frame.priority.windowEnd
    val end = frame.priority.windowEnd
    return when (state) {
        PriorityState.PRE_AZAN -> content(
            frame.countdownWording.preAzan,
            DEFAULT_PRE_AZAN_TITLE,
            end,
        )
        PriorityState.AZAN_TIME -> content(
            frame.countdownWording.azan,
            DEFAULT_AZAN_TITLE,
            start,
        )
        PriorityState.PRE_IQAMAH -> content(
            frame.countdownWording.preIqamah,
            DEFAULT_PRE_IQAMAH_TITLE,
            end,
        )
        PriorityState.IQAMAH_TIME -> content(
            frame.countdownWording.iqamah,
            DEFAULT_IQAMAH_TITLE,
            start,
        )
        PriorityState.RECOVERY -> content(
            frame.countdownWording.recovery,
            DEFAULT_RECOVERY_TITLE,
            start,
        )
        PriorityState.FRIDAY_KHUTBAH -> content(
            frame.countdownWording.fridayKhutbah,
            DEFAULT_FRIDAY_KHUTBAH_TITLE,
            start,
        )
        PriorityState.FRIDAY_SHALAT -> content(
            frame.countdownWording.fridayShalat,
            DEFAULT_FRIDAY_SHALAT_TITLE,
            start,
        )
        PriorityState.NORMAL_ROTATION -> null
    }
}
