package com.alhikmah.smms.data.backup

import android.database.sqlite.SQLiteDatabase
import com.alhikmah.smms.data.db.AppDatabase
import com.alhikmah.smms.data.db.DatabaseGate
import com.alhikmah.smms.data.db.entity.AppSettingEntity
import com.alhikmah.smms.data.repository.AuditWriter
import com.alhikmah.smms.data.repository.dbOutcome
import com.alhikmah.smms.domain.DomainError
import com.alhikmah.smms.domain.Outcome
import com.alhikmah.smms.domain.backup.BackupInfo
import com.alhikmah.smms.domain.backup.BackupService
import com.alhikmah.smms.domain.backup.RestoreResult
import com.alhikmah.smms.domain.settings.AppSettingKeys
import com.alhikmah.smms.platform.AppClock
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
private data class BackupFileChecksum(
    val path: String,
    val size: Long,
    val sha256: String,
)

@Serializable
private data class BackupManifest(
    val format: String = "smms-backup",
    val formatVersion: Int = 1,
    val schemaVersion: Int,
    val appVersion: String,
    val createdAt: Long,
    val tables: List<String>,
    val files: List<BackupFileChecksum>,
)

class BackupServiceImpl(
    private val database: AppDatabase,
    private val filesDir: File,
    private val cacheDir: File,
    private val clock: AppClock,
    private val audit: AuditWriter,
    private val databaseGate: DatabaseGate,
    private val appVersion: String,
) : BackupService {
    private val backupDir = File(filesDir, "backups")
    private val displayDir = File(filesDir, "display")
    private val mutex = Mutex()
    private val json = Json { prettyPrint = true; encodeDefaults = true }

    override suspend fun create(
        passphrase: String?,
        adminId: String?,
        ip: String?,
    ): Outcome<BackupInfo> = mutex.withLock {
        createLocked(passphrase, adminId, ip)
    }

    override suspend fun list(): List<BackupInfo> = withContext(Dispatchers.IO) {
        backupDir.listFiles { file -> file.isFile && file.name.endsWith(EXTENSION) }
            ?.map { file ->
                BackupInfo(
                    name = file.name,
                    sizeBytes = file.length(),
                    createdAt = file.lastModified(),
                    encrypted = isEncryptedFile(file),
                )
            }
            ?.sortedByDescending { it.createdAt }
            .orEmpty()
    }

    override suspend fun restore(
        bytes: ByteArray,
        passphrase: String?,
        adminId: String?,
        ip: String?,
    ): Outcome<RestoreResult> = mutex.withLock {
        if (bytes.size > MAX_BACKUP_BYTES) {
            return@withLock Outcome.Failure(
                DomainError.PayloadTooLarge("Ukuran file backup maksimal 64 MB."),
            )
        }
        val staging = File(cacheDir, "restore-${UUID.randomUUID()}")
        try {
            val zipBytes = try {
                if (BackupCrypto.isEncrypted(bytes)) {
                    BackupCrypto.decrypt(bytes, passphrase.orEmpty())
                } else {
                    bytes
                }
            } catch (error: BackupCryptoException) {
                return@withLock Outcome.Failure(DomainError.Validation("passphrase", error.message ?: "Passphrase salah."))
            }

            val extracted = extractArchive(zipBytes, staging)
            val safety = createLocked(passphrase = null, adminId = adminId, ip = ip)
            val safetyInfo = (safety as? Outcome.Success)?.value
                ?: return@withLock Outcome.Failure(
                    (safety as Outcome.Failure).error,
                )

            databaseGate.exclusive {
                restoreDatabase(extracted.databaseFile)
            }
            val filesRestored = restoreFiles(extracted.displayFiles)
            database.appSettingDao().put(
                AppSettingEntity(
                    key = AppSettingKeys.BACKUP_LAST_CREATED_AT,
                    value = clock.nowMillis().toString(),
                    updatedAt = clock.nowMillis(),
                ),
            )
            audit.record(
                adminId = null,
                action = "BACKUP_RESTORE",
                entityType = "backup",
                entityId = extracted.manifest.createdAt.toString(),
                summary = mapOf(
                    "tables" to extracted.manifest.tables.size.toString(),
                    "files" to filesRestored.toString(),
                    "safetyBackup" to safetyInfo.name,
                ),
                ip = ip,
            )
            Outcome.Success(
                RestoreResult(
                    tablesRestored = extracted.manifest.tables.size,
                    safetyBackup = safetyInfo.name,
                    filesRestored = filesRestored,
                ),
            )
        } catch (error: DomainError) {
            Outcome.Failure(error)
        } catch (error: Exception) {
            Outcome.Failure(DomainError.Validation("file", error.message ?: "Backup tidak valid."))
        } finally {
            staging.deleteRecursively()
        }
    }

    override fun file(name: String): File? {
        if (!NAME_PATTERN.matches(name)) return null
        val file = File(backupDir, name)
        return file.takeIf {
            it.isFile && it.canonicalFile.parentFile == backupDir.canonicalFile
        }
    }

    private suspend fun createLocked(
        passphrase: String?,
        adminId: String?,
        ip: String?,
    ): Outcome<BackupInfo> = withContext(Dispatchers.IO) {
        dbOutcome {
            val snapshot = snapshotDatabase()
            try {
                val databaseBytes = snapshot.readBytes()
                val files = displayFiles()
                val manifestFiles = buildList {
                    add(BackupFileChecksum("database.db", databaseBytes.size.toLong(), sha256(databaseBytes)))
                    files.forEach { (entry, bytes) ->
                        add(BackupFileChecksum(entry, bytes.size.toLong(), sha256(bytes)))
                    }
                }
                val manifest = BackupManifest(
                    schemaVersion = BackupTables.SCHEMA_VERSION,
                    appVersion = appVersion,
                    createdAt = clock.nowMillis(),
                    tables = BackupTables.DATA_TABLES,
                    files = manifestFiles,
                )
                val zipBytes = buildZip(
                    manifest = manifest,
                    databaseBytes = databaseBytes,
                    files = files,
                )
                if (zipBytes.size > MAX_BACKUP_BYTES) {
                    throw DomainError.PayloadTooLarge("Backup terlalu besar (maksimal 64 MB).")
                }
                val payload = if (passphrase.isNullOrBlank()) {
                    zipBytes
                } else {
                    BackupCrypto.encrypt(zipBytes, passphrase)
                }
                val info = writeBackup(payload, manifest.createdAt, encrypted = !passphrase.isNullOrBlank())
                database.appSettingDao().put(
                    AppSettingEntity(
                        key = AppSettingKeys.BACKUP_LAST_CREATED_AT,
                        value = info.createdAt.toString(),
                        updatedAt = clock.nowMillis(),
                    ),
                )
                audit.record(
                    adminId = adminId,
                    action = "BACKUP_CREATE",
                    entityType = "backup",
                    entityId = info.name,
                    summary = mapOf(
                        "size" to info.sizeBytes.toString(),
                        "encrypted" to info.encrypted.toString(),
                        "files" to files.size.toString(),
                    ),
                    ip = ip,
                )
                retainLatest()
                info
            } finally {
                snapshot.delete()
            }
        }
    }

    private fun snapshotDatabase(): File {
        cacheDir.mkdirs()
        val snapshot = File(cacheDir, "smms-backup-${UUID.randomUUID()}.db")
        if (snapshot.exists()) snapshot.delete()
        val escaped = snapshot.absolutePath.replace("'", "''")
        database.openHelper.writableDatabase.execSQL("VACUUM INTO '$escaped'")
        return snapshot
    }

    private fun displayFiles(): Map<String, ByteArray> {
        if (!displayDir.isDirectory) return emptyMap()
        return displayDir.listFiles { file -> file.isFile }
            ?.filter { it.length() <= MAX_FILE_BYTES }
            ?.associate { file -> "files/display/${file.name}" to file.readBytes() }
            .orEmpty()
    }

    private fun buildZip(
        manifest: BackupManifest,
        databaseBytes: ByteArray,
        files: Map<String, ByteArray>,
    ): ByteArray {
        val output = ByteArrayOutputStream()
        ZipOutputStream(output).use { zip ->
            zip.putNextEntry(ZipEntry("manifest.json"))
            zip.write(json.encodeToString(manifest).toByteArray(Charsets.UTF_8))
            zip.closeEntry()
            zip.putNextEntry(ZipEntry("database.db"))
            zip.write(databaseBytes)
            zip.closeEntry()
            files.forEach { (path, bytes) ->
                zip.putNextEntry(ZipEntry(path))
                zip.write(bytes)
                zip.closeEntry()
            }
        }
        return output.toByteArray()
    }

    private fun writeBackup(payload: ByteArray, createdAt: Long, encrypted: Boolean): BackupInfo {
        backupDir.mkdirs()
        val timestamp = Instant.ofEpochMilli(createdAt)
            .atZone(clock.zone())
            .format(FILE_TIME)
        val suffix = if (encrypted) "-enc" else ""
        val name = "smms-$timestamp$suffix-${UUID.randomUUID().toString().take(6)}$EXTENSION"
        val target = File(backupDir, name)
        val temp = File(backupDir, "$name.tmp")
        FileOutputStream(temp).use { it.write(payload) }
        if (!temp.renameTo(target)) {
            temp.delete()
            throw DomainError.Storage("Backup gagal disimpan.")
        }
        return BackupInfo(
            name = name,
            sizeBytes = target.length(),
            createdAt = createdAt,
            encrypted = encrypted,
            schemaVersion = BackupTables.SCHEMA_VERSION,
        )
    }

    private fun retainLatest() {
        backupDir.listFiles { file -> file.isFile && file.name.endsWith(EXTENSION) }
            ?.sortedByDescending { it.lastModified() }
            ?.drop(MAX_BACKUPS)
            ?.forEach { it.delete() }
    }

    private fun isEncryptedFile(file: File): Boolean = runCatching {
        file.inputStream().use { input ->
            val header = ByteArray(7 + 16 + 12)
            val read = input.read(header)
            read == header.size && BackupCrypto.isEncrypted(header)
        }
    }.getOrDefault(false)

    private data class ExtractedBackup(
        val manifest: BackupManifest,
        val databaseFile: File,
        val displayFiles: List<File>,
    )

    private fun extractArchive(zipBytes: ByteArray, staging: File): ExtractedBackup {
        staging.mkdirs()
        val root = staging.canonicalFile
        val allowedRoot = root.path + File.separator
        var total = 0L
        ZipInputStream(ByteArrayInputStream(zipBytes)).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    val destination = File(root, entry.name).canonicalFile
                    if (!destination.path.startsWith(allowedRoot)) {
                        throw DomainError.Validation("file", "Arsip berisi path tidak aman.")
                    }
                    if (entry.size > MAX_EXTRACTED_BYTES - total) {
                        throw DomainError.PayloadTooLarge("Isi backup terlalu besar.")
                    }
                    val bytes = zip.readBytes()
                    total += bytes.size
                    if (total > MAX_EXTRACTED_BYTES) {
                        throw DomainError.PayloadTooLarge("Isi backup terlalu besar.")
                    }
                    if (entry.name.endsWith(".db") || entry.name == "manifest.json" ||
                        entry.name.startsWith("files/display/")
                    ) {
                        destination.parentFile?.mkdirs()
                        destination.writeBytes(bytes)
                    }
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
        val manifestFile = File(root, "manifest.json")
        val databaseFile = File(root, "database.db")
        if (!manifestFile.isFile || !databaseFile.isFile) {
            throw DomainError.Validation("file", "Manifest atau database tidak ditemukan.")
        }
        val manifest = runCatching {
            json.decodeFromString<BackupManifest>(manifestFile.readText())
        }.getOrElse {
            throw DomainError.Validation("file", "Manifest backup tidak valid.")
        }
        if (manifest.format != "smms-backup" || manifest.formatVersion != 1) {
            throw DomainError.Validation("file", "Format backup tidak didukung.")
        }
        if (manifest.schemaVersion != BackupTables.SCHEMA_VERSION) {
            throw DomainError.Validation("file", "Versi skema backup tidak didukung.")
        }
        val checksums = manifest.files.associateBy { it.path }
        val databaseChecksum = checksums["database.db"]
            ?: throw DomainError.Validation("file", "Checksum database tidak ditemukan.")
        val databaseBytes = databaseFile.readBytes()
        if (databaseBytes.size.toLong() != databaseChecksum.size ||
            sha256(databaseBytes) != databaseChecksum.sha256
        ) {
            throw DomainError.Validation("file", "Checksum database tidak cocok.")
        }
        validateDatabase(databaseFile)
        val displayFiles = File(root, "files/display").listFiles { file -> file.isFile }
            ?.toList()
            .orEmpty()
        displayFiles.forEach { file ->
            val expected = checksums["files/display/${file.name}"]
                ?: throw DomainError.Validation("file", "Checksum file tidak ditemukan.")
            val bytes = file.readBytes()
            if (bytes.size.toLong() != expected.size || sha256(bytes) != expected.sha256) {
                throw DomainError.Validation("file", "Checksum file ${file.name} tidak cocok.")
            }
        }
        return ExtractedBackup(manifest, databaseFile, displayFiles)
    }

    private fun validateDatabase(file: File) {
        val db = SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY)
        try {
            val version = db.rawQuery("PRAGMA user_version", null).use { cursor ->
                if (cursor.moveToFirst()) cursor.getInt(0) else -1
            }
            if (version != BackupTables.SCHEMA_VERSION) {
                throw DomainError.Validation("file", "Versi database backup tidak didukung.")
            }
            val integrity = db.rawQuery("PRAGMA integrity_check", null).use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else ""
            }
            if (integrity != "ok") {
                throw DomainError.Validation("file", "Integritas database backup gagal.")
            }
        } finally {
            db.close()
        }
    }

    private fun restoreDatabase(backupFile: File) {
        val db = database.openHelper.writableDatabase
        db.execSQL("PRAGMA foreign_keys = OFF")
        try {
            db.execSQL("ATTACH DATABASE ? AS restore_db", arrayOf(backupFile.absolutePath))
            try {
                database.runInTransaction {
                    BackupTables.DATA_TABLES.forEach { table ->
                        db.execSQL("DELETE FROM `$table`")
                        db.execSQL("INSERT INTO `$table` SELECT * FROM restore_db.`$table`")
                    }
                    db.execSQL("DELETE FROM `admin_sessions`")
                    db.query("PRAGMA foreign_key_check").use { cursor ->
                        if (cursor.moveToFirst()) {
                            throw DomainError.Conflict("Backup melanggar relasi data.")
                        }
                    }
                }
            } finally {
                db.execSQL("DETACH DATABASE restore_db")
            }
        } finally {
            db.execSQL("PRAGMA foreign_keys = ON")
        }
    }

    private fun restoreFiles(staged: List<File>): Int {
        displayDir.mkdirs()
        displayDir.listFiles()?.forEach { it.delete() }
        staged.forEach { source ->
            source.copyTo(File(displayDir, source.name), overwrite = true)
        }
        return staged.size
    }

    private fun sha256(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }

    private companion object {
        const val EXTENSION = ".smmsbackup"
        const val MAX_BACKUPS = 10
        const val MAX_FILE_BYTES = 16L * 1024 * 1024
        const val MAX_EXTRACTED_BYTES = 64L * 1024 * 1024
        const val MAX_BACKUP_BYTES = 64L * 1024 * 1024
        val FILE_TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")
        val NAME_PATTERN = Regex("^[A-Za-z0-9._-]+\\.smmsbackup$")
    }
}
