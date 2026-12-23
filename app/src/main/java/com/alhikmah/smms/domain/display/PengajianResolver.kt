package com.alhikmah.smms.domain.display

import com.alhikmah.smms.domain.model.PengajianEvent
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Banner chosen for the TV, already resolved to a concrete time window. */
data class PengajianBanner(
    val id: String,
    val title: String,
    val imagePath: String,
    val imageVersion: Long?,
    val windowStart: Instant,
    val windowEnd: Instant,
)

/**
 * Pengajian state for the display frame. [banner] is the event shown as the full-screen
 * `PENGAJIAN` slide on its own date; [focusActive] means the running focus-mode event takes over
 * every other slide and suspends automatic audio and power automation.
 */
data class PengajianDisplayState(
    val banner: PengajianBanner? = null,
    val focusActive: Boolean = false,
) {
    val active: Boolean get() = banner != null
}

/**
 * Pure pengajian resolver. Only events on [today] whose banner file still exists are eligible.
 * When several events share a date the banner is picked deterministically: the running event with
 * focus mode first, then the earliest running event, then the next event of the day, and finally
 * the last event of the day.
 */
object PengajianResolver {
    fun resolve(
        events: List<PengajianEvent>,
        today: LocalDate,
        now: Instant,
        zone: ZoneId,
        existingPaths: Set<String>,
    ): PengajianDisplayState {
        val eligible = events
            .filter { it.isEnabled && it.date == today }
            .filter { event ->
                val path = event.imagePath
                path != null && path in existingPaths
            }
            .sortedWith(compareBy<PengajianEvent> { it.startTime }.thenBy { it.id })
        if (eligible.isEmpty()) return PengajianDisplayState()

        val running = eligible.filter { it.isRunningAt(now, zone) }
        val focus = running.firstOrNull { it.focusMode }
        val bannerEvent = focus
            ?: running.firstOrNull()
            ?: eligible.firstOrNull { it.windowStart(zone).isAfter(now) }
            ?: eligible.last()
        return PengajianDisplayState(
            banner = bannerEvent.toBanner(zone),
            focusActive = focus != null,
        )
    }

    private fun PengajianEvent.toBanner(zone: ZoneId): PengajianBanner = PengajianBanner(
        id = id,
        title = title,
        imagePath = imagePath.orEmpty(),
        imageVersion = imageVersion,
        windowStart = windowStart(zone),
        windowEnd = windowEnd(zone),
    )
}
