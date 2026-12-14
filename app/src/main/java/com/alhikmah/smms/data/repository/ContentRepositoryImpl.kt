package com.alhikmah.smms.data.repository

import androidx.room.withTransaction
import com.alhikmah.smms.data.db.AppDatabase
import com.alhikmah.smms.data.db.entity.FridayInspirationFlagEntity
import com.alhikmah.smms.data.db.entity.AudioPlaylistTrackEntity
import com.alhikmah.smms.data.db.entity.MediaAssetEntity
import com.alhikmah.smms.data.db.entity.RamadhanInspirationFlagEntity
import com.alhikmah.smms.data.db.toDomain
import com.alhikmah.smms.data.db.toEntity
import com.alhikmah.smms.domain.DomainError
import com.alhikmah.smms.domain.Outcome
import com.alhikmah.smms.domain.media.YouTubeUrlParser
import com.alhikmah.smms.domain.model.AudioEvent
import com.alhikmah.smms.domain.model.AudioMarker
import com.alhikmah.smms.domain.model.AudioMarkerSlot
import com.alhikmah.smms.domain.model.AudioPlaylistSlot
import com.alhikmah.smms.domain.model.AudioPriorityEvent
import com.alhikmah.smms.domain.model.InspirationCategory
import com.alhikmah.smms.domain.model.InspirationItem
import com.alhikmah.smms.domain.model.MediaAsset
import com.alhikmah.smms.domain.model.MediaCategory
import com.alhikmah.smms.domain.model.MediaKind
import com.alhikmah.smms.domain.model.MediaPresentation
import com.alhikmah.smms.domain.model.MediaSlide
import com.alhikmah.smms.domain.model.MediaSourceType
import com.alhikmah.smms.domain.model.PrayerName
import com.alhikmah.smms.domain.repository.InspirationRepository
import com.alhikmah.smms.domain.repository.MediaRepository
import com.alhikmah.smms.domain.validation.Validators
import com.alhikmah.smms.platform.AppClock
import java.net.URI
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

