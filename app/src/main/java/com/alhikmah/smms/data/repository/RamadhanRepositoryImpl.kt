package com.alhikmah.smms.data.repository

import androidx.room.withTransaction
import com.alhikmah.smms.data.db.AppDatabase
import com.alhikmah.smms.data.db.DbFormats
import com.alhikmah.smms.data.db.toDomain
import com.alhikmah.smms.data.db.toEntity
import com.alhikmah.smms.domain.DomainError
import com.alhikmah.smms.domain.Outcome
import com.alhikmah.smms.domain.model.MediaKind
import com.alhikmah.smms.domain.model.RamadhanConfig
import com.alhikmah.smms.domain.model.RamadhanOfficerAssignment
import com.alhikmah.smms.domain.model.RamadhanRole
import com.alhikmah.smms.domain.repository.RamadhanRepository
import com.alhikmah.smms.platform.AppClock
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class RoomRamadhanRepository(
    private val database: AppDatabase,
    private val clock: AppClock,
    private val audit: AuditWriter,
) : RamadhanRepository {
    private val dao = database.ramadhanDao()
    private val assetDao = database.mediaAssetDao()
    private val officerDao = database.officerDao()

    override fun observeConfig(): Flow<RamadhanConfig> =
        dao.observeConfig().map { row -> row?.toDomain() ?: RamadhanConfig() }

    override fun observeOfficers(): Flow<List<RamadhanOfficerAssignment>> =
        dao.observeOfficers().map { rows -> rows.map { it.toDomain() } }

    override suspend fun getConfig(): RamadhanConfig =
        dao.getConfig()?.toDomain() ?: RamadhanConfig()

    override suspend fun getOfficers(): List<RamadhanOfficerAssignment> =
        dao.getOfficers().map { it.toDomain() }

    override suspend fun updateConfig(
        config: RamadhanConfig,
        adminId: String?,
        ip: String?,
    ): Outcome<RamadhanConfig> = dbOutcome {
        validateConfig(config)?.let { throw it }
        val now = clock.nowMillis()
        val saved = config.copy(
            nights = config.effectiveNights,
            imsakOffsetMinutes = config.imsakOffsetMinutes.coerceIn(
                RamadhanConfig.MIN_IMSAK_OFFSET_MINUTES,
                RamadhanConfig.MAX_IMSAK_OFFSET_MINUTES,
            ),
            updatedAt = now,
        )
        database.withTransaction {
            dao.upsertConfig(saved.toEntity())
            audit.record(
                adminId = adminId,
                action = "RAMADHAN_CONFIG_UPDATE",
                entityType = "ramadhan_config",
                entityId = RamadhanConfig.DEFAULT_ID,
                summary = mapOf(
                    "enabled" to saved.enabled.toString(),
                    "firstNightDate" to saved.firstNightDate?.toString().orEmpty(),
                    "nights" to saved.nights.toString(),
                    "imsakOffsetMinutes" to saved.imsakOffsetMinutes.toString(),
                    "hasAudio" to saved.hasAnyImsakAudio.toString(),
                ),
                ip = ip,
            )
        }
        saved
    }

    override suspend fun replaceOfficers(
        assignments: Map<Pair<LocalDate, RamadhanRole>, String>,
        adminId: String?,
        ip: String?,
    ): Outcome<List<RamadhanOfficerAssignment>> = dbOutcome {
        if (assignments.size > RamadhanConfig.MAX_ASSIGNMENTS) {
            throw DomainError.Validation(
                "assignments",
                "Jumlah petugas melebihi batas satu bulan.",
            )
        }
        val config = getConfig()
        val firstNight = config.firstNightDate
            ?: throw DomainError.Validation(
                "firstNightDate",
                "Atur tanggal malam pertama Tarawih terlebih dahulu.",
            )
        val lastNight = firstNight.plusDays(config.effectiveNights.toLong() - 1)
        assignments.keys.forEach { (date, _) ->
            if (date.isBefore(firstNight) || date.isAfter(lastNight)) {
                throw DomainError.Validation(
                    "date",
                    "Tanggal ${DbFormats.formatDate(date)} di luar rentang Ramadhan.",
                )
            }
        }
        val officerIds = assignments.values.distinct()
        officerIds.forEach { officerId ->
            val officer = officerDao.getById(officerId)
                ?: throw DomainError.NotFound("Petugas tidak ditemukan")
            if (!officer.isActive) {
                throw DomainError.InactiveOfficer("Petugas ${officer.name} tidak aktif")
            }
        }
        val existing = dao.getOfficers().associateBy { it.nightDate to it.role }
        val saved = assignments.entries
            .sortedWith(
                compareBy<Map.Entry<Pair<LocalDate, RamadhanRole>, String>> { it.key.first }
                    .thenBy { it.key.second.ordinal },
            )
            .map { (key, officerId) ->
                RamadhanOfficerAssignment(
                    id = existing[DbFormats.formatDate(key.first) to key.second.id]?.id ?: newId(),
                    date = key.first,
                    role = key.second,
                    officerId = officerId,
                )
            }
        database.withTransaction {
            dao.deleteAllOfficers()
            if (saved.isNotEmpty()) {
                dao.upsertOfficers(saved.map { it.toEntity() })
            }
            audit.record(
                adminId = adminId,
                action = "RAMADHAN_OFFICERS_UPDATE",
                entityType = "ramadhan_officer",
                entityId = null,
                summary = mapOf(
                    "count" to saved.size.toString(),
                    "firstNightDate" to DbFormats.formatDate(firstNight),
                ),
                ip = ip,
            )
        }
        saved
    }

    private suspend fun validateConfig(config: RamadhanConfig): DomainError? {
        if (config.nights !in RamadhanConfig.MIN_NIGHTS..RamadhanConfig.MAX_NIGHTS) {
            return DomainError.Validation("nights", "Jumlah malam harus 29 atau 30.")
        }
        if (config.imsakOffsetMinutes !in
            RamadhanConfig.MIN_IMSAK_OFFSET_MINUTES..RamadhanConfig.MAX_IMSAK_OFFSET_MINUTES
        ) {
            return DomainError.Validation(
                "imsakOffsetMinutes",
                "Offset Imsak harus 1–30 menit sebelum Subuh.",
            )
        }
        val audioIds = listOfNotNull(
            config.imsak20AssetId,
            config.imsak10AssetId,
            config.imsak5AssetId,
            config.imsakNowAssetId,
        ).filter { it.isNotBlank() }
        audioIds.distinct().forEach { assetId ->
            val asset = assetDao.getById(assetId)
                ?: return DomainError.Validation("audio", "Aset audio tidak ditemukan.")
            if (asset.kind != MediaKind.AUDIO.id) {
                return DomainError.Validation("audio", "Aset harus berupa audio.")
            }
        }
        return null
    }
}
