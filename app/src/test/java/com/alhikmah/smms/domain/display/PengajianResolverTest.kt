package com.alhikmah.smms.domain.display

import com.alhikmah.smms.domain.model.PengajianEvent
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PengajianResolverTest {
    private val zone = ZoneId.of("Asia/Makassar")
    private val date = LocalDate.of(2027, 1, 15)

    private fun event(
        id: String = "p1",
        eventDate: LocalDate = date,
        start: String = "19:00",
        end: String = "21:00",
        focus: Boolean = false,
        enabled: Boolean = true,
        imagePath: String? = "/data/pengajian/$id.jpg",
    ): PengajianEvent = PengajianEvent(
        id = id,
        title = "Pengajian $id",
        date = eventDate,
        startTime = LocalTime.parse(start),
        endTime = LocalTime.parse(end),
        focusMode = focus,
        isEnabled = enabled,
        imageVersion = if (imagePath == null) null else 1L,
        imagePath = imagePath,
        createdAt = 1L,
        updatedAt = 1L,
    )

    private fun resolve(
        events: List<PengajianEvent>,
        now: Instant,
        existingPaths: Set<String> = events.mapNotNull { it.imagePath }.toSet(),
        today: LocalDate = date,
    ): PengajianDisplayState = PengajianResolver.resolve(
        events = events,
        today = today,
        now = now,
        zone = zone,
        existingPaths = existingPaths,
    )

    private fun wita(hour: Int, minute: Int = 0, dayOffset: Long = 0): Instant =
        date.plusDays(dayOffset).atTime(hour, minute).atZone(zone).toInstant()

    @Test
    fun `events on another date are ignored`() {
        val state = resolve(listOf(event(eventDate = date.plusDays(1))), wita(12))

        assertNull(state.banner)
        assertFalse(state.focusActive)
    }

    @Test
    fun `disabled events are ignored`() {
        val state = resolve(listOf(event(enabled = false)), wita(19, 30))

        assertNull(state.banner)
    }

    @Test
    fun `event without an existing banner file is ignored`() {
        val state = resolve(
            events = listOf(event(focus = true)),
            now = wita(19, 30),
            existingPaths = emptySet(),
        )

        assertNull(state.banner)
        assertFalse(state.focusActive)
    }

    @Test
    fun `event without a banner path is ignored`() {
        val state = resolve(
            events = listOf(event(imagePath = null)),
            now = wita(19, 30),
            existingPaths = emptySet(),
        )

        assertNull(state.banner)
    }

    @Test
    fun `focus window is inclusive at the start and exclusive at the end`() {
        val focus = event(focus = true)

        val atStart = resolve(listOf(focus), wita(19))
        assertTrue(atStart.focusActive)
        assertEquals("p1", atStart.banner?.id)

        val inside = resolve(listOf(focus), wita(20, 59))
        assertTrue(inside.focusActive)

        val atEnd = resolve(listOf(focus), wita(21))
        assertFalse(atEnd.focusActive)
        assertEquals("p1", atEnd.banner?.id)
    }

    @Test
    fun `focus requires the focus flag`() {
        val state = resolve(listOf(event(focus = false)), wita(19, 30))

        assertFalse(state.focusActive)
        assertEquals("p1", state.banner?.id)
    }

    @Test
    fun `focus ignores the active window outside the event time`() {
        val state = resolve(listOf(event(focus = true)), wita(12))

        assertFalse(state.focusActive)
        assertEquals("p1", state.banner?.id)
    }

    @Test
    fun `running focus event wins over a running non focus event`() {
        val state = resolve(
            listOf(
                event(id = "a", start = "18:00", end = "20:00", focus = false),
                event(id = "b", start = "19:00", end = "22:00", focus = true),
            ),
            wita(19, 30),
        )

        assertEquals("b", state.banner?.id)
        assertTrue(state.focusActive)
    }

    @Test
    fun `overlapping focus events pick the earliest start`() {
        val state = resolve(
            listOf(
                event(id = "b", start = "19:30", end = "22:00", focus = true),
                event(id = "a", start = "19:00", end = "22:00", focus = true),
            ),
            wita(20),
        )

        assertEquals("a", state.banner?.id)
    }

    @Test
    fun `before the first event the next event of the day is shown`() {
        val state = resolve(
            listOf(
                event(id = "evening", start = "19:00", end = "20:00"),
                event(id = "night", start = "22:00", end = "23:00"),
            ),
            wita(12),
        )

        assertEquals("evening", state.banner?.id)
        assertFalse(state.focusActive)
    }

    @Test
    fun `after the last event the last event of the day is shown`() {
        val state = resolve(
            listOf(
                event(id = "evening", start = "19:00", end = "20:00"),
                event(id = "night", start = "22:00", end = "23:00"),
            ),
            wita(23, 30),
        )

        assertEquals("night", state.banner?.id)
        assertFalse(state.focusActive)
    }

    @Test
    fun `running non focus event wins over the next event`() {
        val state = resolve(
            listOf(
                event(id = "running", start = "19:00", end = "21:00"),
                event(id = "next", start = "22:00", end = "23:00"),
            ),
            wita(19, 30),
        )

        assertEquals("running", state.banner?.id)
        assertFalse(state.focusActive)
    }

    @Test
    fun `banner carries the resolved window`() {
        val state = resolve(listOf(event(focus = true)), wita(19, 30))
        val banner = state.banner

        assertEquals("Pengajian p1", banner?.title)
        assertEquals(wita(19), banner?.windowStart)
        assertEquals(wita(21), banner?.windowEnd)
    }
}
