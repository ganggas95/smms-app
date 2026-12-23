package com.alhikmah.smms.feature.display

import com.alhikmah.smms.domain.model.SlideType

/**
 * Decides whether the running text belongs on the current slide. Kept pure so the visibility
 * rules can be tested without Compose.
 */
internal object RunningTextPolicy {
    fun visibleText(
        slide: SlideType,
        text: String?,
        priorityActive: Boolean,
    ): String? = text?.takeIf {
        !priorityActive &&
            slide != SlideType.MEDIA &&
            slide != SlideType.FRIDAY &&
            slide != SlideType.PENGAJIAN
    }
}
