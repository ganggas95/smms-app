package com.alhikmah.smms.domain.display

import com.alhikmah.smms.domain.model.FridayService

/**
 * Friday information is not limited to Friday. The next configured service is shown in the normal
 * rotation on any day; the date is rendered explicitly by the TV slide.
 */
object FridayDisplaySelector {
    fun upcoming(services: List<FridayService>, limit: Int = 2): List<FridayService> =
        services.sortedWith(compareBy<FridayService> { it.date }.thenBy { it.id })
            .take(limit.coerceAtLeast(0))

    fun next(services: List<FridayService>): FridayService? = upcoming(services, 1).firstOrNull()
}
