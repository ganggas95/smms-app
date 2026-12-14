package com.alhikmah.smms.domain.model

enum class InspirationCategory(val id: String, val label: String) {
    QUOTE("QUOTE", "Kata Mutiara"),
    HADITH("HADITH", "Hadis"),
    QURAN("QURAN", "Ayat Qur'an"),
    ;

    companion object {
        fun fromId(value: String?): InspirationCategory? =
            entries.firstOrNull { it.id.equals(value.orEmpty(), ignoreCase = true) }
    }
}

data class InspirationItem(
    val id: String,
    val category: InspirationCategory,
    val arabicText: String? = null,
    val text: String,
    val source: String? = null,
    val sortOrder: Int = 0,
    val isActive: Boolean = true,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val fridayOnly: Boolean = false,
    val ramadhanOnly: Boolean = false,
)

enum class MediaKind(val id: String) {
    AUDIO("AUDIO"),
    VIDEO("VIDEO"),
    ;

    companion object {
        fun fromId(value: String?): MediaKind? =
            entries.firstOrNull { it.id.equals(value.orEmpty(), ignoreCase = true) }
    }
}

enum class MediaCategory(val id: String, val label: String) {
    QURAN("QURAN", "Qur'an"),
    TILAWAH("TILAWAH", "Tilawah"),
    TARHIM("TARHIM", "Tarhim"),
    SHOLAWAT("SHOLAWAT", "Sholawat"),
    ADZAN("ADZAN", "Azan"),
    IQAMAH("IQAMAH", "Iqamah"),
    IMSAK("IMSAK", "Imsak"),
    ;

    companion object {
        fun fromId(value: String?): MediaCategory? =
            entries.firstOrNull { it.id.equals(value.orEmpty(), ignoreCase = true) }
    }
}

enum class MediaSourceType(val id: String) {
    URL("URL"),
    FILE("FILE"),
    YOUTUBE("YOUTUBE"),
    ;

    companion object {
        fun fromId(value: String?): MediaSourceType? =
            entries.firstOrNull { it.id.equals(value.orEmpty(), ignoreCase = true) }
    }
}

enum class MediaPresentation(val id: String) {
    ROTATION("ROTATION"),
    TAKEOVER("TAKEOVER"),
    ;

    companion object {
        fun fromId(value: String?): MediaPresentation? =
            entries.firstOrNull { it.id.equals(value.orEmpty(), ignoreCase = true) }
    }
}

data class MediaAsset(
    val id: String,
    val kind: MediaKind,
    val category: MediaCategory? = null,
    val title: String,
    val sourceType: MediaSourceType = MediaSourceType.FILE,
    val url: String? = null,
    val filePath: String? = null,
    val mimeType: String? = null,
    val sizeBytes: Long = 0L,
    val durationMs: Long? = null,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
)

data class AudioEvent(
    val prayer: PrayerName,
    val assetId: String? = null,
    val leadMinutes: Int = 15,
    val loop: Boolean = false,
    val enabled: Boolean = false,
    val updatedAt: Long = 0L,
    val assetIds: List<String> = emptyList(),
)

data class AudioPriorityEvent(
    val prayer: PrayerName,
    val assetId: String? = null,
    val leadMinutes: Int = 15,
    val loop: Boolean = false,
    val enabled: Boolean = false,
    val updatedAt: Long = 0L,
    val assetIds: List<String> = emptyList(),
)

/** Slot keys for the generic pre-azan audio playlist table. */
object AudioPlaylistSlot {
    const val MAX_TRACKS = 20
    const val FRIDAY_MAIN = "FRIDAY:MAIN"
    const val FRIDAY_TARHIM = "FRIDAY:TARHIM"

    fun event(prayer: PrayerName): String = "EVENT:${prayer.id}"

    fun priority(prayer: PrayerName): String = "PRIORITY:${prayer.id}"
}

enum class AudioMarkerKind(val id: String) {
    AZAN("AZAN"),
    IQAMAH("IQAMAH"),
}

/**
 * One slot per prayer for the azan marker, plus one shared slot for iqamah. Markers fire once at
 * the exact instant and are independent of the pre-prayer audio events.
 */
enum class AudioMarkerSlot(
    val id: String,
    val label: String,
    val kind: AudioMarkerKind,
    val prayer: PrayerName? = null,
) {
    AZAN_SUBUH("AZAN_SUBUH", "Azan Subuh", AudioMarkerKind.AZAN, PrayerName.SUBUH),
    AZAN_ZUHUR("AZAN_ZUHUR", "Azan Zuhur", AudioMarkerKind.AZAN, PrayerName.ZUHUR),
    AZAN_ASAR("AZAN_ASAR", "Azan Asar", AudioMarkerKind.AZAN, PrayerName.ASAR),
    AZAN_MAGRIB("AZAN_MAGRIB", "Azan Magrib", AudioMarkerKind.AZAN, PrayerName.MAGRIB),
    AZAN_ISYA("AZAN_ISYA", "Azan Isya", AudioMarkerKind.AZAN, PrayerName.ISYA),
    IQAMAH("IQAMAH", "Iqamah (semua shalat)", AudioMarkerKind.IQAMAH),
    ;

    companion object {
        fun fromId(value: String?): AudioMarkerSlot? =
            entries.firstOrNull { it.id.equals(value.orEmpty().trim(), ignoreCase = true) }

        val azanSlots: List<AudioMarkerSlot> = entries.filter { it.kind == AudioMarkerKind.AZAN }
    }
}

data class AudioMarker(
    val slot: AudioMarkerSlot,
    val assetId: String? = null,
    val enabled: Boolean = false,
    val updatedAt: Long = 0L,
)

data class MediaSlide(
    val id: String,
    val title: String,
    val sourceType: MediaSourceType,
    val url: String? = null,
    val assetId: String? = null,
    val presentation: MediaPresentation = MediaPresentation.ROTATION,
    val durationSeconds: Int = 30,
    val activeFrom: Long? = null,
    val activeUntil: Long? = null,
    val priority: Int = 0,
    val enabled: Boolean = true,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
)
