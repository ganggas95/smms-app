package com.alhikmah.smms.data.db

import com.alhikmah.smms.data.db.entity.AudioEventEntity
import com.alhikmah.smms.data.db.entity.AudioMarkerEntity
import com.alhikmah.smms.data.db.entity.AudioPriorityEventEntity
import com.alhikmah.smms.data.db.entity.InspirationEntity
import com.alhikmah.smms.data.db.entity.MediaAssetEntity
import com.alhikmah.smms.data.db.entity.MediaSlideEntity
import com.alhikmah.smms.domain.model.AudioEvent
import com.alhikmah.smms.domain.model.AudioMarker
import com.alhikmah.smms.domain.model.AudioMarkerSlot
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

fun InspirationEntity.toDomain(): InspirationItem = InspirationItem(
    id = id,
    category = InspirationCategory.fromId(category) ?: InspirationCategory.QUOTE,
    arabicText = arabicText,
    text = text,
    source = source,
    sortOrder = sortOrder,
    isActive = isActive,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

fun InspirationItem.toEntity(): InspirationEntity = InspirationEntity(
    id = id,
    category = category.id,
    arabicText = arabicText,
    text = text,
    source = source,
    sortOrder = sortOrder,
    isActive = isActive,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

fun MediaAssetEntity.toDomain(): MediaAsset = MediaAsset(
    id = id,
    kind = MediaKind.fromId(kind) ?: MediaKind.AUDIO,
    category = MediaCategory.fromId(category),
    title = title,
    sourceType = MediaSourceType.fromId(sourceType) ?: MediaSourceType.FILE,
    url = url,
    filePath = filePath,
    mimeType = mimeType,
    sizeBytes = sizeBytes,
    durationMs = durationMs,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

fun MediaAsset.toEntity(): MediaAssetEntity = MediaAssetEntity(
    id = id,
    kind = kind.id,
    category = category?.id,
    title = title,
    sourceType = sourceType.id,
    url = url,
    filePath = filePath,
    mimeType = mimeType,
    sizeBytes = sizeBytes,
    durationMs = durationMs,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

fun AudioEventEntity.toDomain(): AudioEvent = AudioEvent(
    prayer = PrayerName.fromId(prayerName) ?: PrayerName.SUBUH,
    assetId = assetId,
    leadMinutes = leadMinutes,
    loop = loop,
    enabled = enabled,
    updatedAt = updatedAt,
)

fun AudioEvent.toEntity(): AudioEventEntity = AudioEventEntity(
    prayerName = prayer.id,
    assetId = assetIds.firstOrNull() ?: assetId,
    leadMinutes = leadMinutes,
    loop = loop,
    enabled = enabled,
    updatedAt = updatedAt,
)

fun AudioPriorityEventEntity.toDomain(): AudioPriorityEvent = AudioPriorityEvent(
    prayer = PrayerName.fromId(prayerName) ?: PrayerName.SUBUH,
    assetId = assetId,
    leadMinutes = leadMinutes,
    loop = loop,
    enabled = enabled,
    updatedAt = updatedAt,
)

fun AudioPriorityEvent.toEntity(): AudioPriorityEventEntity = AudioPriorityEventEntity(
    prayerName = prayer.id,
    assetId = assetIds.firstOrNull() ?: assetId,
    leadMinutes = leadMinutes,
    loop = loop,
    enabled = enabled,
    updatedAt = updatedAt,
)

fun MediaSlideEntity.toDomain(): MediaSlide = MediaSlide(
    id = id,
    title = title,
    sourceType = MediaSourceType.fromId(sourceType) ?: MediaSourceType.URL,
    url = url,
    assetId = assetId,
    presentation = MediaPresentation.fromId(presentation) ?: MediaPresentation.ROTATION,
    durationSeconds = durationSeconds,
    activeFrom = activeFrom,
    activeUntil = activeUntil,
    priority = priority,
    enabled = enabled,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

fun MediaSlide.toEntity(): MediaSlideEntity = MediaSlideEntity(
    id = id,
    title = title,
    sourceType = sourceType.id,
    url = url,
    assetId = assetId,
    presentation = presentation.id,
    durationSeconds = durationSeconds,
    activeFrom = activeFrom,
    activeUntil = activeUntil,
    priority = priority,
    enabled = enabled,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

fun AudioMarkerEntity.toDomain(): AudioMarker = AudioMarker(
    slot = AudioMarkerSlot.fromId(markerSlot) ?: AudioMarkerSlot.AZAN_SUBUH,
    assetId = assetId,
    enabled = enabled,
    updatedAt = updatedAt,
)

fun AudioMarker.toEntity(): AudioMarkerEntity = AudioMarkerEntity(
    markerSlot = slot.id,
    assetId = assetId,
    enabled = enabled,
    updatedAt = updatedAt,
)
