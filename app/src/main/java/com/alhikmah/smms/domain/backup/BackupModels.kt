package com.alhikmah.smms.domain.backup

import java.io.File

data class BackupInfo(
    val name: String,
    val sizeBytes: Long,
    val createdAt: Long,
    val encrypted: Boolean,
    val schemaVersion: Int? = null,
)

data class RestoreResult(
    val tablesRestored: Int,
    val safetyBackup: String?,
    val filesRestored: Int,
)

interface BackupService {
    suspend fun create(
        passphrase: String?,
        adminId: String? = null,
        ip: String? = null,
    ): com.alhikmah.smms.domain.Outcome<BackupInfo>

    suspend fun list(): List<BackupInfo>

    suspend fun restore(
        bytes: ByteArray,
        passphrase: String?,
        adminId: String? = null,
        ip: String? = null,
    ): com.alhikmah.smms.domain.Outcome<RestoreResult>

    fun file(name: String): File?
}
