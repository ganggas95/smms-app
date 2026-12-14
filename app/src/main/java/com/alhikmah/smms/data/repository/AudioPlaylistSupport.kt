package com.alhikmah.smms.data.repository

import com.alhikmah.smms.data.db.entity.AudioPlaylistTrackEntity

internal fun normalizeAudioPlaylist(
    assetIds: List<String>,
    legacyAssetId: String?,
): List<String> = (assetIds.ifEmpty { listOfNotNull(legacyAssetId) })
    .map { it.trim() }
    .filter { it.isNotEmpty() }
    .distinct()

internal fun audioPlaylistEntities(
    slotKey: String,
    assetIds: List<String>,
): List<AudioPlaylistTrackEntity> = assetIds.mapIndexed { index, assetId ->
    AudioPlaylistTrackEntity(slotKey = slotKey, assetId = assetId, sortOrder = index)
}
