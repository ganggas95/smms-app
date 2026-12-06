package com.alhikmah.smms.sync.model

import com.alhikmah.smms.domain.model.AuxiliaryTimeName
import com.alhikmah.smms.domain.model.PrayerName
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth

enum class SyncCandidateKind { NEW, UPDATE, CONFLICT }

data class SyncConfig(
    val provider: String = PROVIDER_NONE,
    val province: String? = null,
    val kabkota: String? = null,
    val timezone: String? = null,
    val autoSync: Boolean = false,
    val autoApproveNew: Boolean = false,
    val termsAcceptedAt: Long? = null,
    val termsVersion: String? = null,
) {
    val isEquran: Boolean get() = provider == PROVIDER_EQURAN

    companion object {
        const val PROVIDER_NONE = "NONE"
        const val PROVIDER_EQURAN = "EQURAN"
        const val TERMS_VERSION = "2025-06-15"
        const val ATTRIBUTION = "Sumber data: EQuran.id — Bimas Islam Kemenag"
    }
}

data class SyncLocation(
    val province: String,
    val kabkota: String,
    val timezone: String,
)

data class ProviderDay(
    val date: LocalDate,
    val times: Map<PrayerName, LocalTime>,
    val auxiliaryTimes: Map<AuxiliaryTimeName, LocalTime> = emptyMap(),
)

data class ProviderMonth(
    val province: String,
    val kabkota: String,
    val yearMonth: YearMonth,
    val days: List<ProviderDay>,
    val rawJson: String,
)

data class SyncCandidate(
    val id: String,
    val date: LocalDate,
    val prayer: PrayerName? = null,
    val auxiliaryTime: AuxiliaryTimeName? = null,
    val oldTime: LocalTime?,
    val newTime: LocalTime,
    val oldSource: String?,
    val kind: SyncCandidateKind,
)

data class SyncStatus(
    val provider: String,
    val enabled: Boolean,
    val location: SyncLocation?,
    val mosqueTimezone: String?,
    val timezoneMatches: Boolean,
    val autoSync: Boolean,
    val autoApproveNew: Boolean,
    val lastAttemptAt: Long? = null,
    val lastSuccessAt: Long? = null,
    val status: String,
    val error: String? = null,
    val pendingCount: Int,
    val attribution: String = SyncConfig.ATTRIBUTION,
)

data class SyncFetchResult(
    val months: List<String>,
    val newCount: Int,
    val updateCount: Int,
    val conflictCount: Int,
    val pendingCount: Int,
    val usedCacheCount: Int,
)

data class SyncApplyResult(
    val applied: Int,
    val pending: Int,
)
