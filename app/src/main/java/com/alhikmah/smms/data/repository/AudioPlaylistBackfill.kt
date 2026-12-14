package com.alhikmah.smms.data.repository

import com.alhikmah.smms.data.db.AppDatabase
import com.alhikmah.smms.data.db.entity.AudioPlaylistTrackEntity
import com.alhikmah.smms.domain.model.AudioPlaylistSlot
import com.alhikmah.smms.domain.model.PrayerName
import com.alhikmah.smms.domain.settings.AppSettingKeys

/**
 * Copies legacy single-asset audio settings into the playlist table. Runs after a database
 * migration and after restoring an older backup, and is safe to call repeatedly.
 */
object AudioPlaylistBackfill {
    suspend fun run(database: AppDatabase) {
        val existing = database.audioPlaylistTrackDao().getAll()
            .groupBy { it.slotKey }
            .mapValues { (_, rows) -> rows.map { it.assetId }.toSet() }
        val pending = mutableListOf<AudioPlaylistTrackEntity>()

        suspend fun add(slotKey: String, assetId: String?) {
            val id = assetId?.takeIf { it.isNotBlank() } ?: return
            if (id in existing[slotKey].orEmpty()) return
            if (database.mediaAssetDao().getById(id) == null) return
            pending += AudioPlaylistTrackEntity(
                slotKey = slotKey,
                assetId = id,
                sortOrder = pending.count { it.slotKey == slotKey },
            )
        }

        database.audioEventDao().getAll().forEach { row ->
            val prayer = PrayerName.fromId(row.prayerName) ?: return@forEach
            add(AudioPlaylistSlot.event(prayer), row.assetId)
        }
        database.audioPriorityEventDao().getAll().forEach { row ->
            val prayer = PrayerName.fromId(row.prayerName) ?: return@forEach
            add(AudioPlaylistSlot.priority(prayer), row.assetId)
        }
        add(AudioPlaylistSlot.FRIDAY_TARHIM, database.fridayDao().getConfig()?.audioAssetId)
        add(
            AudioPlaylistSlot.FRIDAY_MAIN,
            database.appSettingDao().get(AppSettingKeys.FRIDAY_MAIN_AUDIO_ASSET_ID),
        )

        if (pending.isNotEmpty()) {
            database.audioPlaylistTrackDao().upsertAll(pending)
        }
    }
}
