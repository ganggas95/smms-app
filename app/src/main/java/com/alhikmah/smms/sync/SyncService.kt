package com.alhikmah.smms.sync

import com.alhikmah.smms.domain.Outcome
import com.alhikmah.smms.sync.model.SyncApplyResult
import com.alhikmah.smms.sync.model.SyncCandidate
import com.alhikmah.smms.sync.model.SyncConfig
import com.alhikmah.smms.sync.model.SyncFetchResult
import com.alhikmah.smms.sync.model.SyncStatus

interface SyncService {
    suspend fun config(): SyncConfig

    suspend fun saveConfig(
        config: SyncConfig,
        acceptSource: Boolean,
        adminId: String? = null,
        ip: String? = null,
    ): Outcome<SyncConfig>

    suspend fun status(): SyncStatus

    suspend fun provinces(): Outcome<List<String>>

    suspend fun cities(province: String): Outcome<List<String>>

    suspend fun fetchAndStage(
        forceRefresh: Boolean,
        monthsAhead: Int,
        autoApproveNew: Boolean = false,
        adminId: String? = null,
        ip: String? = null,
    ): Outcome<SyncFetchResult>

    suspend fun preview(): List<SyncCandidate>

    suspend fun approve(
        candidateIds: List<String>,
        confirmConflicts: Boolean,
        adminId: String? = null,
        ip: String? = null,
    ): Outcome<SyncApplyResult>

    suspend fun reject(
        candidateIds: List<String>,
        adminId: String? = null,
        ip: String? = null,
    ): Outcome<Unit>
}

interface SyncScheduler {
    fun update(enabled: Boolean)
}
