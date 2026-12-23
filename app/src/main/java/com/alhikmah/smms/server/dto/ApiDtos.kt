package com.alhikmah.smms.server.dto

import kotlinx.serialization.Serializable

@Serializable
data class LoginRequest(
    val username: String,
    val password: String,
)

@Serializable
data class SetupRequest(
    val pin: String,
    val username: String,
    val password: String,
)

@Serializable
data class SetupStatusDto(val initialized: Boolean)

@Serializable
data class AdminDto(
    val id: String,
    val username: String,
    val isActive: Boolean,
    val lastLoginAt: Long? = null,
)

@Serializable
data class AuthResponse(
    val admin: AdminDto,
    val csrfToken: String,
    val expiresAt: Long,
)

@Serializable
data class SessionResponse(
    val admin: AdminDto,
    val csrfToken: String,
)

@Serializable
data class ChangePasswordRequest(
    val currentPassword: String,
    val newPassword: String,
)

@Serializable
data class MosqueDto(
    val id: String,
    val name: String,
    val address: String? = null,
    val village: String? = null,
    val district: String? = null,
    val regency: String? = null,
    val province: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val timezone: String,
    val logoPath: String? = null,
    val contact: String? = null,
    val hijriOffsetDays: Int = 0,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
)

@Serializable
data class MosqueUpdateRequest(
    val name: String,
    val address: String? = null,
    val village: String? = null,
    val district: String? = null,
    val regency: String? = null,
    val province: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val timezone: String,
    val logoPath: String? = null,
    val contact: String? = null,
    val hijriOffsetDays: Int = 0,
)

@Serializable
data class PrayerDto(
    val id: String,
    val date: String,
    val prayer: String,
    val time: String,
    val source: String,
    val isApproved: Boolean,
    val updatedAt: Long = 0L,
)

@Serializable
data class PrayerListDto(val items: List<PrayerDto>)

@Serializable
data class PrayerUpsertRequest(
    val date: String,
    val prayer: String,
    val time: String,
    val source: String? = null,
    val isApproved: Boolean? = null,
)

@Serializable
data class IqamahRuleDto(
    val prayer: String,
    val intervalMinutes: Int,
)

@Serializable
data class IqamahRulesDto(val rules: List<IqamahRuleDto>)

@Serializable
data class IqamahRulesUpdateRequest(val rules: List<IqamahRuleDto>)

@Serializable
data class IqamahOverrideDto(
    val id: String,
    val date: String,
    val prayer: String,
    val intervalMinutes: Int,
    val note: String? = null,
)

@Serializable
data class IqamahOverrideRequest(
    val date: String,
    val prayer: String,
    val intervalMinutes: Int,
    val note: String? = null,
)

@Serializable
data class OfficerDto(
    val id: String,
    val name: String,
    val category: String,
    val phone: String? = null,
    val notes: String? = null,
    val isActive: Boolean,
)

@Serializable
data class OfficerRequest(
    val name: String,
    val category: String,
    val phone: String? = null,
    val notes: String? = null,
    val isActive: Boolean = true,
)

@Serializable
data class AssignmentDto(
    val id: String,
    val date: String,
    val prayer: String,
    val imamId: String? = null,
    val muazinId: String? = null,
    val notes: String? = null,
)

@Serializable
data class AssignmentRequest(
    val date: String,
    val prayer: String,
    val imamId: String? = null,
    val muazinId: String? = null,
    val notes: String? = null,
)

@Serializable
data class FridayAssignmentDto(
    val role: String,
    val officerId: String,
)

@Serializable
data class FridayServiceDto(
    val id: String,
    val date: String,
    val khutbahTopic: String? = null,
    val notes: String? = null,
    val assignments: List<FridayAssignmentDto> = emptyList(),
)

@Serializable
data class FridayListDto(val items: List<FridayServiceDto>)

@Serializable
data class FridayRequest(
    val date: String,
    val khutbahTopic: String? = null,
    val notes: String? = null,
    val assignments: Map<String, String?> = emptyMap(),
)

@Serializable
data class AnnouncementDto(
    val id: String,
    val title: String,
    val content: String,
    val priority: Int,
    val startAt: Long,
    val endAt: Long? = null,
    val isActive: Boolean,
    val archivedAt: Long? = null,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
)

@Serializable
data class AnnouncementRequest(
    val title: String,
    val content: String,
    val priority: Int = 0,
    val startAt: Long,
    val endAt: Long? = null,
    val isActive: Boolean = true,
)

@Serializable
data class DisplayConfigDto(
    val slide: String,
    val durationSeconds: Int,
    val enabled: Boolean,
    val order: Int,
)

@Serializable
data class DisplayConfigRequest(val configs: List<DisplayConfigDto>)

@Serializable
data class NetworkDto(
    val url: String?,
    val ip: String?,
    val port: Int,
    val connected: Boolean,
)

@Serializable
data class VersionDto(
    val version: String,
    val buildType: String? = null,
)

