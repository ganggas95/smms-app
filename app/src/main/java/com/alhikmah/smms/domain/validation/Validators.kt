package com.alhikmah.smms.domain.validation

import com.alhikmah.smms.domain.DomainError
import com.alhikmah.smms.domain.model.Announcement
import com.alhikmah.smms.domain.model.AudioMarker
import com.alhikmah.smms.domain.model.AudioPlaylistSlot
import com.alhikmah.smms.domain.model.AuxiliaryTime
import com.alhikmah.smms.domain.model.DisplayConfig
import com.alhikmah.smms.domain.model.FridayConfig
import com.alhikmah.smms.domain.model.IqamahRule
import com.alhikmah.smms.domain.model.MosqueProfile
import com.alhikmah.smms.domain.model.Officer
import com.alhikmah.smms.domain.model.PengajianEvent
import com.alhikmah.smms.domain.model.PrayerSchedule
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeParseException

object Validators {
    fun mosque(profile: MosqueProfile): DomainError? {
        if (profile.name.trim().length !in 1..120) {
            return DomainError.Validation("name", "Nama masjid wajib diisi (maksimal 120 karakter)")
        }
        profile.latitude?.let {
            if (it !in -90.0..90.0) {
                return DomainError.Validation("latitude", "Latitude harus di antara -90 dan 90")
            }
        }
        profile.longitude?.let {
            if (it !in -180.0..180.0) {
                return DomainError.Validation("longitude", "Longitude harus di antara -180 dan 180")
            }
        }
        try {
            ZoneId.of(profile.timezone)
        } catch (_: Exception) {
            return DomainError.Validation("timezone", "Zona waktu tidak valid")
        }
        if (profile.hijriOffsetDays !in -2..2) {
            return DomainError.Validation("hijriOffsetDays", "Offset Hijriah harus -2 sampai 2 hari")
        }
        if ((profile.contact?.length ?: 0) > 100) {
            return DomainError.Validation("contact", "Kontak maksimal 100 karakter")
        }
        return null
    }

    fun prayerSchedule(schedule: PrayerSchedule): DomainError? {
        if (schedule.id.isBlank()) {
            return DomainError.Validation("id", "ID jadwal wajib diisi")
        }
        return null
    }

    fun parsePrayerTime(value: String): LocalTime? =
        try {
            LocalTime.parse(value)
        } catch (_: DateTimeParseException) {
            null
        }

    fun auxiliaryTime(time: AuxiliaryTime): DomainError? = null

    fun audioMarker(marker: AudioMarker): DomainError? {
        if (marker.enabled && marker.assetId.isNullOrBlank()) {
            return DomainError.Validation(
                "assetId",
                "Pilih audio untuk ${marker.slot.label} atau nonaktifkan penanda.",
            )
        }
        return null
    }

    fun fridayConfig(config: FridayConfig): DomainError? {
        if (config.audioLeadMinutes !in 1..60) {
            return DomainError.Validation("audioLeadMinutes", "Offset audio Jumat harus 1–60 menit")
        }
        if (config.mainAudioLeadMinutes !in 1..60) {
            return DomainError.Validation(
                "mainAudioLeadMinutes",
                "Offset audio utama Jumat harus 1–60 menit",
            )
        }
        if (config.preAzanSeconds !in 30..60) {
            return DomainError.Validation("preAzanSeconds", "Durasi pre-azan harus 30–60 detik")
        }
        if (config.azanMinutes !in 5..30) {
            return DomainError.Validation("azanMinutes", "Durasi azan harus 5–30 menit")
        }
        if (config.khutbahMinutes !in 15..20) {
            return DomainError.Validation("khutbahMinutes", "Durasi khutbah harus 15–20 menit")
        }
        if (config.shalatMinutes !in 5..10) {
            return DomainError.Validation("shalatMinutes", "Durasi shalat Jumat harus 5–10 menit")
        }
        val audioIds = config.audioAssetIds.ifEmpty { listOfNotNull(config.audioAssetId) }
        val mainAudioIds = config.mainAudioAssetIds.ifEmpty { listOfNotNull(config.mainAudioAssetId) }
        if (audioIds.size > AudioPlaylistSlot.MAX_TRACKS ||
            mainAudioIds.size > AudioPlaylistSlot.MAX_TRACKS
        ) {
            return DomainError.Validation(
                "audioAssetIds",
                "Maksimal ${AudioPlaylistSlot.MAX_TRACKS} audio per slot.",
            )
        }
        if (config.audioEnabled && audioIds.isEmpty()) {
            return DomainError.Validation(
                "audioAssetIds",
                "Pilih audio prioritas Jumat atau nonaktifkan pemutaran audio.",
            )
        }
        if (config.mainAudioEnabled && mainAudioIds.isEmpty()) {
            return DomainError.Validation(
                "mainAudioAssetIds",
                "Pilih audio utama Jumat atau nonaktifkan audio utama.",
            )
        }
        if (config.mainAudioEnabled && config.audioEnabled &&
            config.mainAudioLeadMinutes <= config.audioLeadMinutes
        ) {
            return DomainError.Validation(
                "mainAudioLeadMinutes",
                "Audio utama harus mulai lebih awal dari audio prioritas Jumat.",
            )
        }
        return null
    }

