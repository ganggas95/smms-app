package com.alhikmah.smms.platform.display

import com.alhikmah.smms.domain.settings.AppSettingKeys
import com.alhikmah.smms.server.FakeSettingsRepository
import com.alhikmah.smms.server.FakeStore
import com.alhikmah.smms.server.TestClock
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

class TvDisplayResolutionStoreTest {
    private val store = FakeStore()
    private val settings = FakeSettingsRepository(store)
    private val clock = TestClock(Instant.parse("2026-12-05T00:00:00Z"))
    private val subject = TvDisplayResolutionStore(settings, clock)

    @Test
    fun `missing resolution is undetected`() = runBlocking {
        assertNull(subject.current())
    }

    @Test
    fun `record persists the resolution and timestamp`() = runBlocking {
        subject.record(1920, 1080)

        val value = subject.current()
        assertTrue(value!!.detected)
        assertEquals(1920, value.width)
        assertEquals(1080, value.height)
        assertEquals(clock.nowMillis(), value.detectedAtMillis)
        assertEquals("1920", store.settings[AppSettingKeys.DISPLAY_TV_WIDTH])
        assertEquals("1080", store.settings[AppSettingKeys.DISPLAY_TV_HEIGHT])
    }

    @Test
    fun `unchanged resolution does not rewrite the timestamp`() = runBlocking {
        subject.record(1920, 1080)
        val first = store.settings[AppSettingKeys.DISPLAY_TV_DETECTED_AT]

        clock.advanceMillis(60_000)
        subject.record(1920, 1080)

        assertEquals(first, store.settings[AppSettingKeys.DISPLAY_TV_DETECTED_AT])
    }

    @Test
    fun `changing resolution refreshes the timestamp`() = runBlocking {
        subject.record(1920, 1080)
        clock.advanceMillis(60_000)
        subject.record(3840, 2160)

        val value = subject.current()
        assertEquals(3840, value!!.width)
        assertEquals(2160, value.height)
        assertEquals(clock.nowMillis(), value.detectedAtMillis)
    }

    @Test
    fun `invalid sizes are ignored`() = runBlocking {
        subject.record(0, 0)
        subject.record(-1, 1080)

        assertNull(subject.current())
    }

    @Test
    fun `partially stored resolution is treated as undetected`() = runBlocking {
        settings.put(AppSettingKeys.DISPLAY_TV_WIDTH, "1920")

        assertNull(subject.current())
    }
}
