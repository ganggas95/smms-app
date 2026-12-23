package com.alhikmah.smms.feature.display

import com.alhikmah.smms.domain.model.SlideType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class RunningTextPolicyTest {
    private val text = "Qur'an · QS. Al-Insyirah: 6"

    @Test
    fun `running text is hidden on friday slide`() {
        assertNull(RunningTextPolicy.visibleText(SlideType.FRIDAY, text, priorityActive = false))
    }

    @Test
    fun `running text stays visible on non friday slides`() {
        assertEquals(text, RunningTextPolicy.visibleText(SlideType.PRAYER, text, priorityActive = false))
        assertEquals(text, RunningTextPolicy.visibleText(SlideType.OFFICERS, text, priorityActive = false))
        assertEquals(text, RunningTextPolicy.visibleText(SlideType.ANNOUNCEMENTS, text, priorityActive = false))
    }

    @Test
    fun `running text is hidden on media and priority`() {
        assertNull(RunningTextPolicy.visibleText(SlideType.MEDIA, text, priorityActive = false))
        assertNull(RunningTextPolicy.visibleText(SlideType.PRAYER, text, priorityActive = true))
    }

    @Test
    fun `running text is hidden on the pengajian banner`() {
        assertNull(RunningTextPolicy.visibleText(SlideType.PENGAJIAN, text, priorityActive = false))
    }

    @Test
    fun `missing running text stays hidden`() {
        assertNull(RunningTextPolicy.visibleText(SlideType.PRAYER, null, priorityActive = false))
    }
}
