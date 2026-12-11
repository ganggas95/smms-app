package com.alhikmah.smms.domain.model

/**
 * Optional full-bleed image shown behind the ornamental focus card.
 * No image means the focus screen stays on the theme's solid background.
 */
data class FocusBackground(
    val opacityPercent: Int = DEFAULT_OPACITY,
    val panelOpacityPercent: Int = DEFAULT_PANEL_OPACITY,
    val imageVersion: Long? = null,
    val imagePath: String? = null,
) {
    val hasImage: Boolean get() = imagePath != null

    companion object {
        const val DEFAULT_OPACITY = 40
        const val DEFAULT_PANEL_OPACITY = 100
        const val MIN_OPACITY = 0
        const val MAX_OPACITY = 100
        const val MAX_IMAGE_BYTES = 8 * 1024 * 1024
    }
}
