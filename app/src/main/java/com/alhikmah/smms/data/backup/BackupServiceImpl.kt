package com.alhikmah.smms.data.backup

import android.database.sqlite.SQLiteDatabase
import com.alhikmah.smms.data.db.AppDatabase
import com.alhikmah.smms.data.db.DatabaseGate
import com.alhikmah.smms.data.db.entity.AppSettingEntity
import com.alhikmah.smms.data.db.entity.AudioEventEntity
import com.alhikmah.smms.data.db.entity.AudioMarkerEntity
import com.alhikmah.smms.data.db.entity.AudioPriorityEventEntity
import com.alhikmah.smms.data.db.entity.DisplayConfigEntity
import com.alhikmah.smms.data.db.entity.FridayConfigEntity
import com.alhikmah.smms.data.repository.AudioPlaylistBackfill
import com.alhikmah.smms.data.repository.AuditWriter
import com.alhikmah.smms.data.repository.dbOutcome
import com.alhikmah.smms.domain.DomainError
import com.alhikmah.smms.domain.Outcome
import com.alhikmah.smms.domain.backup.BackupInfo
import com.alhikmah.smms.domain.backup.BackupService
import com.alhikmah.smms.domain.backup.RestoreResult
import com.alhikmah.smms.domain.model.AudioMarkerSlot
import com.alhikmah.smms.domain.model.FridayConfig
import com.alhikmah.smms.domain.model.SlideType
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
    private val logoDir = File(filesDir, "logo")
    private val mediaDir = File(filesDir, "media")
    private val pengajianDir = File(filesDir, "pengajian")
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
                DomainError.PayloadTooLarge("Ukuran file backup maksimal 512 MB."),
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
                restoreDatabase(extracted.databaseFile, extracted.manifest)
            }
            val filesRestored = restoreFiles(
                extracted.displayFiles,
                extracted.logoFiles,
                extracted.mediaFiles,
                extracted.pengajianFiles,
                extracted.databaseFile.parentFile ?: staging,
            )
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
                val files = contentFiles()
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
                    throw DomainError.PayloadTooLarge("Backup terlalu besar (maksimal 512 MB).")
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

    private fun contentFiles(): Map<String, ByteArray> = buildMap {
        if (displayDir.isDirectory) {
            displayDir.listFiles { file -> file.isFile }
                ?.filter { it.length() <= MAX_FILE_BYTES }
                ?.forEach { file -> put("files/display/${file.name}", file.readBytes()) }
        }
        if (logoDir.isDirectory) {
            logoDir.listFiles { file -> file.isFile }
                ?.filter { it.length() <= MAX_FILE_BYTES }
                ?.forEach { file -> put("files/logo/${file.name}", file.readBytes()) }
        }
        if (mediaDir.isDirectory) {
            mediaDir.walkTopDown()
                .filter { it.isFile && it.length() <= MAX_FILE_BYTES }
                .forEach { file ->
                    val relative = file.relativeTo(mediaDir).invariantSeparatorsPath
                    put("files/media/$relative", file.readBytes())
                }
        }
        if (pengajianDir.isDirectory) {
            pengajianDir.listFiles { file -> file.isFile }
                ?.filter { it.length() <= MAX_FILE_BYTES }
                ?.forEach { file -> put("files/pengajian/${file.name}", file.readBytes()) }
        }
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
        val logoFiles: List<File>,
        val mediaFiles: List<File>,
        val pengajianFiles: List<File>,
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
                        entry.name.startsWith("files/display/") ||
                        entry.name.startsWith("files/logo/") ||
                        entry.name.startsWith("files/media/") ||
                        entry.name.startsWith("files/pengajian/")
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
        if (manifest.schemaVersion !in 3..BackupTables.SCHEMA_VERSION) {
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
        val logoFiles = File(root, "files/logo").listFiles { file -> file.isFile }
            ?.toList()
            .orEmpty()
        val mediaFiles = File(root, "files/media").walkTopDown()
            .filter { it.isFile }
            .toList()
        val pengajianFiles = File(root, "files/pengajian").listFiles { file -> file.isFile }
            ?.toList()
            .orEmpty()
        (displayFiles + logoFiles + mediaFiles + pengajianFiles).forEach { file ->
            val relative = file.relativeTo(File(root, "files")).invariantSeparatorsPath
            val expected = checksums["files/$relative"]
                ?: throw DomainError.Validation("file", "Checksum file tidak ditemukan.")
            val bytes = file.readBytes()
            if (bytes.size.toLong() != expected.size || sha256(bytes) != expected.sha256) {
                throw DomainError.Validation("file", "Checksum file ${file.name} tidak cocok.")
            }
        }
        return ExtractedBackup(manifest, databaseFile, displayFiles, logoFiles, mediaFiles, pengajianFiles)
    }

    private fun validateDatabase(file: File) {
        val db = SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY)
        try {
            val version = db.rawQuery("PRAGMA user_version", null).use { cursor ->
                if (cursor.moveToFirst()) cursor.getInt(0) else -1
            }
            if (version !in 3..BackupTables.SCHEMA_VERSION) {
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

    private suspend fun restoreDatabase(backupFile: File, manifest: BackupManifest) {
        val db = database.openHelper.writableDatabase
        val tablesToCopy = manifest.tables.filter { it in BackupTables.DATA_TABLES }.distinct()
        db.execSQL("PRAGMA foreign_keys = OFF")
        try {
            db.execSQL("ATTACH DATABASE ? AS restore_db", arrayOf(backupFile.absolutePath))
            try {
                database.runInTransaction {
                    (BackupTables.CONTENT_TABLES - tablesToCopy.toSet()).forEach { table ->
                        db.execSQL("DELETE FROM `$table`")
                    }
                    tablesToCopy.forEach { table ->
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
                ensureContentDefaults()
            } finally {
                db.execSQL("DETACH DATABASE restore_db")
            }
        } finally {
            db.execSQL("PRAGMA foreign_keys = ON")
        }
    }

    private suspend fun ensureContentDefaults() {
        val display = database.displayConfigDao().getAll()
        var nextOrder = display.maxOfOrNull { it.displayOrder }?.plus(1) ?: 4
        listOf(
            SlideType.MEDIA to 30,
            SlideType.TARAWIH to 15,
        ).forEach { (slide, duration) ->
            if (display.none { it.slideType == slide.id }) {
                database.displayConfigDao().upsertAll(
                    listOf(
                        DisplayConfigEntity(
                            slideType = slide.id,
                            durationSeconds = duration,
                            isEnabled = true,
                            displayOrder = nextOrder,
                            updatedAt = clock.nowMillis(),
                        ),
                    ),
                )
                nextOrder += 1
            }
        }
        if (database.audioEventDao().getAll().isEmpty()) {
            database.audioEventDao().upsertAll(
                com.alhikmah.smms.domain.model.PrayerName.entries.map { prayer ->
                    AudioEventEntity(
                        prayerName = prayer.id,
                        leadMinutes = 15,
                        loop = false,
                        enabled = false,
                        updatedAt = clock.nowMillis(),
                    )
                },
            )
        }
        if (database.audioMarkerDao().getAll().isEmpty()) {
            database.audioMarkerDao().upsertAll(
                AudioMarkerSlot.entries.map { slot ->
                    AudioMarkerEntity(
                        markerSlot = slot.id,
                        enabled = false,
                        updatedAt = clock.nowMillis(),
                    )
                },
            )
        }
        if (database.fridayDao().getConfig() == null) {
            database.fridayDao().upsertConfig(
                FridayConfigEntity(
                    id = FridayConfig.DEFAULT_ID,
                    updatedAt = clock.nowMillis(),
                ),
            )
        }
        if (database.audioPriorityEventDao().getAll().isEmpty()) {
            database.audioPriorityEventDao().upsertAll(
                com.alhikmah.smms.domain.model.PrayerName.entries.map { prayer ->
                    AudioPriorityEventEntity(
                        prayerName = prayer.id,
                        leadMinutes = 15,
                        loop = true,
                        enabled = false,
                        updatedAt = clock.nowMillis(),
                    )
                },
            )
        }
        AudioPlaylistBackfill.run(database)
    }

    private fun restoreFiles(
        displayFiles: List<File>,
        logoFiles: List<File>,
        mediaFiles: List<File>,
        pengajianFiles: List<File>,
        stagingRoot: File,
    ): Int {
        replaceDirectory(displayDir, File(stagingRoot, "files/display"))
        replaceDirectory(logoDir, File(stagingRoot, "files/logo"))
        replaceDirectory(mediaDir, File(stagingRoot, "files/media"))
        replaceDirectory(pengajianDir, File(stagingRoot, "files/pengajian"))
        return displayFiles.size + logoFiles.size + mediaFiles.size + pengajianFiles.size
    }

    private fun replaceDirectory(target: File, stagedRoot: File) {
        target.mkdirs()
        target.listFiles()?.forEach { it.deleteRecursively() }
        if (!stagedRoot.isDirectory) return
        stagedRoot.walkTopDown().filter { it.isFile }.forEach { source ->
            val relative = source.relativeTo(stagedRoot)
            val destination = File(target, relative.path)
            destination.parentFile?.mkdirs()
            source.copyTo(destination, overwrite = true)
        }
    }

    private fun sha256(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }

    private companion object {
        const val EXTENSION = ".smmsbackup"
        const val MAX_BACKUPS = 10
        const val MAX_FILE_BYTES = 128L * 1024 * 1024
        const val MAX_EXTRACTED_BYTES = 512L * 1024 * 1024
        const val MAX_BACKUP_BYTES = 512L * 1024 * 1024
        val FILE_TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")
        val NAME_PATTERN = Regex("^[A-Za-z0-9._-]+\\.smmsbackup$")
    }
}
