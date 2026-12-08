package com.alhikmah.smms.data.db

import com.alhikmah.smms.data.db.entity.RamadhanConfigEntity
import com.alhikmah.smms.data.db.entity.RamadhanOfficerEntity
import com.alhikmah.smms.domain.model.RamadhanConfig
import com.alhikmah.smms.domain.model.RamadhanOfficerAssignment
import com.alhikmah.smms.domain.model.RamadhanRole

fun RamadhanConfigEntity.toDomain(): RamadhanConfig = RamadhanConfig(
    enabled = enabled,
    firstNightDate = firstNightDate?.let(DbFormats::parseDate),
    nights = nights,
    imsakOffsetMinutes = imsakOffsetMinutes,
    imsak20AssetId = imsak20AssetId,
    imsak10AssetId = imsak10AssetId,
    imsak5AssetId = imsak5AssetId,
    imsakNowAssetId = imsakNowAssetId,
    updatedAt = updatedAt,
)

fun RamadhanConfig.toEntity(): RamadhanConfigEntity = RamadhanConfigEntity(
    id = RamadhanConfig.DEFAULT_ID,
    enabled = enabled,
    firstNightDate = firstNightDate?.let(DbFormats::formatDate),
    nights = effectiveNights,
    imsakOffsetMinutes = imsakOffsetMinutes,
    imsak20AssetId = imsak20AssetId,
    imsak10AssetId = imsak10AssetId,
    imsak5AssetId = imsak5AssetId,
    imsakNowAssetId = imsakNowAssetId,
    updatedAt = updatedAt,
)

fun RamadhanOfficerEntity.toDomain(): RamadhanOfficerAssignment = RamadhanOfficerAssignment(
    id = id,
    date = DbFormats.parseDate(nightDate),
    role = RamadhanRole.fromIdOrThrow(role),
    officerId = officerId,
)

fun RamadhanOfficerAssignment.toEntity(): RamadhanOfficerEntity = RamadhanOfficerEntity(
    id = id,
    nightDate = DbFormats.formatDate(date),
    role = role.id,
    officerId = officerId,
)
