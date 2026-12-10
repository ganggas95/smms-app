package com.alhikmah.smms.domain.model

enum class DisplayThemeId(val id: String) {
    AL_HIKMAH("AL_HIKMAH"),
    ZAMRUD_NABAWI("ZAMRUD_NABAWI"),
    NUSANTARA_HANGAT("NUSANTARA_HANGAT"),
    MINIMALIS_SIANG("MINIMALIS_SIANG"),
    KUBAH_MALAM("KUBAH_MALAM"),
    MONOKROM_KONTRAS("MONOKROM_KONTRAS"),
    SINEMATIK("SINEMATIK"),
    ;

    companion object {
        val DEFAULT: DisplayThemeId = AL_HIKMAH

        fun fromId(value: String?): DisplayThemeId? =
            entries.firstOrNull { it.id.equals(value.orEmpty().trim(), ignoreCase = true) }

        fun resolve(value: String?): DisplayThemeId = fromId(value) ?: DEFAULT
    }
}
