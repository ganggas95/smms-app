package com.alhikmah.smms.domain.model

import java.time.LocalDate
import java.time.LocalTime

enum class PrayerName(val id: String, val label: String) {
    SUBUH("SUBUH", "Subuh"),
    ZUHUR("ZUHUR", "Zuhur"),
    ASAR("ASAR", "Asar"),
    MAGRIB("MAGRIB", "Magrib"),
    ISYA("ISYA", "Isya"),
    ;

    companion object {
        fun fromId(value: String): PrayerName? =
            entries.firstOrNull { it.id.equals(value, ignoreCase = true) }

        fun fromIdOrThrow(value: String): PrayerName =
            fromId(value) ?: throw IllegalArgumentException("Nama shalat tidak dikenal: $value")
    }
}

enum class OfficerCategory(val id: String, val label: String) {
    IMAM("IMAM", "Imam"),
    MUAZIN("MUAZIN", "Muazin"),
    KHATIB("KHATIB", "Khatib"),
    BILAL("BILAL", "Bilal"),
    ;

    companion object {
        fun fromId(value: String): OfficerCategory? =
            entries.firstOrNull { it.id.equals(value, ignoreCase = true) }

        fun fromIdOrThrow(value: String): OfficerCategory =
            fromId(value) ?: throw IllegalArgumentException("Kategori petugas tidak dikenal: $value")
    }
}

enum class PrayerSource(val id: String) {
    MANUAL("MANUAL"),
    CSV("CSV"),
    SYNC("SYNC"),
    ;

    companion object {
        fun fromId(value: String): PrayerSource =
            entries.firstOrNull { it.id.equals(value, ignoreCase = true) } ?: MANUAL
    }
}

/**
 * Optional daily markers around the five prayers. They are informational only: they never drive
 * the next-prayer countdown, priority state, iqamah, or audio.
 */
enum class AuxiliaryTimeName(val id: String, val label: String) {
    IMSAK("IMSAK", "Imsak"),
    TERBIT("TERBIT", "Terbit"),
    DHUHA("DHUHA", "Dhuha"),
    ;

    companion object {
        fun fromId(value: String?): AuxiliaryTimeName? {
            val normalized = value.orEmpty().trim()
            return entries.firstOrNull { it.id.equals(normalized, ignoreCase = true) } ?: when {
                normalized.equals("IMSAQ", ignoreCase = true) -> IMSAK
                else -> null
            }
        }
    }
}

data class AuxiliaryTime(
    val id: String,
    val date: LocalDate,
    val name: AuxiliaryTimeName,
    val time: LocalTime,
    val source: PrayerSource = PrayerSource.MANUAL,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val updatedBy: String? = null,
)

/**
 * Friday audio has two layers:
 * - [mainAudio*] starts earlier and is stored in app settings for schema compatibility.
 * - [audio*] is the priority/tarhim layer and remains in the `friday_config` table.
 */
data class FridayConfig(
    val enabled: Boolean = true,
    val audioEnabled: Boolean = false,
    val audioAssetId: String? = null,
    val audioLeadMinutes: Int = 15,
    val audioLoop: Boolean = false,
    val mainAudioEnabled: Boolean = false,
    val mainAudioAssetId: String? = null,
    val mainAudioLeadMinutes: Int = 30,
    val mainAudioLoop: Boolean = true,
    val preAzanSeconds: Int = 60,
    val azanMinutes: Int = 15,
    val khutbahMinutes: Int = 20,
    val shalatMinutes: Int = 10,
    val updatedAt: Long = 0L,
    val audioAssetIds: List<String> = emptyList(),
    val mainAudioAssetIds: List<String> = emptyList(),
) {
    companion object {
        const val DEFAULT_ID = "default"
    }
}

enum class SlideType(val id: String, val label: String) {
    PRAYER("PRAYER", "Jadwal Shalat"),
    OFFICERS("OFFICERS", "Petugas"),
    FRIDAY("FRIDAY", "Informasi Jumat"),
    TARAWIH("TARAWIH", "Petugas Tarawih"),
    ANNOUNCEMENTS("ANNOUNCEMENTS", "Pengumuman"),
    MEDIA("MEDIA", "Video / Live"),
    PENGAJIAN("PENGAJIAN", "Banner Pengajian"),
    ;

