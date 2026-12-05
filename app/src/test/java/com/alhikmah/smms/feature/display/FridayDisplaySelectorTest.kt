package com.alhikmah.smms.feature.display

import com.alhikmah.smms.domain.display.FridayDisplaySelector
import com.alhikmah.smms.domain.model.FridayService
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class FridayDisplaySelectorTest {
    @Test
    fun `upcoming Friday is selected on a non-Friday day`() {
        val saturday = LocalDate.of(2026, 12, 5)
        val nextFriday = FridayService(id = "next", date = LocalDate.of(2026, 12, 11))
        val laterFriday = FridayService(id = "later", date = LocalDate.of(2026, 12, 18))

        val selected = FridayDisplaySelector.next(listOf(laterFriday, nextFriday))

        assertEquals(nextFriday, selected)
        assertEquals(saturday.plusDays(6), selected?.date)
        assertEquals(listOf(nextFriday, laterFriday), FridayDisplaySelector.upcoming(listOf(laterFriday, nextFriday)))
    }

    @Test
    fun `no service gives no Friday slide`() {
        assertNull(FridayDisplaySelector.next(emptyList()))
    }
}
