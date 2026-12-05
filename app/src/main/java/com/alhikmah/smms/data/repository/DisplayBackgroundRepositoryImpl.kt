package com.alhikmah.smms.data.repository

import androidx.room.withTransaction
import com.alhikmah.smms.data.db.AppDatabase
import com.alhikmah.smms.data.db.entity.AppSettingEntity
import com.alhikmah.smms.domain.DomainError
import com.alhikmah.smms.domain.Outcome
import com.alhikmah.smms.domain.model.BackgroundMode
import com.alhikmah.smms.domain.model.DisplayBackground
import com.alhikmah.smms.domain.repository.DisplayBackgroundRepository
import com.alhikmah.smms.domain.settings.AppSettingKeys
import com.alhikmah.smms.platform.AppClock
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import kotlin.math.max
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class DisplayBackgroundRepositoryImpl(
    private val database: AppDatabase,
    private val directory: File,
    private val clock: AppClock,
    private val audit: AuditWriter,
    private val processor: DisplayBackgroundImageProcessor = DisplayBackgroundImageProcessor(),
) : DisplayBackgroundRepository {
    private val dao = database.appSettingDao()
    private val mutex = Mutex()

    override fun observe(): Flow<DisplayBackground> = combine(
        dao.observe(AppSettingKeys.DISPLAY_BACKGROUND_MODE),
        dao.observe(AppSettingKeys.DISPLAY_BACKGROUND_COLOR),
        dao.observe(AppSettingKeys.DISPLAY_BACKGROUND_DIM_PERCENT),
        dao.observe(AppSettingKeys.DISPLAY_BACKGROUND_IMAGE_VERSION),
    ) { mode, color, dim, version ->
        normalize(mode, color, dim, version)
    }.distinctUntilChanged()

    override suspend fun get(): DisplayBackground = normalize(
        mode = dao.get(AppSettingKeys.DISPLAY_BACKGROUND_MODE),
        color = dao.get(AppSettingKeys.DISPLAY_BACKGROUND_COLOR),
        dim = dao.get(AppSettingKeys.DISPLAY_BACKGROUND_DIM_PERCENT),
        version = dao.get(AppSettingKeys.DISPLAY_BACKGROUND_IMAGE_VERSION),
    )

    override suspend fun update(
        config: DisplayBackground,
        adminId: String?,
        ip: String?,
    ): Outcome<DisplayBackground> = mutex.withLock {
        val normalizedColor = config.colorHex.uppercase()
        val validation = validate(normalizedColor, config.dimPercent)
        if (validation != null) return@withLock Outcome.Failure(validation)

        val current = get()
        if (config.mode == BackgroundMode.IMAGE && current.imagePath == null) {
            return@withLock Outcome.Failure(
                DomainError.Validation("image", "Unggah gambar terlebih dahulu sebelum memilih mode gambar."),
            )
        }

        dbOutcome {
            database.withTransaction {
                putSetting(AppSettingKeys.DISPLAY_BACKGROUND_MODE, config.mode.id)
                putSetting(AppSettingKeys.DISPLAY_BACKGROUND_COLOR, normalizedColor)
                putSetting(AppSettingKeys.DISPLAY_BACKGROUND_DIM_PERCENT, config.dimPercent.toString())
                audit.record(
                    adminId = adminId,
                    action = "DISPLAY_BACKGROUND_UPDATE",
                    entityType = "display_background",
                    entityId = "default",
                    summary = mapOf(
                        "mode" to config.mode.id,
                        "color" to normalizedColor,
                        "dimPercent" to config.dimPercent.toString(),
                    ),
                    ip = ip,
                )
            }
            get()
        }
    }

    override suspend fun saveImage(
        bytes: ByteArray,
        adminId: String?,
        ip: String?,
    ): Outcome<DisplayBackground> = mutex.withLock {
        if (bytes.size > DisplayBackground.MAX_IMAGE_BYTES) {
            return@withLock Outcome.Failure(
                DomainError.PayloadTooLarge("Ukuran gambar maksimal 8 MB."),
            )
        }

        val processed = try {
            processor.process(bytes)
        } catch (error: CancellationException) {
            throw error
        } catch (error: OutOfMemoryError) {
            return@withLock Outcome.Failure(
                DomainError.Validation("image", "Gambar terlalu besar untuk diproses."),
            )
        } catch (error: Exception) {
            return@withLock Outcome.Failure(
                DomainError.Validation("image", error.message ?: "Gambar tidak valid."),
            )
        }

        val current = get()
        val version = max(clock.nowMillis(), (current.imageVersion ?: 0L) + 1L)
        val target = File(directory, "background-$version.jpg")
        val temp = File(directory, "background-$version.tmp")
        val result = dbOutcome {
            directory.mkdirs()
            if (!directory.isDirectory) {
                throw DomainError.Storage("Folder background tidak dapat dibuat.")
            }
            FileOutputStream(temp).use { output ->
                output.write(processed.bytes)
                output.flush()
            }
            moveAtomically(temp, target)
            try {
                database.withTransaction {
                    putSetting(AppSettingKeys.DISPLAY_BACKGROUND_IMAGE_VERSION, version.toString())
                    audit.record(
                        adminId = adminId,
                        action = "DISPLAY_BACKGROUND_IMAGE_UPLOAD",
                        entityType = "display_background",
                        entityId = "default",
                        summary = mapOf(
                            "version" to version.toString(),
                            "width" to processed.width.toString(),
                            "height" to processed.height.toString(),
                            "bytes" to processed.bytes.size.toString(),
                        ),
                        ip = ip,
                    )
                }
            } catch (error: Throwable) {
                target.delete()
                throw error
            }
            cleanupOldImages(version)
            get()
        }
        temp.delete()
        if (result is Outcome.Failure) target.delete()
        result
    }

    override suspend fun deleteImage(
        adminId: String?,
        ip: String?,
    ): Outcome<DisplayBackground> = mutex.withLock {
        dbOutcome {
            database.withTransaction {
                putSetting(AppSettingKeys.DISPLAY_BACKGROUND_MODE, BackgroundMode.THEME.id)
                putSetting(AppSettingKeys.DISPLAY_BACKGROUND_IMAGE_VERSION, "0")
                audit.record(
                    adminId = adminId,
                    action = "DISPLAY_BACKGROUND_IMAGE_DELETE",
                    entityType = "display_background",
                    entityId = "default",
                    summary = mapOf("mode" to BackgroundMode.THEME.id),
                    ip = ip,
                )
            }
            directory.listFiles { file -> file.name.startsWith("background-") }
                ?.forEach { it.delete() }
            get()
        }
    }

    private suspend fun putSetting(key: String, value: String) {
        dao.put(AppSettingEntity(key = key, value = value, updatedAt = clock.nowMillis()))
    }

    private fun normalize(
        mode: String?,
        color: String?,
        dim: String?,
        version: String?,
    ): DisplayBackground {
        val parsedMode = BackgroundMode.fromId(mode) ?: BackgroundMode.THEME
        val parsedColor = color?.uppercase()?.takeIf { DisplayBackground.COLOR_PATTERN.matches(it) }
            ?: DisplayBackground.DEFAULT_COLOR
        val parsedDim = dim?.toIntOrNull()
            ?.takeIf { it in DisplayBackground.MIN_DIM..DisplayBackground.MAX_DIM }
            ?: DisplayBackground.DEFAULT_DIM
        val parsedVersion = version?.toLongOrNull()?.takeIf { it > 0L }
        val file = parsedVersion?.let { File(directory, "background-$it.jpg") }?.takeIf { it.isFile }
        val effectiveMode = if (parsedMode == BackgroundMode.IMAGE && file == null) {
            BackgroundMode.THEME
        } else {
            parsedMode
        }
        return DisplayBackground(
            mode = effectiveMode,
            colorHex = parsedColor,
            dimPercent = parsedDim,
            imageVersion = file?.let { parsedVersion },
            imagePath = file?.absolutePath,
        )
    }

    private fun validate(color: String, dim: Int): DomainError? {
        if (!DisplayBackground.COLOR_PATTERN.matches(color)) {
            return DomainError.Validation("color", "Warna harus berformat #RRGGBB.")
        }
        if (dim !in DisplayBackground.MIN_DIM..DisplayBackground.MAX_DIM) {
            return DomainError.Validation("dimPercent", "Peredup harus antara 0 dan 80 persen.")
        }
        return null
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
                throw DomainError.Storage("Gambar gagal disimpan.")
            }
        }
    }

    private fun cleanupOldImages(activeVersion: Long) {
        directory.listFiles { file ->
            file.name.startsWith("background-") && file.name != "background-$activeVersion.jpg"
        }?.forEach { it.delete() }
    }
}