class RoomInspirationRepository(
    private val database: AppDatabase,
    private val clock: AppClock,
    private val audit: AuditWriter,
) : InspirationRepository {
    private val dao = database.inspirationDao()
    private val flagDao = database.fridayInspirationFlagDao()
    private val ramadhanFlagDao = database.ramadhanInspirationFlagDao()

    override fun observeActive(): Flow<List<InspirationItem>> =
        combine(
            dao.observeActive(),
            flagDao.observeAll(),
            ramadhanFlagDao.observeAll(),
        ) { rows, fridayFlags, ramadhanFlags ->
            applyFlags(
                rows,
                fridayFlags.map { it.inspirationId }.toSet(),
                ramadhanFlags.map { it.inspirationId }.toSet(),
            )
        }

    override fun observeAll(): Flow<List<InspirationItem>> =
        combine(
            dao.observeAll(),
            flagDao.observeAll(),
            ramadhanFlagDao.observeAll(),
        ) { rows, fridayFlags, ramadhanFlags ->
            applyFlags(
                rows,
                fridayFlags.map { it.inspirationId }.toSet(),
                ramadhanFlags.map { it.inspirationId }.toSet(),
            )
        }

    override suspend fun getAll(): List<InspirationItem> =
        observeAll().first()

    override suspend fun create(
        item: InspirationItem,
        adminId: String?,
        ip: String?,
    ): Outcome<InspirationItem> = dbOutcome {
        validate(item)?.let { throw it }
        val now = clock.nowMillis()
        val saved = item.copy(
            id = item.id.ifBlank { newId() },
            text = item.text.trim(),
            arabicText = item.arabicText?.trim()?.takeIf { it.isNotEmpty() },
            source = item.source?.trim()?.takeIf { it.isNotEmpty() },
            createdAt = item.createdAt.takeIf { it > 0 } ?: now,
            updatedAt = now,
        )
        database.withTransaction {
            dao.upsert(saved.toEntity())
            writeFlags(saved)
            audit.record(
                adminId = adminId,
                action = "INSPIRATION_CREATE",
                entityType = "inspiration",
                entityId = saved.id,
                summary = mapOf(
                    "category" to saved.category.id,
                    "fridayOnly" to saved.fridayOnly.toString(),
                    "ramadhanOnly" to saved.ramadhanOnly.toString(),
                ),
                ip = ip,
            )
        }
        saved
    }

    override suspend fun update(
        item: InspirationItem,
        adminId: String?,
        ip: String?,
    ): Outcome<InspirationItem> = dbOutcome {
        validate(item)?.let { throw it }
        val existing = dao.getById(item.id) ?: throw DomainError.NotFound("Inspirasi tidak ditemukan")
        val saved = item.copy(
            text = item.text.trim(),
            arabicText = item.arabicText?.trim()?.takeIf { it.isNotEmpty() },
            source = item.source?.trim()?.takeIf { it.isNotEmpty() },
            createdAt = existing.createdAt,
            updatedAt = clock.nowMillis(),
        )
        database.withTransaction {
            dao.upsert(saved.toEntity())
            writeFlags(saved)
            audit.record(
                adminId = adminId,
                action = "INSPIRATION_UPDATE",
                entityType = "inspiration",
                entityId = saved.id,
                summary = mapOf(
                    "category" to saved.category.id,
                    "fridayOnly" to saved.fridayOnly.toString(),
                    "ramadhanOnly" to saved.ramadhanOnly.toString(),
                ),
                ip = ip,
            )
        }
        saved
    }

    private suspend fun writeFlags(item: InspirationItem) {
        if (item.fridayOnly) {
            flagDao.upsert(
                FridayInspirationFlagEntity(
                    inspirationId = item.id,
                    createdAt = item.updatedAt,
                ),
            )
        } else {
            flagDao.delete(item.id)
        }
        if (item.ramadhanOnly) {
            ramadhanFlagDao.upsert(
                RamadhanInspirationFlagEntity(
                    inspirationId = item.id,
                    createdAt = item.updatedAt,
                ),
            )
        } else {
            ramadhanFlagDao.delete(item.id)
        }
    }

    private fun applyFlags(
        rows: List<com.alhikmah.smms.data.db.entity.InspirationEntity>,
        fridayIds: Set<String>,
        ramadhanIds: Set<String>,
    ): List<InspirationItem> = rows.map { row ->
        row.toDomain().copy(
            fridayOnly = row.id in fridayIds,
            ramadhanOnly = row.id in ramadhanIds,
        )
    }

    override suspend fun delete(id: String, adminId: String?, ip: String?): Outcome<Unit> = dbOutcome {
        database.withTransaction {
            val existing = dao.getById(id) ?: throw DomainError.NotFound("Inspirasi tidak ditemukan")
            dao.delete(id)
            audit.record(
                adminId = adminId,
                action = "INSPIRATION_DELETE",
                entityType = "inspiration",
                entityId = id,
                summary = mapOf("category" to existing.category),
                ip = ip,
            )
        }
    }

    private fun validate(item: InspirationItem): DomainError? {
        if (item.text.trim().isEmpty()) return DomainError.Validation("text", "Teks wajib diisi.")
        if (item.text.length > 1000) return DomainError.Validation("text", "Teks maksimal 1000 karakter.")
        if ((item.arabicText?.length ?: 0) > 2000) {
            return DomainError.Validation("arabicText", "Teks Arab maksimal 2000 karakter.")
        }
        if ((item.source?.length ?: 0) > 200) {
            return DomainError.Validation("source", "Sumber maksimal 200 karakter.")
        }
        if (item.sortOrder < 0) return DomainError.Validation("sortOrder", "Urutan tidak boleh negatif.")
        return null
    }
}

