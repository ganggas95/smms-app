package com.alhikmah.smms.domain.display

import com.alhikmah.smms.domain.model.FridayService

/**
 * Friday information is not limited to Friday. The next configured service is shown in the normal
 * rotation on any day; the date is rendered explicitly by the TV slide.
 */
object FridayDisplaySelector {
    fun next(services: List<FridayService>): FridayService? =
        services.minWithOrNull(compareBy<FridayService> { it.date }.thenBy { it.id })
}
