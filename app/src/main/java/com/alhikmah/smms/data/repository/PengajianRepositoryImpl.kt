package com.alhikmah.smms.data.repository

import androidx.room.withTransaction
import com.alhikmah.smms.data.db.AppDatabase
import com.alhikmah.smms.data.db.toDomain
import com.alhikmah.smms.data.db.toEntity
import com.alhikmah.smms.domain.DomainError
import com.alhikmah.smms.domain.Outcome
import com.alhikmah.smms.domain.model.DisplayResolution
import com.alhikmah.smms.domain.model.PengajianEvent
import com.alhikmah.smms.domain.repository.PengajianRepository
import com.alhikmah.smms.domain.validation.Validators
import com.alhikmah.smms.platform.AppClock
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import kotlin.math.max
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Room-backed pengajian events plus the banner files kept in `filesDir/pengajian`. The banner path
 * is derived from the event id and the stored version, so it is never persisted or exposed.
 */
class RoomPengajianRepository(
    private val database: AppDatabase,
    private val directory: File,
    private val clock: AppClock,
    private val audit: AuditWriter,
    private val processor: PengajianImageProcessor = PengajianImageProcessor(),
) : PengajianRepository {
    private val dao = database.pengajianDao()
    private val mutex = Mutex()

    override fun observeAll(): Flow<List<PengajianEvent>> = dao.observeAll().map { rows ->
        rows.map { row -> row.toDomain(imagePath(row.id, row.imageVersion)) }
    }

    override suspend fun get(id: String): PengajianEvent? =
        dao.getById(id)?.let { row -> row.toDomain(imagePath(row.id, row.imageVersion)) }

    override suspend fun create(
        event: PengajianEvent,
        adminId: String?,
        ip: String?,
    ): Outcome<PengajianEvent> = mutex.withLock {
        Validators.pengajianEvent(event)?.let { return@withLock Outcome.Failure(it) }
        dbOutcome {
            val now = clock.nowMillis()
            val id = event.id.ifBlank { newId() }
            val saved = event.copy(
                id = id,
                title = event.title.trim(),
                createdAt = now,
                updatedAt = now,
                imageVersion = null,
                imagePath = null,
            )
            database.withTransaction {
                if (dao.getById(id) != null) {
                    throw DomainError.Duplicate("Pengajian dengan ID tersebut sudah ada")
                }
                dao.upsert(saved.toEntity())
                audit.record(
                    adminId = adminId,
                    action = "PENGAJIAN_CREATE",
                    entityType = "pengajian",
                    entityId = id,
                    summary = summaryOf(saved),
                    ip = ip,
                )
            }
            saved
        }
    }

    override suspend fun update(
        event: PengajianEvent,
        adminId: String?,
        ip: String?,
    ): Outcome<PengajianEvent> = mutex.withLock {
        Validators.pengajianEvent(event)?.let { return@withLock Outcome.Failure(it) }
        dbOutcome {
            val existing = dao.getById(event.id)
                ?: throw DomainError.NotFound("Pengajian tidak ditemukan")
            val now = clock.nowMillis()
            val saved = event.copy(
                title = event.title.trim(),
                createdAt = existing.createdAt,
                updatedAt = now,
                // The banner only changes through the upload endpoint; keep the stored version.
                imageVersion = existing.imageVersion,
                imagePath = imagePath(existing.id, existing.imageVersion),
            )
            database.withTransaction {
                dao.upsert(saved.toEntity())
                audit.record(
                    adminId = adminId,
                    action = "PENGAJIAN_UPDATE",
                    entityType = "pengajian",
                    entityId = saved.id,
                    summary = summaryOf(saved),
                    ip = ip,
                )
            }
            saved
        }
    }

    override suspend fun delete(
        id: String,
        adminId: String?,
        ip: String?,
    ): Outcome<Unit> = mutex.withLock {
        dbOutcome {
            val existing = dao.getById(id)
                ?: throw DomainError.NotFound("Pengajian tidak ditemukan")
            database.withTransaction {
                dao.delete(id)
                audit.record(
                    adminId = adminId,
                    action = "PENGAJIAN_DELETE",
                    entityType = "pengajian",
                    entityId = id,
                    summary = summaryOf(existing.toDomain(imagePath(existing.id, existing.imageVersion))),
                    ip = ip,
                )
            }
            withContext(Dispatchers.IO) { deleteImageFiles(id) }
        }
    }

    override suspend fun saveImage(
        id: String,
        bytes: ByteArray,
        target: DisplayResolution,
        adminId: String?,
        ip: String?,
    ): Outcome<PengajianEvent> = mutex.withLock {
        if (bytes.size > PengajianImageProcessor.MAX_IMAGE_BYTES) {
            return@withLock Outcome.Failure(
                DomainError.PayloadTooLarge("Ukuran gambar maksimal 8 MB."),
            )
        }
        val existing = dao.getById(id)
            ?: return@withLock Outcome.Failure(DomainError.NotFound("Pengajian tidak ditemukan"))

        // The banner resolution is free (16:9 ratio only); the TV resolution is just an upper
        // bound so a 4K banner is stored at 1080p on a 1080p panel.
        val targetMaxEdge = if (target.detected) max(target.width, target.height) else null
        val processed = try {
            processor.process(bytes, targetMaxEdge)
        } catch (error: CancellationException) {
            throw error
        } catch (error: OutOfMemoryError) {
            return@withLock Outcome.Failure(
                DomainError.Validation("file", "Gambar terlalu besar untuk diproses."),
            )
        } catch (error: Exception) {
            return@withLock Outcome.Failure(
                DomainError.Validation("file", error.message ?: "Gambar tidak valid."),
            )
        }

        val version = max(clock.nowMillis(), (existing.imageVersion ?: 0L) + 1L)
        val targetFile = bannerFile(id, version)
        val tempFile = File(directory, "pengajian-$id-$version.tmp")
        val result = dbOutcome {
            withContext(Dispatchers.IO) {
                directory.mkdirs()
                if (!directory.isDirectory) {
                    throw DomainError.Storage("Folder pengajian tidak dapat dibuat.")
                }
                FileOutputStream(tempFile).use { output ->
                    output.write(processed.bytes)
                    output.flush()
                }
                moveAtomically(tempFile, targetFile)
            }
            try {
                database.withTransaction {
                    dao.updateImageVersion(id, version, clock.nowMillis())
                    audit.record(
                        adminId = adminId,
                        action = "PENGAJIAN_IMAGE_UPLOAD",
                        entityType = "pengajian",
                        entityId = id,
                        summary = mapOf(
                            "version" to version.toString(),
                            "width" to processed.width.toString(),
                            "height" to processed.height.toString(),
                            "bytes" to processed.bytes.size.toString(),
                            "tvResolution" to if (target.detected) target.label else "-",
                        ),
                        ip = ip,
                    )
                }
            } catch (error: Throwable) {
                targetFile.delete()
                throw error
            }
            withContext(Dispatchers.IO) { cleanupOldImages(id, version) }
            get(id) ?: throw DomainError.NotFound("Pengajian tidak ditemukan")
        }
        tempFile.delete()
        if (result is Outcome.Failure) targetFile.delete()
        result
    }

    override suspend fun deleteImage(
        id: String,
        adminId: String?,
        ip: String?,
    ): Outcome<PengajianEvent> = mutex.withLock {
        dbOutcome {
            val existing = dao.getById(id)
                ?: throw DomainError.NotFound("Pengajian tidak ditemukan")
            database.withTransaction {
                dao.updateImageVersion(id, null, clock.nowMillis())
                audit.record(
                    adminId = adminId,
                    action = "PENGAJIAN_IMAGE_DELETE",
                    entityType = "pengajian",
                    entityId = id,
                    summary = mapOf("title" to existing.title),
                    ip = ip,
                )
            }
            withContext(Dispatchers.IO) { deleteImageFiles(id) }
            get(id) ?: throw DomainError.NotFound("Pengajian tidak ditemukan")
        }
    }

    private fun bannerFile(id: String, version: Long?): File =
        File(directory, "pengajian-$id-$version.jpg")

    private fun imagePath(id: String, version: Long?): String? =
        version?.let { bannerFile(id, it) }?.takeIf { it.isFile }?.absolutePath

    private fun deleteImageFiles(id: String) {
        directory.listFiles { file -> file.name.startsWith("pengajian-$id-") }?.forEach { it.delete() }
    }

    private fun cleanupOldImages(id: String, activeVersion: Long) {
        directory.listFiles { file ->
            file.name.startsWith("pengajian-$id-") && file.name != "pengajian-$id-$activeVersion.jpg"
        }?.forEach { it.delete() }
    }

    private fun summaryOf(event: PengajianEvent): Map<String, String?> = mapOf(
        "title" to event.title,
        "date" to event.date.toString(),
        "startTime" to event.startTime.toString(),
        "endTime" to event.endTime.toString(),
        "focusMode" to event.focusMode.toString(),
        "isEnabled" to event.isEnabled.toString(),
        "hasImage" to event.hasImage.toString(),
    )

    private fun moveAtomically(source: File, target: File) {
        runCatching {
            Files.move(
                source.toPath(),
                target.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE,
            )
        }.getOrElse {
            if (!source.renameTo(target)) {
                throw DomainError.Storage("Gambar gagal disimpan.")
            }
        }
    }
}