@Serializable
data class SystemStatusDto(
    val version: String,
    val uptimeSeconds: Long,
    val serverPort: Int,
    val databaseHealthy: Boolean,
    val setupCompleted: Boolean,
    val lastBackupAt: Long? = null,
    val lastSyncAt: Long? = null,
    val clockWarning: Boolean = false,
    val timeTrust: String? = null,
    val timeSource: String? = null,
    val lastTimeSyncAt: Long? = null,
    val timeSyncError: String? = null,
    val deviceNow: Long? = null,
    val homeLauncher: Boolean = false,
)

@Serializable
data class ManualTimeRequest(
    val epochMillis: Long,
)

@Serializable
data class TimeSyncResultDto(
    val trust: String,
    val source: String? = null,
    val deviceNow: Long,
    val lastSyncAt: Long? = null,
    val error: String? = null,
)

@Serializable
data class AuditDto(
    val id: String,
    val adminId: String? = null,
    val action: String,
    val entityType: String,
    val entityId: String? = null,
    val changeSummary: String? = null,
    val ip: String? = null,
    val createdAt: Long,
)

@Serializable
data class AuditPageDto(
    val items: List<AuditDto>,
    val total: Int,
    val limit: Int,
    val offset: Int,
)

@Serializable
data class DisplayBackgroundDto(
    val mode: String,
    val color: String,
    val dimPercent: Int,
    val imageVersion: Long? = null,
    val imageUrl: String? = null,
)

@Serializable
data class DisplayBackgroundRequest(
    val mode: String,
    val color: String,
    val dimPercent: Int,
)

@Serializable
data class FocusBackgroundDto(
    val opacityPercent: Int = 40,
    val panelOpacityPercent: Int = 100,
    val imageVersion: Long? = null,
    val imageUrl: String? = null,
)

@Serializable
data class FocusBackgroundRequest(
    val opacityPercent: Int = 40,
    val panelOpacityPercent: Int = 100,
)

@Serializable
data class FocusPreviewRequest(
    val state: String,
    val copy: CountdownCopyDto = CountdownCopyDto(),
    val opacityPercent: Int = 40,
    val panelOpacityPercent: Int = 100,
)

@Serializable
data class FocusPreviewResponse(
    val durationSeconds: Int = 10,
    val expiresAt: Long,
)

@Serializable
data class DisplayThemeDto(
    val themeId: String,
)

@Serializable
data class DisplayThemeRequest(
    val themeId: String,
)

@Serializable
data class CountdownCopyDto(
    val title: String = "",
    val body: String = "",
    val source: String = "",
    val silentIcons: Boolean = false,
)

@Serializable
data class CountdownWordingDto(
    val preAzan: CountdownCopyDto = CountdownCopyDto(),
    val azan: CountdownCopyDto = CountdownCopyDto(),
    val preIqamah: CountdownCopyDto = CountdownCopyDto(),
    val iqamah: CountdownCopyDto = CountdownCopyDto(),
    val recovery: CountdownCopyDto = CountdownCopyDto(),
    val fridayKhutbah: CountdownCopyDto = CountdownCopyDto(),
    val fridayShalat: CountdownCopyDto = CountdownCopyDto(),
)

@Serializable
data class LowPowerConfigDto(
    val enabled: Boolean = false,
    val startTime: String = "00:00",
    val durationMinutes: Int = 360,
    val dimPercent: Int = 30,
)

@Serializable
data class CsvImportRequest(
    val csv: String,
    val dryRun: Boolean = true,
)

@Serializable
data class CsvPreviewRowDto(
    val line: Int,
    val date: String,
    val prayer: String,
    val time: String,
)

@Serializable
data class CsvImportIssueDto(val line: Int, val message: String)

@Serializable
data class CsvImportResultDto(
    val ok: Boolean,
    val dryRun: Boolean,
    val imported: Int = 0,
    val preview: List<CsvPreviewRowDto> = emptyList(),
    val issues: List<CsvImportIssueDto> = emptyList(),
)

@Serializable
data class BackupCreateRequest(val passphrase: String? = null)

@Serializable
data class BackupInfoDto(
    val name: String,
    val sizeBytes: Long,
    val createdAt: Long,
    val encrypted: Boolean,
    val schemaVersion: Int? = null,
)

@Serializable
data class BackupListDto(val items: List<BackupInfoDto>)

@Serializable
data class RestoreResultDto(
    val tablesRestored: Int,
    val safetyBackup: String? = null,
    val filesRestored: Int,
)

