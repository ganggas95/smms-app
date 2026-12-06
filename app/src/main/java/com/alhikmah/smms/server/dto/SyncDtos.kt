package com.alhikmah.smms.server.dto

import com.alhikmah.smms.sync.model.SyncCandidate
import com.alhikmah.smms.sync.model.SyncConfig
import com.alhikmah.smms.sync.model.SyncLocation
import com.alhikmah.smms.sync.model.SyncStatus
import kotlinx.serialization.Serializable

@Serializable
data class SyncLocationDto(
    val province: String,
    val kabkota: String,
    val timezone: String,
)

@Serializable
data class SyncStatusDto(
    val provider: String,
    val enabled: Boolean,
    val location: SyncLocationDto? = null,
    val mosqueTimezone: String? = null,
    val timezoneMatches: Boolean,
    val autoSync: Boolean,
    val autoApproveNew: Boolean,
    val lastAttemptAt: Long? = null,
    val lastSuccessAt: Long? = null,
    val status: String,
    val error: String? = null,
    val pendingCount: Int,
    val attribution: String,
)

@Serializable
data class SyncConfigDto(
    val provider: String,
    val province: String? = null,
    val kabkota: String? = null,
    val timezone: String? = null,
    val autoSync: Boolean,
    val autoApproveNew: Boolean,
    val termsAcceptedAt: Long? = null,
    val termsVersion: String? = null,
)

@Serializable
data class SyncConfigRequest(
    val provider: String,
    val province: String? = null,
    val kabkota: String? = null,
    val autoSync: Boolean = false,
    val autoApproveNew: Boolean = false,
    val acceptSource: Boolean = false,
)

@Serializable
data class SyncStringsDto(val items: List<String>)

@Serializable
data class SyncCitiesRequest(val province: String)

@Serializable
data class SyncFetchRequest(
    val monthsAhead: Int = 1,
    val forceRefresh: Boolean = false,
)

@Serializable
data class SyncFetchResponse(
    val months: List<String>,
    val newCount: Int,
    val updateCount: Int,
    val conflictCount: Int,
    val pendingCount: Int,
    val usedCacheCount: Int,
)

@Serializable
data class SyncCandidateDto(
    val id: String,
    val date: String,
    val prayer: String,
    val oldTime: String? = null,
    val newTime: String,
    val oldSource: String? = null,
    val kind: String,
)

@Serializable
data class SyncPreviewDto(val items: List<SyncCandidateDto>)

@Serializable
data class SyncApproveRequest(
    val candidateIds: List<String>,
    val confirmConflicts: Boolean = false,
)

@Serializable
data class SyncApplyResponse(
    val applied: Int,
    val pending: Int,
)

@Serializable
data class SyncRejectRequest(val candidateIds: List<String>)

fun SyncLocation.toDto(): SyncLocationDto = SyncLocationDto(
    province = province,
    kabkota = kabkota,
    timezone = timezone,
)

fun SyncStatus.toDto(): SyncStatusDto = SyncStatusDto(
    provider = provider,
    enabled = enabled,
    location = location?.toDto(),
    mosqueTimezone = mosqueTimezone,
    timezoneMatches = timezoneMatches,
    autoSync = autoSync,
    autoApproveNew = autoApproveNew,
    lastAttemptAt = lastAttemptAt,
    lastSuccessAt = lastSuccessAt,
    status = status,
    error = error,
    pendingCount = pendingCount,
    attribution = attribution,
)

fun SyncConfig.toDto(): SyncConfigDto = SyncConfigDto(
    provider = provider,
    province = province,
    kabkota = kabkota,
    timezone = timezone,
    autoSync = autoSync,
    autoApproveNew = autoApproveNew,
    termsAcceptedAt = termsAcceptedAt,
    termsVersion = termsVersion,
)

fun SyncConfigRequest.toModel(): SyncConfig = SyncConfig(
    provider = provider,
    province = province,
    kabkota = kabkota,
    autoSync = autoSync,
    autoApproveNew = autoApproveNew,
)

fun SyncCandidate.toDto(): SyncCandidateDto = SyncCandidateDto(
    id = id,
    date = date.toString(),
    prayer = prayer?.id ?: auxiliaryTime?.id.orEmpty(),
    oldTime = oldTime?.toString()?.take(5),
    newTime = newTime.toString().take(5),
    oldSource = oldSource,
    kind = kind.name,
)
