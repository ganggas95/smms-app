package com.alhikmah.smms.server

import com.alhikmah.smms.domain.backup.BackupService
import com.alhikmah.smms.domain.display.NoopFocusPreviewController
import com.alhikmah.smms.domain.display.FocusPreviewController
import com.alhikmah.smms.domain.media.AudioPreviewPlayer
import com.alhikmah.smms.domain.media.NoopAudioPreviewPlayer
import com.alhikmah.smms.domain.model.DisplayResolution
import com.alhikmah.smms.domain.power.PowerSwitchService
import com.alhikmah.smms.domain.repository.AdminRepository
import com.alhikmah.smms.domain.repository.AnnouncementRepository
import com.alhikmah.smms.domain.repository.AssignmentRepository
import com.alhikmah.smms.domain.repository.AuditRepository
import com.alhikmah.smms.domain.repository.DisplayBackgroundRepository
import com.alhikmah.smms.domain.repository.DisplayConfigRepository
import com.alhikmah.smms.domain.repository.FridayRepository
import com.alhikmah.smms.domain.repository.InspirationRepository
import com.alhikmah.smms.domain.repository.MediaRepository
import com.alhikmah.smms.domain.repository.NoopFocusBackgroundRepository
import com.alhikmah.smms.domain.repository.FocusBackgroundRepository
import com.alhikmah.smms.domain.repository.IqamahRepository
import com.alhikmah.smms.domain.repository.MosqueRepository
import com.alhikmah.smms.domain.repository.OfficerRepository
import com.alhikmah.smms.domain.repository.PrayerRepository
import com.alhikmah.smms.domain.repository.PengajianRepository
import com.alhikmah.smms.domain.repository.RamadhanRepository
import com.alhikmah.smms.domain.repository.SettingsRepository
import com.alhikmah.smms.domain.time.TimeSync
import com.alhikmah.smms.platform.AppClock
import com.alhikmah.smms.server.security.AuthService
import com.alhikmah.smms.server.security.CsrfService
import com.alhikmah.smms.server.security.IpAllowlist
import com.alhikmah.smms.server.security.SessionConfig
import com.alhikmah.smms.server.security.SetupPinManager
import com.alhikmah.smms.sync.SyncService

/**
 * Everything the HTTP layer needs. Kept as an explicit container so route tests can construct it
 * with fakes and so the Android runtime owns the lifecycle of the repositories.
 */
class SmmsApi(
    val version: String,
    val networkUrl: () -> String?,
    val networkIp: () -> String?,
    val networkPort: () -> Int,
    val networkConnected: () -> Boolean,
    val homeLauncher: () -> Boolean,
    val qrPng: (String) -> ByteArray?,
    val auth: AuthService,
    val setupPin: SetupPinManager,
    val csrf: CsrfService,
    val ipAllowlist: IpAllowlist,
    val mosques: MosqueRepository,
    val prayers: PrayerRepository,
    val iqamah: IqamahRepository,
    val officers: OfficerRepository,
    val assignments: AssignmentRepository,
    val friday: FridayRepository,
    val ramadhan: RamadhanRepository,
    val pengajian: PengajianRepository,
    val announcements: AnnouncementRepository,
    val display: DisplayConfigRepository,
    val background: DisplayBackgroundRepository,
    val focusBackground: FocusBackgroundRepository = NoopFocusBackgroundRepository,
    val focusPreview: FocusPreviewController = NoopFocusPreviewController,
    val inspirations: InspirationRepository,
    val media: MediaRepository,
    val audioPreview: AudioPreviewPlayer = NoopAudioPreviewPlayer,
    val backup: BackupService,
    val settings: SettingsRepository,
    val sync: SyncService,
    val power: PowerSwitchService,
    val admins: AdminRepository,
    val audit: AuditRepository,
    val clock: AppClock,
    val timeSync: TimeSync? = null,
    val uptimeMillis: () -> Long = { 0L },
    /** Screen resolution reported by the Android TV, used to validate pengajian banners. */
    val tvResolution: suspend () -> DisplayResolution? = { null },
    val sessionConfig: SessionConfig = SessionConfig(),
)
