package com.alhikmah.smms.domain.model

enum class BackgroundMode(val id: String) {
    THEME("THEME"),
    COLOR("COLOR"),
    IMAGE("IMAGE"),
    ;

    companion object {
        fun fromId(value: String?): BackgroundMode? =
            entries.firstOrNull { it.id.equals(value.orEmpty(), ignoreCase = true) }
    }
}

/**
 * Global TV background. [imagePath] is an internal file path and must never be sent to the API.
 */
data class DisplayBackground(
    val mode: BackgroundMode = BackgroundMode.THEME,
    val colorHex: String = DEFAULT_COLOR,
    val dimPercent: Int = DEFAULT_DIM,
    val imageVersion: Long? = null,
    val imagePath: String? = null,
) {
    companion object {
        const val DEFAULT_COLOR = "#06131A"
        const val DEFAULT_DIM = 40
        const val MAX_DIM = 80
        const val MIN_DIM = 0
        const val MAX_IMAGE_BYTES = 8 * 1024 * 1024
        val COLOR_PATTERN = Regex("^#[0-9A-Fa-f]{6}$")
    }
}
