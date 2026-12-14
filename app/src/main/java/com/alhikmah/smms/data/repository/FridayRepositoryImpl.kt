package com.alhikmah.smms.data.repository

import androidx.room.withTransaction
import com.alhikmah.smms.data.db.AppDatabase
import com.alhikmah.smms.data.db.DbFormats
import com.alhikmah.smms.data.db.entity.AppSettingEntity
import com.alhikmah.smms.data.db.entity.AudioPlaylistTrackEntity
import com.alhikmah.smms.data.db.entity.FridayAssignmentEntity
import com.alhikmah.smms.data.db.entity.FridayServiceEntity
import com.alhikmah.smms.data.db.toDomain
import com.alhikmah.smms.data.db.toEntity
import com.alhikmah.smms.domain.DomainError
import com.alhikmah.smms.domain.Outcome
import com.alhikmah.smms.domain.model.AudioPlaylistSlot
import com.alhikmah.smms.domain.model.FridayAssignment
import com.alhikmah.smms.domain.model.FridayConfig
import com.alhikmah.smms.domain.model.FridayRole
import com.alhikmah.smms.domain.model.FridayService
import com.alhikmah.smms.domain.repository.FridayRepository
import com.alhikmah.smms.domain.settings.AppSettingKeys
import com.alhikmah.smms.domain.validation.Validators
import com.alhikmah.smms.platform.AppClock
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

