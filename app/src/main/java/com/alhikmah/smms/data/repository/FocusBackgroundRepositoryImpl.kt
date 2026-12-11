package com.alhikmah.smms.data.repository

import androidx.room.withTransaction
import com.alhikmah.smms.data.db.AppDatabase
import com.alhikmah.smms.data.db.entity.AppSettingEntity
import com.alhikmah.smms.domain.DomainError
import com.alhikmah.smms.domain.Outcome
import com.alhikmah.smms.domain.model.FocusBackground
import com.alhikmah.smms.domain.repository.FocusBackgroundRepository
import com.alhikmah.smms.domain.settings.AppSettingKeys
import com.alhikmah.smms.platform.AppClock
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import kotlin.math.max
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Stores an optional image for the full-screen focus card. The image lives beside the normal TV
 * background in files/display so the existing backup archive includes it automatically.
 */
class FocusBackgroundRepositoryImpl(
    private val database: AppDatabase,
    private val directory: File,
    private val clock: AppClock,
    private val audit: AuditWriter,
    private val processor: DisplayBackgroundImageProcessor = DisplayBackgroundImageProcessor(),
) : FocusBackgroundRepository {
    private val dao = database.appSettingDao()
    private val mutex = Mutex()

    override fun observe(): Flow<FocusBackground> = combine(
        dao.observe(AppSettingKeys.DISPLAY_FOCUS_BACKGROUND_OPACITY),
        dao.observe(AppSettingKeys.DISPLAY_FOCUS_BACKGROUND_PANEL_OPACITY),
        dao.observe(AppSettingKeys.DISPLAY_FOCUS_BACKGROUND_IMAGE_VERSION),
    ) { opacity, panelOpacity, version ->
        normalize(opacity, panelOpacity, version)
    }.distinctUntilChanged()

    override suspend fun get(): FocusBackground = normalize(
        opacity = dao.get(AppSettingKeys.DISPLAY_FOCUS_BACKGROUND_OPACITY),
        panelOpacity = dao.get(AppSettingKeys.DISPLAY_FOCUS_BACKGROUND_PANEL_OPACITY),
        version = dao.get(AppSettingKeys.DISPLAY_FOCUS_BACKGROUND_IMAGE_VERSION),
    )

    override suspend fun update(
        opacityPercent: Int,
        panelOpacityPercent: Int,
        adminId: String?,
        ip: String?,
    ): Outcome<FocusBackground> = mutex.withLock {
        if (opacityPercent !in FocusBackground.MIN_OPACITY..FocusBackground.MAX_OPACITY) {
            return@withLock Outcome.Failure(
                DomainError.Validation("opacityPercent", "Opacity background harus 0–100 persen."),
            )
        }
        if (panelOpacityPercent !in FocusBackground.MIN_OPACITY..FocusBackground.MAX_OPACITY) {
            return@withLock Outcome.Failure(
                DomainError.Validation("panelOpacityPercent", "Opacity panel harus 0–100 persen."),
            )
        }
        dbOutcome {
            database.withTransaction {
                putSetting(AppSettingKeys.DISPLAY_FOCUS_BACKGROUND_OPACITY, opacityPercent.toString())
                putSetting(
                    AppSettingKeys.DISPLAY_FOCUS_BACKGROUND_PANEL_OPACITY,
                    panelOpacityPercent.toString(),
                )
                audit.record(
                    adminId = adminId,
                    action = "DISPLAY_FOCUS_BACKGROUND_UPDATE",
                    entityType = "display_focus_background",
                    entityId = "default",
                    summary = mapOf(
                        "opacityPercent" to opacityPercent.toString(),
                        "panelOpacityPercent" to panelOpacityPercent.toString(),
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
    ): Outcome<FocusBackground> = mutex.withLock {
        if (bytes.size > FocusBackground.MAX_IMAGE_BYTES) {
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
        val target = File(directory, "focus-background-$version.jpg")
        val temp = File(directory, "focus-background-$version.tmp")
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
                    putSetting(
                        AppSettingKeys.DISPLAY_FOCUS_BACKGROUND_IMAGE_VERSION,
                        version.toString(),
                    )
                    audit.record(
                        adminId = adminId,
                        action = "DISPLAY_FOCUS_BACKGROUND_IMAGE_UPLOAD",
                        entityType = "display_focus_background",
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
    ): Outcome<FocusBackground> = mutex.withLock {
        dbOutcome {
            database.withTransaction {
                putSetting(AppSettingKeys.DISPLAY_FOCUS_BACKGROUND_IMAGE_VERSION, "0")
                audit.record(
                    adminId = adminId,
                    action = "DISPLAY_FOCUS_BACKGROUND_IMAGE_DELETE",
                    entityType = "display_focus_background",
                    entityId = "default",
                    summary = emptyMap(),
                    ip = ip,
                )
            }
            directory.listFiles { file -> file.name.startsWith("focus-background-") }
                ?.forEach { it.delete() }
            get()
        }
    }

    private suspend fun putSetting(key: String, value: String) {
        dao.put(AppSettingEntity(key = key, value = value, updatedAt = clock.nowMillis()))
    }

    private fun normalize(
        opacity: String?,
        panelOpacity: String?,
        version: String?,
    ): FocusBackground {
        val parsedOpacity = opacity?.toIntOrNull()
            ?.takeIf { it in FocusBackground.MIN_OPACITY..FocusBackground.MAX_OPACITY }
            ?: FocusBackground.DEFAULT_OPACITY
        val parsedPanelOpacity = panelOpacity?.toIntOrNull()
            ?.takeIf { it in FocusBackground.MIN_OPACITY..FocusBackground.MAX_OPACITY }
            ?: FocusBackground.DEFAULT_PANEL_OPACITY
        val parsedVersion = version?.toLongOrNull()?.takeIf { it > 0L }
        val file = parsedVersion?.let { File(directory, "focus-background-$it.jpg") }
            ?.takeIf { it.isFile }
        return FocusBackground(
            opacityPercent = parsedOpacity,
            panelOpacityPercent = parsedPanelOpacity,
            imageVersion = file?.let { parsedVersion },
            imagePath = file?.absolutePath,
        )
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
            file.name.startsWith("focus-background-") &&
                file.name != "focus-background-$activeVersion.jpg"
        }?.forEach { it.delete() }
    }
}