    fun officer(officer: Officer): DomainError? {
        val name = officer.name.trim()
        if (name.length !in 2..100) {
            return DomainError.Validation("name", "Nama petugas harus 2–100 karakter")
        }
        if ((officer.phone?.length ?: 0) > 30) {
            return DomainError.Validation("phone", "Nomor kontak maksimal 30 karakter")
        }
        if ((officer.notes?.length ?: 0) > 500) {
            return DomainError.Validation("notes", "Catatan maksimal 500 karakter")
        }
        return null
    }

    fun iqamah(rule: IqamahRule): DomainError? {
        if (rule.intervalMinutes !in 0..60) {
            return DomainError.Validation("intervalMinutes", "Interval iqamah harus 0–60 menit")
        }
        return null
    }

    fun announcement(announcement: Announcement): DomainError? {
        if (announcement.title.trim().length !in 1..120) {
            return DomainError.Validation("title", "Judul pengumuman wajib diisi (maksimal 120 karakter)")
        }
        if (announcement.content.trim().length !in 1..2000) {
            return DomainError.Validation("content", "Isi pengumuman wajib diisi (maksimal 2000 karakter)")
        }
        if (announcement.priority !in 0..100) {
            return DomainError.Validation("priority", "Prioritas harus 0–100")
        }
        if (announcement.startAt <= 0) {
            return DomainError.Validation("startAt", "Waktu mulai tidak valid")
        }
        announcement.endAt?.let {
            if (it <= announcement.startAt) {
                return DomainError.Validation("endAt", "Waktu berakhir harus setelah waktu mulai")
            }
        }
        return null
    }

    fun username(value: String): DomainError? {
        if (!USERNAME_REGEX.matches(value.trim())) {
            return DomainError.Validation(
                "username",
                "Username 3–64 karakter, hanya huruf, angka, titik, garis bawah, atau strip",
            )
        }
        return null
    }

    fun password(value: String): DomainError? {
        val bytes = value.toByteArray(Charsets.UTF_8).size
        if (value.length < 8 || bytes > 72) {
            return DomainError.Validation(
                "password",
                "Password minimal 8 karakter dan maksimal 72 byte UTF-8",
            )
        }
        return null
    }

    fun displayConfig(config: DisplayConfig): DomainError? {
        if (config.durationSeconds !in 5..3600) {
            return DomainError.Validation("durationSeconds", "Durasi slide harus 5–3600 detik")
        }
        if (config.order < 0) {
            return DomainError.Validation("order", "Urutan slide tidak boleh negatif")
        }
        return null
    }

    fun pengajianEvent(event: PengajianEvent): DomainError? {
        if (event.title.trim().length !in 1..PengajianEvent.MAX_TITLE_LENGTH) {
            return DomainError.Validation(
                "title",
                "Judul pengajian wajib diisi (maksimal ${PengajianEvent.MAX_TITLE_LENGTH} karakter)",
            )
        }
        if (!event.endTime.isAfter(event.startTime)) {
            return DomainError.Validation(
                "endTime",
                "Waktu selesai harus setelah waktu mulai.",
            )
        }
        return null
    }

    private val USERNAME_REGEX = Regex("^[A-Za-z0-9._-]{3,64}$")
}