class RoomMediaRepository(
    private val database: AppDatabase,
    private val fileStore: MediaFileStore,
    private val clock: AppClock,
    private val audit: AuditWriter,
) : MediaRepository {
    private val assetDao = database.mediaAssetDao()
    private val audioDao = database.audioEventDao()
    private val priorityDao = database.audioPriorityEventDao()
    private val playlistDao = database.audioPlaylistTrackDao()
    private val markerDao = database.audioMarkerDao()
    private val slideDao = database.mediaSlideDao()

    override fun observeAssets(): Flow<List<MediaAsset>> =
        assetDao.observeAll().map { rows -> rows.map { it.toDomain() } }

    override fun observeAudioEvents(): Flow<List<AudioEvent>> =
        combine(audioDao.observeAll(), playlistDao.observeAll()) { rows, tracks ->
            val bySlot = tracks.groupBy { it.slotKey }
            rows.map { row ->
                row.toDomain().withPlaylist(bySlot[AudioPlaylistSlot.event(
                    PrayerName.fromId(row.prayerName) ?: PrayerName.SUBUH,
                )].orEmpty().map { it.assetId })
            }
        }

    override fun observeAudioPriorityEvents(): Flow<List<AudioPriorityEvent>> =
        combine(priorityDao.observeAll(), playlistDao.observeAll()) { rows, tracks ->
            val bySlot = tracks.groupBy { it.slotKey }
            rows.map { row ->
                row.toDomain().withPlaylist(bySlot[AudioPlaylistSlot.priority(
                    PrayerName.fromId(row.prayerName) ?: PrayerName.SUBUH,
                )].orEmpty().map { it.assetId })
            }
        }

    override fun observeAudioMarkers(): Flow<List<AudioMarker>> =
        markerDao.observeAll().map { rows ->
            if (rows.isEmpty()) defaultAudioMarkers() else rows.map { it.toDomain() }
        }

    override fun observeMediaSlides(): Flow<List<MediaSlide>> =
        slideDao.observeAll().map { rows -> rows.map { it.toDomain() } }

    override suspend fun getAssets(): List<MediaAsset> =
        assetDao.observeAll().first().map { it.toDomain() }

    override suspend fun getAsset(id: String): MediaAsset? =
        assetDao.getById(id)?.toDomain()

    override suspend fun getAudioEvents(): List<AudioEvent> {
        val bySlot = playlistDao.getAll().groupBy { it.slotKey }
        return audioDao.getAll().map { row ->
            row.toDomain().withPlaylist(
                bySlot[AudioPlaylistSlot.event(
                    PrayerName.fromId(row.prayerName) ?: PrayerName.SUBUH,
                )].orEmpty().map { it.assetId },
            )
        }
    }

    override suspend fun getAudioPriorityEvents(): List<AudioPriorityEvent> {
        val bySlot = playlistDao.getAll().groupBy { it.slotKey }
        return priorityDao.getAll().map { row ->
            row.toDomain().withPlaylist(
                bySlot[AudioPlaylistSlot.priority(
                    PrayerName.fromId(row.prayerName) ?: PrayerName.SUBUH,
                )].orEmpty().map { it.assetId },
            )
        }
    }

    override suspend fun getAudioMarkers(): List<AudioMarker> {
        val rows = markerDao.getAll()
        return if (rows.isEmpty()) defaultAudioMarkers() else rows.map { it.toDomain() }
    }

    override suspend fun getMediaSlides(): List<MediaSlide> =
        slideDao.getAll().map { it.toDomain() }

    override suspend fun createAsset(
        kind: MediaKind,
        category: MediaCategory?,
        title: String,
        extension: String,
        bytes: ByteArray,
        adminId: String?,
        ip: String?,
    ): Outcome<MediaAsset> = dbOutcome {
        if (title.trim().isEmpty()) throw DomainError.Validation("title", "Judul wajib diisi.")
        if (kind == MediaKind.VIDEO && category != null) {
            throw DomainError.Validation("category", "Kategori audio tidak berlaku untuk video.")
        }
        val stored = try {
            fileStore.store(kind, extension, bytes)
        } catch (error: MediaFileException) {
            throw DomainError.Validation("file", error.message ?: "File media tidak valid.")
        }
        val now = clock.nowMillis()
        val asset = MediaAsset(
            id = newId(),
            kind = kind,
            category = category,
            title = title.trim(),
            sourceType = MediaSourceType.FILE,
            filePath = stored.path,
            mimeType = stored.mimeType,
            sizeBytes = stored.sizeBytes,
            durationMs = stored.durationMs,
            createdAt = now,
            updatedAt = now,
        )
        try {
            database.withTransaction {
                assetDao.upsert(asset.toEntity())
                audit.record(
                    adminId = adminId,
                    action = "MEDIA_ASSET_UPLOAD",
                    entityType = "media_asset",
                    entityId = asset.id,
                    summary = mapOf("kind" to kind.id, "bytes" to asset.sizeBytes.toString()),
                    ip = ip,
                )
            }
        } catch (error: Throwable) {
            fileStore.delete(stored.path)
            throw error
        }
        asset
    }

    override suspend fun deleteAsset(id: String, adminId: String?, ip: String?): Outcome<Unit> = dbOutcome {
        database.withTransaction {
            val asset = assetDao.getById(id) ?: throw DomainError.NotFound("Media tidak ditemukan")
            if (assetDao.countAudioReferences(id) > 0 ||
                assetDao.countAudioPriorityReferences(id) > 0 ||
                playlistDao.countByAsset(id) > 0 ||
                assetDao.countAudioMarkerReferences(id) > 0 ||
                assetDao.countFridayAudioReferences(id) > 0 ||
                assetDao.countRamadhanAudioReferences(id) > 0 ||
                assetDao.countSlideReferences(id) > 0
            ) {
                throw DomainError.Conflict(
                    "Media masih dipakai oleh audio, penanda, Jumat, Ramadhan, atau slide.",
                )
            }
            assetDao.delete(id)
            fileStore.delete(asset.filePath)
            audit.record(
                adminId = adminId,
                action = "MEDIA_ASSET_DELETE",
                entityType = "media_asset",
                entityId = id,
                summary = mapOf("kind" to asset.kind),
                ip = ip,
            )
        }
    }

    override suspend fun replaceAudioEvents(
        events: List<AudioEvent>,
        adminId: String?,
        ip: String?,
    ): Outcome<List<AudioEvent>> = dbOutcome {
        if (events.map { it.prayer }.distinct().size != events.size) {
            throw DomainError.Validation("events", "Setiap shalat hanya boleh memiliki satu event.")
        }
        val byPrayer = events.associateBy { it.prayer }
        PrayerName.entries.forEach { prayer ->
            if (!byPrayer.containsKey(prayer)) {
                throw DomainError.Validation("events", "Event untuk ${prayer.label} wajib ada.")
            }
        }
        events.forEach { event ->
            if (event.leadMinutes !in 1..60) {
                throw DomainError.Validation("leadMinutes", "Offset harus 1–60 menit.")
            }
            val ids = normalizeAudioPlaylist(event.assetIds, event.assetId)
            if (ids.size > AudioPlaylistSlot.MAX_TRACKS) {
                throw DomainError.Validation(
                    "assetIds",
                    "Maksimal ${AudioPlaylistSlot.MAX_TRACKS} audio per shalat.",
                )
            }
            if (event.enabled && ids.isEmpty()) {
                throw DomainError.Validation("assetIds", "Pilih audio untuk ${event.prayer.label}.")
            }
            ids.forEach { id ->
                val asset = assetDao.getById(id)
                    ?: throw DomainError.Validation("assetIds", "Audio tidak ditemukan.")
                if (asset.kind != MediaKind.AUDIO.id) {
                    throw DomainError.Validation("assetIds", "Asset harus berupa audio.")
                }
            }
        }
        val normalized = events.map { event ->
            val ids = normalizeAudioPlaylist(event.assetIds, event.assetId)
            event.copy(assetIds = ids, assetId = ids.firstOrNull())
        }
        val now = clock.nowMillis()
        database.withTransaction {
            audioDao.upsertAll(normalized.map { it.copy(updatedAt = now).toEntity() })
            normalized.forEach { event ->
                val slot = AudioPlaylistSlot.event(event.prayer)
                playlistDao.deleteBySlot(slot)
                if (event.assetIds.isNotEmpty()) {
                    playlistDao.upsertAll(
                        event.assetIds.mapIndexed { index, assetId ->
                            AudioPlaylistTrackEntity(slot, assetId, index)
                        },
                    )
                }
            }
            audit.record(
                adminId = adminId,
                action = "AUDIO_EVENT_UPDATE",
                entityType = "audio_event",
                entityId = null,
                summary = mapOf("events" to events.count { it.enabled }.toString()),
                ip = ip,
            )
        }
        getAudioEvents()
    }

    override suspend fun replaceAudioMarkers(
        markers: List<AudioMarker>,
        adminId: String?,
        ip: String?,
    ): Outcome<List<AudioMarker>> = dbOutcome {
        if (markers.size != AudioMarkerSlot.entries.size ||
            markers.map { it.slot }.distinct().size != AudioMarkerSlot.entries.size
        ) {
            throw DomainError.Validation("markers", "Semua slot penanda audio wajib diisi.")
        }
        markers.forEach { marker ->
            Validators.audioMarker(marker)?.let { throw it }
            if (marker.enabled) {
                val asset = marker.assetId?.let { assetDao.getById(it) }
                    ?: throw DomainError.Validation("assetId", "Pilih audio untuk ${marker.slot.label}.")
                if (asset.kind != MediaKind.AUDIO.id) {
                    throw DomainError.Validation("assetId", "Asset harus berupa audio.")
                }
            }
        }
        val now = clock.nowMillis()
        database.withTransaction {
            markerDao.upsertAll(markers.map { it.copy(updatedAt = now).toEntity() })
            audit.record(
                adminId = adminId,
                action = "AUDIO_MARKER_UPDATE",
                entityType = "audio_marker",
                entityId = null,
                summary = mapOf("enabled" to markers.count { it.enabled }.toString()),
                ip = ip,
            )
        }
        getAudioMarkers()
    }

    override suspend fun replaceAudioPriorityEvents(
        events: List<AudioPriorityEvent>,
        adminId: String?,
        ip: String?,
    ): Outcome<List<AudioPriorityEvent>> = dbOutcome {
        if (events.map { it.prayer }.distinct().size != events.size) {
            throw DomainError.Validation("events", "Setiap shalat hanya boleh memiliki satu audio prioritas.")
        }
        val byPrayer = events.associateBy { it.prayer }
        PrayerName.entries.forEach { prayer ->
            if (!byPrayer.containsKey(prayer)) {
                throw DomainError.Validation("events", "Audio prioritas untuk ${prayer.label} wajib ada.")
            }
        }
        events.forEach { event ->
            if (event.leadMinutes !in 1..60) {
                throw DomainError.Validation("leadMinutes", "Offset harus 1–60 menit.")
            }
            val ids = normalizeAudioPlaylist(event.assetIds, event.assetId)
            if (ids.size > AudioPlaylistSlot.MAX_TRACKS) {
                throw DomainError.Validation(
                    "assetIds",
                    "Maksimal ${AudioPlaylistSlot.MAX_TRACKS} audio per shalat.",
                )
            }
            if (event.enabled && ids.isEmpty()) {
                throw DomainError.Validation(
                    "assetIds",
                    "Pilih audio prioritas untuk ${event.prayer.label}.",
                )
            }
            ids.forEach { id ->
                val asset = assetDao.getById(id)
                    ?: throw DomainError.Validation("assetIds", "Audio prioritas tidak ditemukan.")
                if (asset.kind != MediaKind.AUDIO.id) {
                    throw DomainError.Validation("assetIds", "Asset harus berupa audio.")
                }
            }
        }
        val normalized = events.map { event ->
            val ids = normalizeAudioPlaylist(event.assetIds, event.assetId)
            event.copy(assetIds = ids, assetId = ids.firstOrNull())
        }
        val now = clock.nowMillis()
        database.withTransaction {
            priorityDao.upsertAll(normalized.map { it.copy(updatedAt = now).toEntity() })
            normalized.forEach { event ->
                val slot = AudioPlaylistSlot.priority(event.prayer)
                playlistDao.deleteBySlot(slot)
                if (event.assetIds.isNotEmpty()) {
                    playlistDao.upsertAll(
                        event.assetIds.mapIndexed { index, assetId ->
                            AudioPlaylistTrackEntity(slot, assetId, index)
                        },
                    )
                }
            }
            audit.record(
                adminId = adminId,
                action = "AUDIO_PRIORITY_UPDATE",
                entityType = "audio_priority_event",
                entityId = null,
                summary = mapOf("enabled" to events.count { it.enabled }.toString()),
                ip = ip,
            )
        }
        getAudioPriorityEvents()
    }

    override suspend fun saveMediaSlide(
        slide: MediaSlide,
        adminId: String?,
        ip: String?,
    ): Outcome<MediaSlide> = dbOutcome {
        if (slide.title.trim().isEmpty()) throw DomainError.Validation("title", "Judul wajib diisi.")
        if (slide.durationSeconds !in 5..3600) {
            throw DomainError.Validation("durationSeconds", "Durasi harus 5–3600 detik.")
        }
        if (slide.activeFrom != null && slide.activeUntil != null &&
            slide.activeUntil <= slide.activeFrom
        ) {
            throw DomainError.Validation("activeUntil", "Waktu selesai harus setelah waktu mulai.")
        }
        if (slide.priority < 0) throw DomainError.Validation("priority", "Prioritas tidak boleh negatif.")

        val normalized = when (slide.sourceType) {
            MediaSourceType.URL -> {
                val url = slide.url?.trim().orEmpty()
                validateDirectUrl(url)?.let { throw it }
                slide.copy(url = url, assetId = null)
            }
            MediaSourceType.YOUTUBE -> {
                val embed = YouTubeUrlParser.parse(slide.url.orEmpty())
                    ?: throw DomainError.Validation(
                        "url",
                        "Gunakan URL YouTube watch/live/embed yang valid atau ID video.",
                    )
                slide.copy(url = embed.canonicalUrl, assetId = null)
            }
            MediaSourceType.FILE -> {
                val asset = slide.assetId?.let { assetDao.getById(it) }
                    ?: throw DomainError.Validation("assetId", "Pilih video yang diunggah.")
                if (asset.kind != MediaKind.VIDEO.id) {
                    throw DomainError.Validation("assetId", "Asset harus berupa video.")
                }
                slide.copy(url = null)
            }
        }
        val now = clock.nowMillis()
        val existing = slideDao.getById(normalized.id)
        val saved = normalized.copy(
            id = normalized.id.ifBlank { newId() },
            title = normalized.title.trim(),
            createdAt = existing?.createdAt ?: normalized.createdAt.takeIf { it > 0 } ?: now,
            updatedAt = now,
        )
        database.withTransaction {
            slideDao.upsert(saved.toEntity())
            audit.record(
                adminId = adminId,
                action = if (existing == null) "MEDIA_SLIDE_CREATE" else "MEDIA_SLIDE_UPDATE",
                entityType = "media_slide",
                entityId = saved.id,
                summary = mapOf(
                    "source" to saved.sourceType.id,
                    "presentation" to saved.presentation.id,
                ),
                ip = ip,
            )
        }
        saved
    }

    override suspend fun deleteMediaSlide(id: String, adminId: String?, ip: String?): Outcome<Unit> = dbOutcome {
        database.withTransaction {
            slideDao.getById(id) ?: throw DomainError.NotFound("Slide media tidak ditemukan")
            slideDao.delete(id)
            audit.record(
                adminId = adminId,
                action = "MEDIA_SLIDE_DELETE",
                entityType = "media_slide",
                entityId = id,
                ip = ip,
            )
        }
    }

    private fun validateDirectUrl(url: String): DomainError? {
        val uri = runCatching { URI(url) }.getOrNull()
        if (uri?.scheme?.lowercase() != "https" || uri.host.isNullOrBlank()) {
            return DomainError.Validation("url", "URL media harus HTTPS yang valid.")
        }
        val host = uri.host.lowercase()
        if (host == "youtube.com" || host.endsWith(".youtube.com") || host == "youtu.be") {
            return DomainError.Validation(
                "url",
                "Gunakan jenis sumber YouTube Embed untuk URL YouTube.",
            )
        }
        return null
    }
}

private fun defaultAudioMarkers(): List<AudioMarker> =
    AudioMarkerSlot.entries.map { AudioMarker(slot = it) }

private fun AudioEvent.withPlaylist(playlist: List<String>): AudioEvent {
    val ids = normalizeAudioPlaylist(playlist, assetId)
    return copy(assetIds = ids, assetId = ids.firstOrNull())
}

private fun AudioPriorityEvent.withPlaylist(playlist: List<String>): AudioPriorityEvent {
    val ids = normalizeAudioPlaylist(playlist, assetId)
    return copy(assetIds = ids, assetId = ids.firstOrNull())
}