class RoomFridayRepository(
    private val database: AppDatabase,
    private val clock: AppClock,
    private val audit: AuditWriter,
) : FridayRepository {
    private val dao = database.fridayDao()
    private val officerDao = database.officerDao()
    private val settingsDao = database.appSettingDao()
    private val playlistDao = database.audioPlaylistTrackDao()

    override fun observeUpcoming(fromDate: LocalDate, limit: Int): Flow<List<FridayService>> =
        dao.observeUpcoming(DbFormats.formatDate(fromDate), limit)
            .map { rows -> rows.map { it.toDomain() } }

    override fun observeAssignments(serviceId: String): Flow<List<FridayAssignment>> =
        dao.observeAssignments(serviceId)
            .map { rows -> rows.map { it.toDomain() } }

    override fun observeConfig(): Flow<FridayConfig> {
        val mainAudio = combine(
            settingsDao.observe(AppSettingKeys.FRIDAY_MAIN_AUDIO_ENABLED),
            settingsDao.observe(AppSettingKeys.FRIDAY_MAIN_AUDIO_ASSET_ID),
            settingsDao.observe(AppSettingKeys.FRIDAY_MAIN_AUDIO_LEAD_MINUTES),
            settingsDao.observe(AppSettingKeys.FRIDAY_MAIN_AUDIO_LOOP),
        ) { enabled, assetId, leadMinutes, loop ->
            listOf(enabled, assetId, leadMinutes, loop)
        }
        val timing = combine(
            settingsDao.observe(AppSettingKeys.FRIDAY_PRE_AZAN_SECONDS),
            settingsDao.observe(AppSettingKeys.FRIDAY_AZAN_MINUTES),
        ) { preAzan, azan -> listOf(preAzan, azan) }
        return combine(dao.observeConfig(), mainAudio, timing, playlistDao.observeAll()) {
                row, audio, timingValues, tracks ->
            (row?.toDomain() ?: FridayConfig()).withMainAudioSettings(
                enabled = audio[0],
                assetId = audio[1],
                leadMinutes = audio[2],
                loop = audio[3],
            ).withFridayTiming(
                preAzanSeconds = timingValues[0],
                azanMinutes = timingValues[1],
            ).normalizedTiming().withPlaylists(tracks)
        }
    }

    override suspend fun getConfig(): FridayConfig =
        (dao.getConfig()?.toDomain() ?: FridayConfig()).withMainAudioSettings(
            enabled = settingsDao.get(AppSettingKeys.FRIDAY_MAIN_AUDIO_ENABLED),
            assetId = settingsDao.get(AppSettingKeys.FRIDAY_MAIN_AUDIO_ASSET_ID),
            leadMinutes = settingsDao.get(AppSettingKeys.FRIDAY_MAIN_AUDIO_LEAD_MINUTES),
            loop = settingsDao.get(AppSettingKeys.FRIDAY_MAIN_AUDIO_LOOP),
        ).withFridayTiming(
            preAzanSeconds = settingsDao.get(AppSettingKeys.FRIDAY_PRE_AZAN_SECONDS),
            azanMinutes = settingsDao.get(AppSettingKeys.FRIDAY_AZAN_MINUTES),
        ).normalizedTiming().withPlaylists(playlistDao.getAll())

    override suspend fun updateConfig(
        config: FridayConfig,
        adminId: String?,
        ip: String?,
    ): Outcome<FridayConfig> {
        val audioIds = normalizeAudioPlaylist(config.audioAssetIds, config.audioAssetId)
        val mainIds = normalizeAudioPlaylist(config.mainAudioAssetIds, config.mainAudioAssetId)
        val normalized = config.copy(
            audioAssetIds = audioIds,
            audioAssetId = audioIds.firstOrNull(),
            mainAudioAssetIds = mainIds,
            mainAudioAssetId = mainIds.firstOrNull(),
        )
        Validators.fridayConfig(normalized)?.let { return Outcome.Failure(it) }
        return dbOutcome {
            validatePlaylist(
                ids = audioIds,
                enabled = normalized.audioEnabled,
                field = "audioAssetIds",
                label = "audio prioritas Jumat",
            )
            validatePlaylist(
                ids = mainIds,
                enabled = normalized.mainAudioEnabled,
                field = "mainAudioAssetIds",
                label = "audio utama Jumat",
            )
            val now = clock.nowMillis()
            val saved = normalized.copy(updatedAt = now)
            database.withTransaction {
                dao.upsertConfig(saved.toEntity())
                putMainAudioSettings(saved, now)
                putFridayTimingSettings(saved, now)
                replacePlaylist(AudioPlaylistSlot.FRIDAY_TARHIM, saved.audioAssetIds)
                replacePlaylist(AudioPlaylistSlot.FRIDAY_MAIN, saved.mainAudioAssetIds)
                audit.record(
                    adminId = adminId,
                    action = "FRIDAY_CONFIG_UPDATE",
                    entityType = "friday_config",
                    entityId = FridayConfig.DEFAULT_ID,
                    summary = mapOf(
                        "enabled" to saved.enabled.toString(),
                        "audioEnabled" to saved.audioEnabled.toString(),
                        "mainAudioEnabled" to saved.mainAudioEnabled.toString(),
                        "preAzanSeconds" to saved.preAzanSeconds.toString(),
                        "azanMinutes" to saved.azanMinutes.toString(),
                        "khutbahMinutes" to saved.khutbahMinutes.toString(),
                        "shalatMinutes" to saved.shalatMinutes.toString(),
                    ),
                    ip = ip,
                )
            }
            saved
        }
    }

    private suspend fun validatePlaylist(
        ids: List<String>,
        enabled: Boolean,
        field: String,
        label: String,
    ) {
        if (ids.size > AudioPlaylistSlot.MAX_TRACKS) {
            throw DomainError.Validation(
                field,
                "Maksimal ${AudioPlaylistSlot.MAX_TRACKS} audio untuk $label.",
            )
        }
        if (enabled && ids.isEmpty()) {
            throw DomainError.Validation(field, "Pilih $label.")
        }
        ids.forEach { id ->
            val asset = database.mediaAssetDao().getById(id)
                ?: throw DomainError.Validation(field, "Audio tidak ditemukan.")
            if (asset.kind != "AUDIO") {
                throw DomainError.Validation(field, "Asset harus berupa audio.")
            }
        }
    }

    private suspend fun replacePlaylist(slotKey: String, assetIds: List<String>) {
        playlistDao.deleteBySlot(slotKey)
        if (assetIds.isNotEmpty()) {
            playlistDao.upsertAll(audioPlaylistEntities(slotKey, assetIds))
        }
    }

    private fun FridayConfig.withPlaylists(
        tracks: List<AudioPlaylistTrackEntity>,
    ): FridayConfig {
        val tarhim = normalizeAudioPlaylist(
            tracks.filter { it.slotKey == AudioPlaylistSlot.FRIDAY_TARHIM }
                .sortedBy { it.sortOrder }
                .map { it.assetId },
            audioAssetId,
        )
        val main = normalizeAudioPlaylist(
            tracks.filter { it.slotKey == AudioPlaylistSlot.FRIDAY_MAIN }
                .sortedBy { it.sortOrder }
                .map { it.assetId },
            mainAudioAssetId,
        )
        return copy(
            audioAssetIds = tarhim,
            audioAssetId = tarhim.firstOrNull(),
            mainAudioAssetIds = main,
            mainAudioAssetId = main.firstOrNull(),
        )
    }

    private suspend fun putMainAudioSettings(config: FridayConfig, now: Long) {
        settingsDao.put(
            AppSettingEntity(
                key = AppSettingKeys.FRIDAY_MAIN_AUDIO_ENABLED,
                value = config.mainAudioEnabled.toString(),
                updatedAt = now,
            ),
        )
        settingsDao.put(
            AppSettingEntity(
                key = AppSettingKeys.FRIDAY_MAIN_AUDIO_ASSET_ID,
                value = config.mainAudioAssetId.orEmpty(),
                updatedAt = now,
            ),
        )
        settingsDao.put(
            AppSettingEntity(
                key = AppSettingKeys.FRIDAY_MAIN_AUDIO_LEAD_MINUTES,
                value = config.mainAudioLeadMinutes.toString(),
                updatedAt = now,
            ),
        )
        settingsDao.put(
            AppSettingEntity(
                key = AppSettingKeys.FRIDAY_MAIN_AUDIO_LOOP,
                value = config.mainAudioLoop.toString(),
                updatedAt = now,
            ),
        )
    }

    private suspend fun putFridayTimingSettings(config: FridayConfig, now: Long) {
        settingsDao.put(
            AppSettingEntity(
                key = AppSettingKeys.FRIDAY_PRE_AZAN_SECONDS,
                value = config.preAzanSeconds.toString(),
                updatedAt = now,
            ),
        )
        settingsDao.put(
            AppSettingEntity(
                key = AppSettingKeys.FRIDAY_AZAN_MINUTES,
                value = config.azanMinutes.toString(),
                updatedAt = now,
            ),
        )
    }

    private fun FridayConfig.withFridayTiming(
        preAzanSeconds: String?,
        azanMinutes: String?,
    ): FridayConfig = copy(
        preAzanSeconds = preAzanSeconds?.toIntOrNull() ?: 60,
        azanMinutes = azanMinutes?.toIntOrNull() ?: 15,
    )

    private fun FridayConfig.normalizedTiming(): FridayConfig = copy(
        preAzanSeconds = preAzanSeconds.coerceIn(30, 60),
        azanMinutes = azanMinutes.coerceIn(5, 30),
        khutbahMinutes = khutbahMinutes.coerceIn(15, 20),
        shalatMinutes = shalatMinutes.coerceIn(5, 10),
    )

    private fun FridayConfig.withMainAudioSettings(
        enabled: String?,
        assetId: String?,
        leadMinutes: String?,
        loop: String?,
    ): FridayConfig = copy(
        mainAudioEnabled = enabled?.toBooleanStrictOrNull() ?: false,
        mainAudioAssetId = assetId?.takeIf { it.isNotBlank() },
        mainAudioLeadMinutes = leadMinutes?.toIntOrNull() ?: 30,
        mainAudioLoop = loop?.toBooleanStrictOrNull() ?: true,
    )

    override suspend fun getByDate(date: LocalDate): FridayService? =
        dao.getByDate(DbFormats.formatDate(date))?.toDomain()

    override suspend fun getById(id: String): FridayService? =
        dao.getById(id)?.toDomain()

    override suspend fun getAssignments(serviceId: String): List<FridayAssignment> =
        dao.getAssignments(serviceId).map { it.toDomain() }

    override suspend fun save(
        service: FridayService,
        assignments: Map<FridayRole, String?>,
        adminId: String?,
        ip: String?,
    ): Outcome<FridayService> {
        if ((service.khutbahTopic?.length ?: 0) > 200) {
            return Outcome.Failure(
                DomainError.Validation("khutbahTopic", "Tema khutbah maksimal 200 karakter"),
            )
        }
        if ((service.notes?.length ?: 0) > 1000) {
            return Outcome.Failure(
                DomainError.Validation("notes", "Catatan maksimal 1000 karakter"),
            )
        }
        return dbOutcome {
            val now = clock.nowMillis()
            val date = DbFormats.formatDate(service.date)
            val serviceId = service.id.ifBlank { newId() }

            database.withTransaction {
                val existing = dao.getByDate(date)
                if (existing != null && existing.id != serviceId) {
                    throw DomainError.Duplicate("Jadwal Jumat tanggal $date sudah ada")
                }
                assignments.values.filterNotNull().distinct().forEach { officerId ->
                    val officer = officerDao.getById(officerId)
                        ?: throw DomainError.NotFound("Petugas tidak ditemukan")
                    if (!officer.isActive) {
                        throw DomainError.InactiveOfficer("Petugas ${officer.name} tidak aktif")
                    }
                }

                val entity = service.copy(
                    id = serviceId,
                    createdAt = existing?.createdAt ?: service.createdAt.takeIf { it > 0 } ?: now,
                    updatedAt = now,
                ).toEntity()
                dao.upsertService(entity)

                val current = dao.getAssignments(serviceId).associateBy { it.role }
                assignments.forEach { (role, officerId) ->
                    if (officerId == null) {
                        dao.deleteAssignment(serviceId, role.id)
                    } else {
                        val assignmentId = current[role.id]?.id ?: newId()
                        dao.upsertAssignment(
                            FridayAssignmentEntity(
                                id = assignmentId,
                                fridayServiceId = serviceId,
                                officerId = officerId,
                                role = role.id,
                            ),
                        )
                    }
                }

                audit.record(
                    adminId = adminId,
                    action = if (existing == null) "FRIDAY_CREATE" else "FRIDAY_UPDATE",
                    entityType = "friday_service",
                    entityId = serviceId,
                    summary = mapOf(
                        "date" to date,
                        "khutbahTopic" to service.khutbahTopic,
                        "roles" to assignments.entries
                            .joinToString(",") { "${it.key.id}=${it.value ?: "-"}" },
                    ),
                    ip = ip,
                )
                entity.toDomain()
            }
        }
    }

    override suspend fun delete(
        id: String,
        adminId: String?,
        ip: String?,
    ): Outcome<Unit> = dbOutcome {
        database.withTransaction {
            val existing = dao.getById(id)
                ?: throw DomainError.NotFound("Jadwal Jumat tidak ditemukan")
            dao.deleteService(id)
            audit.record(
                adminId = adminId,
                action = "FRIDAY_DELETE",
                entityType = "friday_service",
                entityId = id,
                summary = mapOf("date" to existing.serviceDate),
                ip = ip,
            )
        }
    }
}
