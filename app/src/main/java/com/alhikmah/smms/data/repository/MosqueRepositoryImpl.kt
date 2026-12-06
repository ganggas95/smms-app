package com.alhikmah.smms.data.repository

import androidx.room.withTransaction
import com.alhikmah.smms.data.db.AppDatabase
import com.alhikmah.smms.data.db.entity.AppSettingEntity
import com.alhikmah.smms.data.db.entity.MosqueEntity
import com.alhikmah.smms.data.db.toDomain
import com.alhikmah.smms.data.db.toEntity
import com.alhikmah.smms.domain.DomainError
import com.alhikmah.smms.domain.Outcome
import com.alhikmah.smms.domain.model.MosqueLogo
import com.alhikmah.smms.domain.model.MosqueProfile
import com.alhikmah.smms.domain.repository.MosqueRepository
import com.alhikmah.smms.domain.repository.SettingsRepository
import com.alhikmah.smms.domain.settings.AppSettingKeys
import com.alhikmah.smms.domain.validation.Validators
import com.alhikmah.smms.platform.AppClock
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class RoomMosqueRepository(
    private val database: AppDatabase,
    private val clock: AppClock,
    private val audit: AuditWriter,
    private val logoDirectory: File,
    private val logoProcessor: MosqueLogoProcessor = MosqueLogoProcessor(),
) : MosqueRepository {
    private val dao = database.mosqueDao()
    private val logoMutex = Mutex()

    override fun observeProfile(): Flow<MosqueProfile?> =
        dao.observe(MosqueEntity.DEFAULT_ID).map { it?.toDomain() }

    override suspend fun getProfile(): MosqueProfile? =
        dao.get(MosqueEntity.DEFAULT_ID)?.toDomain()

    override suspend fun updateProfile(
        profile: MosqueProfile,
        adminId: String?,
        ip: String?,
    ): Outcome<MosqueProfile> {
        Validators.mosque(profile)?.let { return Outcome.Failure(it) }
        return dbOutcome {
            val now = clock.nowMillis()
            val saved = database.withTransaction {
                val existing = dao.get(MosqueEntity.DEFAULT_ID)
                val entity = profile.copy(
                    id = MosqueEntity.DEFAULT_ID,
                    // Logo files are managed by saveLogo/deleteLogo, never by the profile form.
                    logoPath = existing?.logoPath,
                    createdAt = existing?.createdAt ?: profile.createdAt.takeIf { it > 0 } ?: now,
                    updatedAt = now,
                ).toEntity()
                dao.upsert(entity)
                audit.record(
                    adminId = adminId,
                    action = if (existing == null) "MOSQUE_CREATE" else "MOSQUE_UPDATE",
                    entityType = "mosque",
                    entityId = entity.id,
                    summary = mapOf("name" to profile.name, "timezone" to profile.timezone),
                    ip = ip,
                )
                entity.toDomain()
            }
            saved
        }
    }

    override suspend fun saveLogo(
        bytes: ByteArray,
        adminId: String?,
        ip: String?,
    ): Outcome<MosqueProfile> = logoMutex.withLock {
        if (bytes.size > MosqueLogo.MAX_IMAGE_BYTES) {
            return@withLock Outcome.Failure(
                DomainError.PayloadTooLarge("Ukuran logo maksimal 2 MB."),
            )
        }
        val existing = getProfile()
            ?: return@withLock Outcome.Failure(DomainError.NotFound("Profil masjid belum tersedia"))
        val processed = try {
            logoProcessor.process(bytes)
        } catch (error: CancellationException) {
            throw error
        } catch (error: OutOfMemoryError) {
            return@withLock Outcome.Failure(
                DomainError.Validation("file", "Logo terlalu besar untuk diproses."),
            )
        } catch (error: Exception) {
            return@withLock Outcome.Failure(
                DomainError.Validation("file", error.message ?: "Logo tidak valid."),
            )
        }

        logoDirectory.mkdirs()
        if (!logoDirectory.isDirectory) {
            return@withLock Outcome.Failure(DomainError.Storage("Folder logo tidak dapat dibuat."))
        }
        val target = File(logoDirectory, "logo-${UUID.randomUUID()}.png")
        val temp = File(logoDirectory, ".logo-${UUID.randomUUID()}.tmp")
        try {
            FileOutputStream(temp).use { output ->
                output.write(processed.bytes)
                output.flush()
            }
            moveAtomically(temp, target)
        } catch (error: Exception) {
            temp.delete()
            target.delete()
            return@withLock Outcome.Failure(
                DomainError.Storage("Logo gagal disimpan.", error),
            )
        }

        val result = dbOutcome {
            database.withTransaction {
                val entity = existing.copy(
                    logoPath = target.absolutePath,
                    updatedAt = clock.nowMillis(),
                ).toEntity()
                dao.upsert(entity)
                audit.record(
                    adminId = adminId,
                    action = "MOSQUE_LOGO_UPLOAD",
                    entityType = "mosque",
                    entityId = entity.id,
                    summary = mapOf(
                        "width" to processed.width.toString(),
                        "height" to processed.height.toString(),
                        "bytes" to processed.bytes.size.toString(),
                    ),
                    ip = ip,
                )
                entity.toDomain()
            }
        }
        if (result is Outcome.Failure) target.delete() else cleanupOldLogos(target)
        result
    }

    override suspend fun deleteLogo(
        adminId: String?,
        ip: String?,
    ): Outcome<MosqueProfile> = logoMutex.withLock {
        val existing = getProfile()
            ?: return@withLock Outcome.Failure(DomainError.NotFound("Profil masjid belum tersedia"))
        val previous = existing.logoPath?.let(::File)
        val result = dbOutcome {
            database.withTransaction {
                val entity = existing.copy(
                    logoPath = null,
                    updatedAt = clock.nowMillis(),
                ).toEntity()
                dao.upsert(entity)
                audit.record(
                    adminId = adminId,
                    action = "MOSQUE_LOGO_DELETE",
                    entityType = "mosque",
                    entityId = entity.id,
                    ip = ip,
                )
                entity.toDomain()
            }
        }
        if (result is Outcome.Success) {
            previous?.delete()
            cleanupOldLogos(keep = null)
        }
        result
    }

    private fun cleanupOldLogos(keep: File?) {
        logoDirectory.listFiles { file -> file.isFile && file.name.startsWith("logo-") }
            ?.forEach { file -> if (file.absolutePath != keep?.absolutePath) file.delete() }
    }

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
                throw DomainError.Storage("Logo gagal disimpan.")
            }
        }
    }
}

class RoomSettingsRepository(
    private val database: AppDatabase,
    private val clock: AppClock,
) : SettingsRepository {
    override fun observe(key: String): Flow<String?> = database.appSettingDao().observe(key)

    override suspend fun get(key: String): String? = database.appSettingDao().get(key)

    override suspend fun put(key: String, value: String) {
        database.appSettingDao().put(
            AppSettingEntity(key = key, value = value, updatedAt = clock.nowMillis()),
        )
    }

    override suspend fun isSetupCompleted(): Boolean =
        get(AppSettingKeys.SETUP_COMPLETED) == "true"
}
