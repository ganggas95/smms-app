package com.alhikmah.smms.data.db

import com.alhikmah.smms.data.db.entity.PengajianEventEntity
import com.alhikmah.smms.domain.model.PengajianEvent

/**
 * Maps the stored row to the domain event. The banner path is derived from the directory and the
 * stored version instead of being persisted, so a restore or version bump cannot leave a stale
 * path behind.
 */
fun PengajianEventEntity.toDomain(imagePath: String?): PengajianEvent = PengajianEvent(
    id = id,
    title = title,
    date = DbFormats.parseDate(eventDate),
    startTime = DbFormats.parseTime(startTime),
    endTime = DbFormats.parseTime(endTime),
    focusMode = focusMode,
    isEnabled = isEnabled,
    imageVersion = imageVersion,
    imagePath = imagePath,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

fun PengajianEvent.toEntity(): PengajianEventEntity = PengajianEventEntity(
    id = id,
    title = title.trim(),
    eventDate = DbFormats.formatDate(date),
    startTime = DbFormats.formatTime(startTime),
    endTime = DbFormats.formatTime(endTime),
    focusMode = focusMode,
    isEnabled = isEnabled,
    imageVersion = imageVersion,
    createdAt = createdAt,
    updatedAt = updatedAt,
)