    companion object {
        fun fromId(value: String): SlideType? =
            entries.firstOrNull { it.id.equals(value, ignoreCase = true) }
    }
}

enum class FridayRole(val id: String, val label: String) {
    KHATIB("KHATIB", "Khatib"),
    IMAM("IMAM", "Imam"),
    MUAZIN("MUAZIN", "Muazin"),
    BILAL("BILAL", "Bilal"),
    ;

    companion object {
        fun fromIdOrThrow(value: String): FridayRole =
            entries.firstOrNull { it.id.equals(value, ignoreCase = true) }
                ?: throw IllegalArgumentException("Peran Jumat tidak dikenal: $value")
    }
}

data class MosqueProfile(
    val id: String = "default",
    val name: String = "",
    val address: String? = null,
    val village: String? = null,
    val district: String? = null,
    val regency: String? = null,
    val province: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val timezone: String = "Asia/Makassar",
    val logoPath: String? = null,
    val contact: String? = null,
    val hijriOffsetDays: Int = 0,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
)

object MosqueLogo {
    const val MAX_IMAGE_BYTES = 2 * 1024 * 1024
    const val MAX_OUTPUT_DIMENSION = 512
}

data class PrayerSchedule(
    val id: String,
    val date: LocalDate,
    val prayer: PrayerName,
    val time: LocalTime,
    val source: PrayerSource = PrayerSource.MANUAL,
    val isApproved: Boolean = true,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val updatedBy: String? = null,
)

data class Officer(
    val id: String,
    val name: String,
    val category: OfficerCategory,
    val phone: String? = null,
    val notes: String? = null,
    val isActive: Boolean = true,
    val archivedAt: Long? = null,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
)

data class OfficerAssignment(
    val id: String,
    val date: LocalDate,
    val prayer: PrayerName,
    val imamId: String? = null,
    val muazinId: String? = null,
    val notes: String? = null,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
)

data class IqamahRule(
    val prayer: PrayerName,
    val intervalMinutes: Int,
    val updatedAt: Long = 0L,
)

data class IqamahOverride(
    val id: String,
    val date: LocalDate,
    val prayer: PrayerName,
    val intervalMinutes: Int,
    val note: String? = null,
    val updatedAt: Long = 0L,
)

data class FridayService(
    val id: String,
    val date: LocalDate,
    val khutbahTopic: String? = null,
    val notes: String? = null,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
)

data class FridayAssignment(
    val id: String,
    val serviceId: String,
    val officerId: String,
    val role: FridayRole,
)

data class Announcement(
    val id: String,
    val title: String,
    val content: String,
    val priority: Int = 0,
    val startAt: Long,
    val endAt: Long? = null,
    val isActive: Boolean = true,
    val archivedAt: Long? = null,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
) {
    fun isVisibleAt(nowMillis: Long): Boolean =
        isActive &&
            archivedAt == null &&
            startAt <= nowMillis &&
            (endAt == null || endAt > nowMillis)
}

data class DisplayConfig(
    val slide: SlideType,
    val durationSeconds: Int,
    val enabled: Boolean,
    val order: Int,
    val updatedAt: Long = 0L,
)

data class AuditEntry(
    val id: String,
    val adminId: String?,
    val action: String,
    val entityType: String,
    val entityId: String?,
    val changeSummary: String?,
    val ip: String?,
    val createdAt: Long,
)

data class AdminAccount(
    val id: String,
    val username: String,
    val passwordHash: String,
    val isActive: Boolean,
    val createdAt: Long,
    val updatedAt: Long,
    val lastLoginAt: Long?,
)

data class AdminSession(
    val tokenHash: String,
    val adminId: String,
    val createdAt: Long,
    val expiresAt: Long,
    val lastSeenAt: Long,
    val ip: String?,
    val userAgent: String?,
)
