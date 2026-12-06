package com.alhikmah.smms.data.db

import com.alhikmah.smms.data.db.entity.AdminEntity
import com.alhikmah.smms.data.db.entity.AdminSessionEntity
import com.alhikmah.smms.data.db.entity.AnnouncementEntity
import com.alhikmah.smms.data.db.entity.AuditLogEntity
import com.alhikmah.smms.data.db.entity.AuxiliaryTimeEntity
import com.alhikmah.smms.data.db.entity.DisplayConfigEntity
import com.alhikmah.smms.data.db.entity.FridayAssignmentEntity
import com.alhikmah.smms.data.db.entity.FridayConfigEntity
import com.alhikmah.smms.data.db.entity.FridayServiceEntity
import com.alhikmah.smms.data.db.entity.IqamahOverrideEntity
import com.alhikmah.smms.data.db.entity.IqamahRuleEntity
import com.alhikmah.smms.data.db.entity.MosqueEntity
import com.alhikmah.smms.data.db.entity.OfficerAssignmentEntity
import com.alhikmah.smms.data.db.entity.OfficerEntity
import com.alhikmah.smms.data.db.entity.PrayerScheduleEntity
import com.alhikmah.smms.domain.model.AdminAccount
import com.alhikmah.smms.domain.model.AdminSession
import com.alhikmah.smms.domain.model.Announcement
import com.alhikmah.smms.domain.model.AuditEntry
import com.alhikmah.smms.domain.model.AuxiliaryTime
import com.alhikmah.smms.domain.model.AuxiliaryTimeName
import com.alhikmah.smms.domain.model.DisplayConfig
import com.alhikmah.smms.domain.model.FridayAssignment
import com.alhikmah.smms.domain.model.FridayConfig
import com.alhikmah.smms.domain.model.FridayRole
import com.alhikmah.smms.domain.model.FridayService
import com.alhikmah.smms.domain.model.IqamahOverride
import com.alhikmah.smms.domain.model.IqamahRule
import com.alhikmah.smms.domain.model.MosqueProfile
import com.alhikmah.smms.domain.model.Officer
import com.alhikmah.smms.domain.model.OfficerAssignment
import com.alhikmah.smms.domain.model.OfficerCategory
import com.alhikmah.smms.domain.model.PrayerName
import com.alhikmah.smms.domain.model.PrayerSchedule
import com.alhikmah.smms.domain.model.PrayerSource
import com.alhikmah.smms.domain.model.SlideType

