package com.alhikmah.smms.platform.display

import com.alhikmah.smms.domain.display.CountdownCopy
import com.alhikmah.smms.domain.display.PriorityState
import com.alhikmah.smms.platform.AppClock
import java.time.Instant
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

@OptIn(ExperimentalCoroutinesApi::class)
class FocusPreviewControllerTest {
    private val clock = object : AppClock {
        override fun now(): Instant = Instant.ofEpochMilli(1_800_000_000_000L)
        override fun zone(): ZoneId = ZoneId.of("Asia/Makassar")
    }

    @Test
    fun `preview counts down ten seconds then clears`() = runTest {
        val controller = FocusPreviewControllerImpl(clock, this)
        val copy = CountdownCopy(title = "Tes", body = "Isi")
        controller.show(PriorityState.PRE_AZAN, copy, 40, 80)

        assertEquals(10, controller.state.value?.remainingSeconds)
        assertEquals(40, controller.state.value?.opacityPercent)
        assertEquals(80, controller.state.value?.panelOpacityPercent)

        advanceTimeBy(1_000)
        runCurrent()
        assertEquals(9, controller.state.value?.remainingSeconds)

        advanceTimeBy(9_000)
        runCurrent()
        assertNull(controller.state.value)
    }

    @Test
    fun `new preview resets the timer`() = runTest {
        val controller = FocusPreviewControllerImpl(clock, this)
        controller.show(PriorityState.PRE_AZAN, CountdownCopy(), 40, 100)
        advanceTimeBy(4_000)
        runCurrent()
        assertEquals(6, controller.state.value?.remainingSeconds)

        controller.show(PriorityState.FRIDAY_KHUTBAH, CountdownCopy(title = "Kedua"), 30, 70)
        assertEquals(10, controller.state.value?.remainingSeconds)
        assertEquals(PriorityState.FRIDAY_KHUTBAH, controller.state.value?.state)

        advanceTimeBy(10_000)
        runCurrent()
        assertNull(controller.state.value)
    }
}