@Serializable
data class InspirationDto(
    val id: String,
    val category: String,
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

@Serializable
data class InspirationRequest(
    val category: String,
    val arabicText: String? = null,
    val text: String,
    val source: String? = null,
    val sortOrder: Int = 0,
    val isActive: Boolean = true,
    val fridayOnly: Boolean = false,
    val ramadhanOnly: Boolean = false,
)

@Serializable
data class InspirationListDto(val items: List<InspirationDto>)

@Serializable
data class MediaAssetDto(
    val id: String,
    val kind: String,
    val category: String? = null,
    val title: String,
    val sourceType: String,
    val url: String? = null,
    val mimeType: String? = null,
    val sizeBytes: Long,
    val durationMs: Long? = null,
    val createdAt: Long = 0L,
)

@Serializable
data class MediaAssetListDto(val items: List<MediaAssetDto>)

@Serializable
data class AudioPreviewStateDto(
    val state: String,
    val assetId: String? = null,
    val title: String? = null,
    val startedAt: Long? = null,
    val message: String? = null,
)

@Serializable
data class AudioEventDto(
    val prayer: String,
    val assetId: String? = null,
    val leadMinutes: Int = 15,
    val loop: Boolean = false,
    val enabled: Boolean = false,
    val assetIds: List<String> = emptyList(),
)

@Serializable
data class AudioEventsDto(val events: List<AudioEventDto>)

@Serializable
data class AudioPriorityEventDto(
    val prayer: String,
    val assetId: String? = null,
    val leadMinutes: Int = 15,
    val loop: Boolean = false,
    val enabled: Boolean = false,
    val assetIds: List<String> = emptyList(),
)

@Serializable
data class AudioPriorityEventsDto(val events: List<AudioPriorityEventDto>)

@Serializable
data class AudioMarkerDto(
    val slot: String,
    val assetId: String? = null,
    val enabled: Boolean = false,
)

@Serializable
data class AudioMarkersDto(val markers: List<AudioMarkerDto>)

@Serializable
data class AuxiliaryTimeDto(
    val id: String,
    val date: String,
    val timeName: String,
    val time: String,
    val source: String = "MANUAL",
    val updatedAt: Long = 0L,
)

@Serializable
data class AuxiliaryTimeListDto(val items: List<AuxiliaryTimeDto>)

@Serializable
data class AuxiliaryTimeRequest(
    val date: String,
    val timeName: String,
    val time: String,
    val source: String? = null,
)

@Serializable
data class AuxiliaryVisibilityDto(val enabled: List<String> = emptyList())

@Serializable
data class FridayConfigDto(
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
    val audioAssetIds: List<String> = emptyList(),
    val mainAudioAssetIds: List<String> = emptyList(),
)

@Serializable
data class MediaSlideDto(
    val id: String,
    val title: String,
    val sourceType: String,
    val url: String? = null,
    val assetId: String? = null,
    val presentation: String,
    val durationSeconds: Int,
    val activeFrom: Long? = null,
    val activeUntil: Long? = null,
    val priority: Int = 0,
    val enabled: Boolean = true,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
)

@Serializable
data class MediaSlideListDto(val items: List<MediaSlideDto>)

@Serializable
data class MediaSlideRequest(
    val title: String,
    val sourceType: String,
    val url: String? = null,
    val assetId: String? = null,
    val presentation: String = "ROTATION",
    val durationSeconds: Int = 30,
    val activeFrom: Long? = null,
    val activeUntil: Long? = null,
    val priority: Int = 0,
    val enabled: Boolean = true,
)

@Serializable
data class RamadhanConfigDto(
    val enabled: Boolean = true,
    val firstNightDate: String? = null,
    val nights: Int = 30,
    val imsakOffsetMinutes: Int = 10,
    val imsak20AssetId: String? = null,
    val imsak10AssetId: String? = null,
    val imsak5AssetId: String? = null,
    val imsakNowAssetId: String? = null,
    val updatedAt: Long = 0L,
)

@Serializable
data class RamadhanOfficerDto(
    val id: String,
    val date: String,
    val role: String,
    val officerId: String,
)

@Serializable
data class RamadhanOfficerListDto(val items: List<RamadhanOfficerDto>)

@Serializable
data class RamadhanOfficerRequest(
    val date: String,
    val role: String,
    val officerId: String,
)

@Serializable
data class RamadhanOfficersRequest(
    val assignments: List<RamadhanOfficerRequest> = emptyList(),
)

@Serializable
data class PengajianEventDto(
    val id: String,
    val title: String,
    val date: String,
    val startTime: String,
    val endTime: String,
    val focusMode: Boolean = false,
    val isEnabled: Boolean = true,
    val hasImage: Boolean = false,
    val imageVersion: Long? = null,
    val imageUrl: String? = null,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
)

@Serializable
data class PengajianListDto(val items: List<PengajianEventDto> = emptyList())

@Serializable
data class PengajianRequest(
    val title: String,
    val date: String,
    val startTime: String,
    val endTime: String,
    val focusMode: Boolean = false,
    val isEnabled: Boolean = true,
)

/** Screen resolution reported by the TV; `detected=false` means banner uploads are blocked. */
@Serializable
data class DisplayResolutionDto(
    val width: Int = 0,
    val height: Int = 0,
    val detected: Boolean = false,
    val detectedAt: Long? = null,
    val message: String,
)
