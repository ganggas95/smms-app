package com.alhikmah.smms.platform.display

import com.alhikmah.smms.domain.model.DisplayResolution
import com.alhikmah.smms.domain.repository.SettingsRepository
import com.alhikmah.smms.domain.settings.AppSettingKeys
import com.alhikmah.smms.platform.AppClock

/**
 * Persists the resolution reported by the Android TV screen. The dashboard reads it through
 * `GET /api/v1/system/display` and uses it to validate pengajian banner uploads, so the value is
 * written only when it actually changes.
 */
class TvDisplayResolutionStore(
    private val settings: SettingsRepository,
    private val clock: AppClock,
) {
    suspend fun record(width: Int, height: Int) {
        if (width <= 0 || height <= 0) return
        val current = current()
        if (current != null && current.width == width && current.height == height) return
        settings.put(AppSettingKeys.DISPLAY_TV_WIDTH, width.toString())
        settings.put(AppSettingKeys.DISPLAY_TV_HEIGHT, height.toString())
        settings.put(AppSettingKeys.DISPLAY_TV_DETECTED_AT, clock.nowMillis().toString())
    }

    suspend fun current(): DisplayResolution? {
        val width = settings.get(AppSettingKeys.DISPLAY_TV_WIDTH)
            ?.toIntOrNull()
            ?.takeIf { it > 0 }
            ?: return null
        val height = settings.get(AppSettingKeys.DISPLAY_TV_HEIGHT)
            ?.toIntOrNull()
            ?.takeIf { it > 0 }
            ?: return null
        val detectedAt = settings.get(AppSettingKeys.DISPLAY_TV_DETECTED_AT)?.toLongOrNull()
        return DisplayResolution(width = width, height = height, detectedAtMillis = detectedAt)
    }
}