fun MosqueEntity.toDomain(): MosqueProfile = MosqueProfile(
    id = id,
    name = name,
    address = address,
    village = village,
    district = district,
    regency = regency,
    province = province,
    latitude = latitude,
    longitude = longitude,
    timezone = timezone,
    logoPath = logoPath,
    contact = contact,
    hijriOffsetDays = hijriOffsetDays,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

fun MosqueProfile.toEntity(): MosqueEntity = MosqueEntity(
    id = id,
    name = name.trim(),
    address = address,
    village = village,
    district = district,
    regency = regency,
    province = province,
    latitude = latitude,
    longitude = longitude,
    timezone = timezone,
    logoPath = logoPath,
    contact = contact,
    hijriOffsetDays = hijriOffsetDays,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

fun PrayerScheduleEntity.toDomain(): PrayerSchedule = PrayerSchedule(
    id = id,
    date = DbFormats.parseDate(prayerDate),
    prayer = PrayerName.fromIdOrThrow(prayerName),
    time = DbFormats.parseTime(prayerTime),
    source = PrayerSource.fromId(source),
    isApproved = isApproved,
    createdAt = createdAt,
    updatedAt = updatedAt,
    updatedBy = updatedBy,
)

fun PrayerSchedule.toEntity(): PrayerScheduleEntity = PrayerScheduleEntity(
    id = id,
    prayerDate = DbFormats.formatDate(date),
    prayerName = prayer.id,
    prayerTime = DbFormats.formatTime(time),
    source = source.id,
    isApproved = isApproved,
    createdAt = createdAt,
    updatedAt = updatedAt,
    updatedBy = updatedBy,
)

fun OfficerEntity.toDomain(): Officer = Officer(
    id = id,
    name = name,
    category = OfficerCategory.fromIdOrThrow(category),
    phone = phone,
    notes = notes,
    isActive = isActive,
    archivedAt = archivedAt,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

fun Officer.toEntity(): OfficerEntity = OfficerEntity(
    id = id,
    name = name.trim(),
    category = category.id,
    phone = phone,
    notes = notes,
    isActive = isActive,
    archivedAt = archivedAt,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

fun OfficerAssignmentEntity.toDomain(): OfficerAssignment = OfficerAssignment(
    id = id,
    date = DbFormats.parseDate(assignmentDate),
    prayer = PrayerName.fromIdOrThrow(prayerName),
    imamId = imamId,
    muazinId = muazinId,
    notes = notes,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

fun OfficerAssignment.toEntity(): OfficerAssignmentEntity = OfficerAssignmentEntity(
    id = id,
    assignmentDate = DbFormats.formatDate(date),
    prayerName = prayer.id,
    imamId = imamId,
    muazinId = muazinId,
    notes = notes,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

fun IqamahRuleEntity.toDomain(): IqamahRule = IqamahRule(
    prayer = PrayerName.fromIdOrThrow(prayerName),
    intervalMinutes = intervalMinutes,
    updatedAt = updatedAt,
)

fun IqamahRule.toEntity(): IqamahRuleEntity = IqamahRuleEntity(
    prayerName = prayer.id,
    intervalMinutes = intervalMinutes,
    updatedAt = updatedAt,
)

fun IqamahOverrideEntity.toDomain(): IqamahOverride = IqamahOverride(
    id = id,
    date = DbFormats.parseDate(prayerDate),
    prayer = PrayerName.fromIdOrThrow(prayerName),
    intervalMinutes = intervalMinutes,
    note = note,
    updatedAt = updatedAt,
)

fun IqamahOverride.toEntity(): IqamahOverrideEntity = IqamahOverrideEntity(
    id = id,
    prayerDate = DbFormats.formatDate(date),
    prayerName = prayer.id,
    intervalMinutes = intervalMinutes,
    note = note,
    updatedAt = updatedAt,
)

fun FridayServiceEntity.toDomain(): FridayService = FridayService(
    id = id,
    date = DbFormats.parseDate(serviceDate),
    khutbahTopic = khutbahTopic,
    notes = notes,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

fun FridayService.toEntity(): FridayServiceEntity = FridayServiceEntity(
    id = id,
    serviceDate = DbFormats.formatDate(date),
    khutbahTopic = khutbahTopic,
    notes = notes,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

fun FridayAssignmentEntity.toDomain(): FridayAssignment = FridayAssignment(
    id = id,
    serviceId = fridayServiceId,
    officerId = officerId,
    role = FridayRole.fromIdOrThrow(role),
)

fun FridayAssignment.toEntity(): FridayAssignmentEntity = FridayAssignmentEntity(
    id = id,
    fridayServiceId = serviceId,
    officerId = officerId,
    role = role.id,
)

fun AnnouncementEntity.toDomain(): Announcement = Announcement(
    id = id,
    title = title,
    content = content,
    priority = priority,
    startAt = startAt,
    endAt = endAt,
    isActive = isActive,
    archivedAt = archivedAt,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

fun Announcement.toEntity(): AnnouncementEntity = AnnouncementEntity(
    id = id,
    title = title.trim(),
    content = content.trim(),
    priority = priority,
    startAt = startAt,
    endAt = endAt,
    isActive = isActive,
    archivedAt = archivedAt,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

fun DisplayConfigEntity.toDomainOrNull(): DisplayConfig? {
    val slide = SlideType.fromId(slideType) ?: return null
    return DisplayConfig(
        slide = slide,
        durationSeconds = durationSeconds,
        enabled = isEnabled,
        order = displayOrder,
        updatedAt = updatedAt,
    )
}

fun DisplayConfig.toEntity(): DisplayConfigEntity = DisplayConfigEntity(
    slideType = slide.id,
    durationSeconds = durationSeconds,
    isEnabled = enabled,
    displayOrder = order,
    updatedAt = updatedAt,
)

fun AuditLogEntity.toDomain(): AuditEntry = AuditEntry(
    id = id,
    adminId = adminId,
    action = action,
    entityType = entityType,
    entityId = entityId,
    changeSummary = changeSummary,
    ip = ip,
    createdAt = createdAt,
)

fun AdminEntity.toDomain(): AdminAccount = AdminAccount(
    id = id,
    username = username,
    passwordHash = passwordHash,
    isActive = isActive,
    createdAt = createdAt,
    updatedAt = updatedAt,
    lastLoginAt = lastLoginAt,
)

fun AdminAccount.toEntity(): AdminEntity = AdminEntity(
    id = id,
    username = username,
    passwordHash = passwordHash,
    isActive = isActive,
    createdAt = createdAt,
    updatedAt = updatedAt,
    lastLoginAt = lastLoginAt,
)

fun AdminSessionEntity.toDomain(): AdminSession = AdminSession(
    tokenHash = tokenHash,
    adminId = adminId,
    createdAt = createdAt,
    expiresAt = expiresAt,
    lastSeenAt = lastSeenAt,
    ip = ip,
    userAgent = userAgent,
)

fun AdminSession.toEntity(): AdminSessionEntity = AdminSessionEntity(
    tokenHash = tokenHash,
    adminId = adminId,
    createdAt = createdAt,
    expiresAt = expiresAt,
    lastSeenAt = lastSeenAt,
    ip = ip,
    userAgent = userAgent,
)

fun AuxiliaryTimeEntity.toDomain(): AuxiliaryTime = AuxiliaryTime(
    id = id,
    date = DbFormats.parseDate(prayerDate),
    name = AuxiliaryTimeName.fromId(timeName) ?: AuxiliaryTimeName.IMSAK,
    time = DbFormats.parseTime(prayerTime),
    source = PrayerSource.fromId(source),
    createdAt = createdAt,
    updatedAt = updatedAt,
    updatedBy = updatedBy,
)

fun AuxiliaryTime.toEntity(): AuxiliaryTimeEntity = AuxiliaryTimeEntity(
    id = id,
    prayerDate = DbFormats.formatDate(date),
    timeName = name.id,
    prayerTime = DbFormats.formatTime(time),
    source = source.id,
    createdAt = createdAt,
    updatedAt = updatedAt,
    updatedBy = updatedBy,
)

fun FridayConfigEntity.toDomain(): FridayConfig = FridayConfig(
    enabled = enabled,
    audioEnabled = audioEnabled,
    audioAssetId = audioAssetId,
    audioLeadMinutes = audioLeadMinutes,
    audioLoop = audioLoop,
    khutbahMinutes = khutbahMinutes,
    shalatMinutes = shalatMinutes,
    updatedAt = updatedAt,
)

fun FridayConfig.toEntity(): FridayConfigEntity = FridayConfigEntity(
    id = FridayConfig.DEFAULT_ID,
    enabled = enabled,
    audioEnabled = audioEnabled,
    audioAssetId = audioAssetId,
    audioLeadMinutes = audioLeadMinutes,
    audioLoop = audioLoop,
    khutbahMinutes = khutbahMinutes,
    shalatMinutes = shalatMinutes,
    updatedAt = updatedAt,
)
