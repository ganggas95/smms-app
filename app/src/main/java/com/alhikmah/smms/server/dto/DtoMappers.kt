package com.alhikmah.smms.server.dto

import com.alhikmah.smms.domain.model.AdminAccount
import com.alhikmah.smms.domain.model.Announcement
import com.alhikmah.smms.domain.model.AudioEvent
import com.alhikmah.smms.domain.model.AudioMarker
import com.alhikmah.smms.domain.model.AudioMarkerSlot
import com.alhikmah.smms.domain.model.AudioPriorityEvent
import com.alhikmah.smms.domain.model.AuxiliaryTime
import com.alhikmah.smms.domain.model.AuxiliaryTimeName
import com.alhikmah.smms.domain.model.InspirationItem
import com.alhikmah.smms.domain.model.MediaAsset
import com.alhikmah.smms.domain.model.MediaSlide
import com.alhikmah.smms.domain.model.AuditEntry
import com.alhikmah.smms.domain.backup.BackupInfo
import com.alhikmah.smms.domain.backup.RestoreResult
import com.alhikmah.smms.domain.display.CountdownCopy
import com.alhikmah.smms.domain.display.CountdownWordingConfig
import com.alhikmah.smms.domain.model.DisplayBackground
import com.alhikmah.smms.domain.model.DisplayConfig
import com.alhikmah.smms.domain.model.DisplayResolution
import com.alhikmah.smms.domain.model.FridayAssignment
import com.alhikmah.smms.domain.model.FocusBackground
import com.alhikmah.smms.domain.model.FridayConfig
import com.alhikmah.smms.domain.model.FridayRole
import com.alhikmah.smms.domain.model.FridayService
import com.alhikmah.smms.domain.model.IqamahOverride
import com.alhikmah.smms.domain.model.LowPowerConfig
import com.alhikmah.smms.domain.model.IqamahRule
import com.alhikmah.smms.domain.model.MosqueProfile
import com.alhikmah.smms.domain.model.Officer
import com.alhikmah.smms.domain.model.OfficerAssignment
import com.alhikmah.smms.domain.model.OfficerCategory
import com.alhikmah.smms.domain.model.PengajianEvent
import com.alhikmah.smms.domain.model.PrayerName
import com.alhikmah.smms.domain.model.PrayerSchedule
import com.alhikmah.smms.domain.model.PrayerSource
import com.alhikmah.smms.domain.model.RamadhanConfig
import com.alhikmah.smms.domain.model.RamadhanOfficerAssignment
import com.alhikmah.smms.domain.model.RamadhanRole
import com.alhikmah.smms.domain.model.SlideType
import java.time.LocalDate
import java.time.LocalTime

object DtoParsing {
    fun date(value: String): LocalDate? = runCatching { LocalDate.parse(value) }.getOrNull()

    fun time(value: String): LocalTime? = runCatching { LocalTime.parse(value) }.getOrNull()

    fun prayer(value: String): PrayerName? = PrayerName.fromId(value)

    fun officerCategory(value: String): OfficerCategory? = OfficerCategory.fromId(value)

    fun slide(value: String): SlideType? = SlideType.fromId(value)

    fun fridayRole(value: String): FridayRole? =
        FridayRole.entries.firstOrNull { it.id.equals(value, ignoreCase = true) }

    fun ramadhanRole(value: String): RamadhanRole? = RamadhanRole.fromId(value)
}

fun AdminAccount.toDto(): AdminDto = AdminDto(
    id = id,
    username = username,
    isActive = isActive,
    lastLoginAt = lastLoginAt,
)

fun MosqueProfile.toDto(): MosqueDto = MosqueDto(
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

fun MosqueUpdateRequest.toDomain(existing: MosqueProfile?): MosqueProfile = MosqueProfile(
    id = existing?.id ?: "default",
    name = name,
    address = address,
    village = village,
    district = district,
    regency = regency,
    province = province,
    latitude = latitude,
    longitude = longitude,
    timezone = timezone,
    // Logo files are uploaded through /mosque/logo. Keep the stored file when the profile form
    // is saved without a logo field.
    logoPath = existing?.logoPath,
    contact = contact,
    hijriOffsetDays = hijriOffsetDays,
    createdAt = existing?.createdAt ?: 0L,
    updatedAt = existing?.updatedAt ?: 0L,
)

fun PrayerSchedule.toDto(): PrayerDto = PrayerDto(
    id = id,
    date = date.toString(),
    prayer = prayer.id,
    time = time.format(java.time.format.DateTimeFormatter.ofPattern("HH:mm")),
    source = source.id,
    isApproved = isApproved,
    updatedAt = updatedAt,
)

fun PrayerUpsertRequest.toDomain(id: String): PrayerSchedule {
    val parsedDate = DtoParsing.date(date)
        ?: throw IllegalArgumentException("Tanggal tidak valid")
    val parsedTime = DtoParsing.time(time)
        ?: throw IllegalArgumentException("Waktu tidak valid")
    val parsedPrayer = DtoParsing.prayer(prayer)
        ?: throw IllegalArgumentException("Nama shalat tidak valid")
    return PrayerSchedule(
        id = id,
        date = parsedDate,
        prayer = parsedPrayer,
        time = parsedTime,
        source = source?.let { PrayerSource.fromId(it) } ?: PrayerSource.MANUAL,
        isApproved = isApproved ?: true,
    )
}

fun IqamahRule.toDto(): IqamahRuleDto = IqamahRuleDto(
    prayer = prayer.id,
    intervalMinutes = intervalMinutes,
)

fun IqamahOverride.toDto(): IqamahOverrideDto = IqamahOverrideDto(
    id = id,
    date = date.toString(),
    prayer = prayer.id,
    intervalMinutes = intervalMinutes,
    note = note,
)

fun Officer.toDto(): OfficerDto = OfficerDto(
    id = id,
    name = name,
    category = category.id,
    phone = phone,
    notes = notes,
    isActive = isActive,
)

fun OfficerRequest.toDomain(
    id: String,
    existing: Officer?,
): Officer = Officer(
    id = id,
    name = name.trim(),
    category = DtoParsing.officerCategory(category)
        ?: throw IllegalArgumentException("Kategori petugas tidak valid"),
    phone = phone,
    notes = notes,
    isActive = existing?.isActive ?: isActive,
    archivedAt = existing?.archivedAt,
    createdAt = existing?.createdAt ?: 0L,
    updatedAt = existing?.updatedAt ?: 0L,
)

fun OfficerAssignment.toDto(): AssignmentDto = AssignmentDto(
    id = id,
    date = date.toString(),
    prayer = prayer.id,
    imamId = imamId,
    muazinId = muazinId,
    notes = notes,
)

fun AssignmentRequest.toDomain(): OfficerAssignment = OfficerAssignment(
    id = "",
    date = DtoParsing.date(date) ?: throw IllegalArgumentException("Tanggal tidak valid"),
    prayer = DtoParsing.prayer(prayer) ?: throw IllegalArgumentException("Nama shalat tidak valid"),
    imamId = imamId,
    muazinId = muazinId,
    notes = notes,
)

fun FridayService.toDto(assignments: List<FridayAssignment>): FridayServiceDto = FridayServiceDto(
    id = id,
    date = date.toString(),
    khutbahTopic = khutbahTopic,
    notes = notes,
    assignments = assignments.map { FridayAssignmentDto(it.role.id, it.officerId) },
)

fun FridayRequest.toDomain(id: String): FridayService = FridayService(
    id = id,
    date = DtoParsing.date(date) ?: throw IllegalArgumentException("Tanggal tidak valid"),
    khutbahTopic = khutbahTopic,
    notes = notes,
)

fun FridayRequest.toAssignmentMap(): Map<FridayRole, String?> =
    assignments.entries.associate { (role, officerId) ->
        val parsed = DtoParsing.fridayRole(role)
            ?: throw IllegalArgumentException("Peran Jumat tidak valid: $role")
        parsed to officerId
    }

fun Announcement.toDto(): AnnouncementDto = AnnouncementDto(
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

fun AnnouncementRequest.toDomain(id: String): Announcement = Announcement(
    id = id,
    title = title.trim(),
    content = content.trim(),
    priority = priority,
    startAt = startAt,
    endAt = endAt,
    isActive = isActive,
)

fun DisplayConfig.toDto(): DisplayConfigDto = DisplayConfigDto(
    slide = slide.id,
    durationSeconds = durationSeconds,
    enabled = enabled,
    order = order,
)

fun DisplayConfigDto.toDomain(): DisplayConfig = DisplayConfig(
    slide = DtoParsing.slide(slide) ?: throw IllegalArgumentException("Jenis slide tidak valid"),
    durationSeconds = durationSeconds,
    enabled = enabled,
    order = order,
)

fun AuditEntry.toDto(): AuditDto = AuditDto(
    id = id,
    adminId = adminId,
    action = action,
    entityType = entityType,
    entityId = entityId,
    changeSummary = changeSummary,
    ip = ip,
    createdAt = createdAt,
)

fun DisplayBackground.toDto(): DisplayBackgroundDto = DisplayBackgroundDto(
    mode = mode.id,
    color = colorHex,
    dimPercent = dimPercent,
    imageVersion = imageVersion,
    imageUrl = imageVersion?.let { "/api/v1/display/background/image?v=$it" },
)

fun FocusBackground.toDto(): FocusBackgroundDto = FocusBackgroundDto(
    opacityPercent = opacityPercent,
    panelOpacityPercent = panelOpacityPercent,
    imageVersion = imageVersion,
    imageUrl = imageVersion?.let { "/api/v1/display/focus-background/image?v=$it" },
)

fun CountdownCopy.toDto(): CountdownCopyDto = CountdownCopyDto(
    title = title,
    body = body,
    source = source,
    silentIcons = silentIcons,
)

fun CountdownCopyDto.toDomain(): CountdownCopy = CountdownCopy(
    title = title,
    body = body,
    source = source,
    silentIcons = silentIcons,
)

fun CountdownWordingConfig.toDto(): CountdownWordingDto = CountdownWordingDto(
    preAzan = preAzan.toDto(),
    azan = azan.toDto(),
    preIqamah = preIqamah.toDto(),
    iqamah = iqamah.toDto(),
    recovery = recovery.toDto(),
    fridayKhutbah = fridayKhutbah.toDto(),
    fridayShalat = fridayShalat.toDto(),
)

fun CountdownWordingDto.toDomain(): CountdownWordingConfig = CountdownWordingConfig(
    preAzan = preAzan.toDomain(),
    azan = azan.toDomain(),
    preIqamah = preIqamah.toDomain(),
    iqamah = iqamah.toDomain(),
    recovery = recovery.toDomain(),
    fridayKhutbah = fridayKhutbah.toDomain(),
    fridayShalat = fridayShalat.toDomain(),
)

fun BackupInfo.toDto(): BackupInfoDto = BackupInfoDto(
    name = name,
    sizeBytes = sizeBytes,
    createdAt = createdAt,
    encrypted = encrypted,
    schemaVersion = schemaVersion,
)

fun RestoreResult.toDto(): RestoreResultDto = RestoreResultDto(
    tablesRestored = tablesRestored,
    safetyBackup = safetyBackup,
    filesRestored = filesRestored,
)

fun InspirationItem.toDto(): InspirationDto = InspirationDto(
    id = id,
    category = category.id,
    arabicText = arabicText,
    text = text,
    source = source,
    sortOrder = sortOrder,
    isActive = isActive,
    createdAt = createdAt,
    updatedAt = updatedAt,
    fridayOnly = fridayOnly,
    ramadhanOnly = ramadhanOnly,
)

fun AudioMarker.toDto(): AudioMarkerDto = AudioMarkerDto(
    slot = slot.id,
    assetId = assetId,
    enabled = enabled,
)

fun AudioMarkerDto.toDomain(): AudioMarker = AudioMarker(
    slot = AudioMarkerSlot.fromId(slot)
        ?: throw IllegalArgumentException("Slot penanda audio tidak dikenal: $slot"),
    assetId = assetId,
    enabled = enabled,
)

fun AuxiliaryTime.toDto(): AuxiliaryTimeDto = AuxiliaryTimeDto(
    id = id,
    date = date.toString(),
    timeName = name.id,
    time = time.format(java.time.format.DateTimeFormatter.ofPattern("HH:mm")),
    source = source.id,
    updatedAt = updatedAt,
)

fun AuxiliaryTimeRequest.toDomain(id: String): AuxiliaryTime {
    val parsedDate = DtoParsing.date(date)
        ?: throw IllegalArgumentException("Tanggal tidak valid")
    val parsedName = AuxiliaryTimeName.fromId(timeName)
        ?: throw IllegalArgumentException("Nama waktu tidak valid")
    val parsedTime = DtoParsing.time(time)
        ?: throw IllegalArgumentException("Waktu tidak valid")
    return AuxiliaryTime(
        id = id,
        date = parsedDate,
        name = parsedName,
        time = parsedTime,
        source = source?.let { PrayerSource.fromId(it) } ?: PrayerSource.MANUAL,
    )
}

fun FridayConfig.toDto(): FridayConfigDto = FridayConfigDto(
    enabled = enabled,
    audioEnabled = audioEnabled,
    audioAssetId = audioAssetId,
    audioLeadMinutes = audioLeadMinutes,
    audioLoop = audioLoop,
    mainAudioEnabled = mainAudioEnabled,
    mainAudioAssetId = mainAudioAssetId,
    mainAudioLeadMinutes = mainAudioLeadMinutes,
    mainAudioLoop = mainAudioLoop,
    preAzanSeconds = preAzanSeconds,
    azanMinutes = azanMinutes,
    khutbahMinutes = khutbahMinutes,
    shalatMinutes = shalatMinutes,
    audioAssetIds = audioAssetIds.ifEmpty { listOfNotNull(audioAssetId) },
    mainAudioAssetIds = mainAudioAssetIds.ifEmpty { listOfNotNull(mainAudioAssetId) },
)

fun FridayConfigDto.toDomain(): FridayConfig {
    val audioIds = audioAssetIds.ifEmpty { listOfNotNull(audioAssetId) }
    val mainIds = mainAudioAssetIds.ifEmpty { listOfNotNull(mainAudioAssetId) }
    return FridayConfig(
        enabled = enabled,
        audioEnabled = audioEnabled,
        audioAssetId = audioIds.firstOrNull(),
        audioLeadMinutes = audioLeadMinutes,
        audioLoop = audioLoop,
        mainAudioEnabled = mainAudioEnabled,
        mainAudioAssetId = mainIds.firstOrNull(),
        mainAudioLeadMinutes = mainAudioLeadMinutes,
        mainAudioLoop = mainAudioLoop,
        preAzanSeconds = preAzanSeconds,
        azanMinutes = azanMinutes,
        khutbahMinutes = khutbahMinutes,
        shalatMinutes = shalatMinutes,
        audioAssetIds = audioIds,
        mainAudioAssetIds = mainIds,
    )
}

fun MediaAsset.toDto(): MediaAssetDto = MediaAssetDto(
    id = id,
    kind = kind.id,
    category = category?.id,
    title = title,
    sourceType = sourceType.id,
    url = url,
    mimeType = mimeType,
    sizeBytes = sizeBytes,
    durationMs = durationMs,
    createdAt = createdAt,
)

fun AudioPriorityEvent.toDto(): AudioPriorityEventDto = AudioPriorityEventDto(
    prayer = prayer.id,
    assetId = assetId,
    leadMinutes = leadMinutes,
    loop = loop,
    enabled = enabled,
    assetIds = assetIds.ifEmpty { listOfNotNull(assetId) },
)

fun AudioEvent.toDto(): AudioEventDto = AudioEventDto(
    prayer = prayer.id,
    assetId = assetId,
    leadMinutes = leadMinutes,
    loop = loop,
    enabled = enabled,
    assetIds = assetIds.ifEmpty { listOfNotNull(assetId) },
)

fun MediaSlide.toDto(): MediaSlideDto = MediaSlideDto(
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

fun LowPowerConfig.toDto(): LowPowerConfigDto = LowPowerConfigDto(
    enabled = enabled,
    startTime = start.format(java.time.format.DateTimeFormatter.ofPattern("HH:mm")),
    durationMinutes = durationMinutes,
    dimPercent = dimPercent,
)

fun LowPowerConfigDto.toDomain(): LowPowerConfig {
    val parsedStart = DtoParsing.time(startTime)
        ?: throw IllegalArgumentException("Waktu mulai harus HH:mm")
    return LowPowerConfig(
        enabled = enabled,
        start = parsedStart,
        durationMinutes = durationMinutes,
        dimPercent = dimPercent,
    )
}

fun RamadhanConfig.toDto(): RamadhanConfigDto = RamadhanConfigDto(
    enabled = enabled,
    firstNightDate = firstNightDate?.toString(),
    nights = effectiveNights,
    imsakOffsetMinutes = imsakOffsetMinutes,
    imsak20AssetId = imsak20AssetId,
    imsak10AssetId = imsak10AssetId,
    imsak5AssetId = imsak5AssetId,
    imsakNowAssetId = imsakNowAssetId,
    updatedAt = updatedAt,
)

fun RamadhanConfigDto.toDomain(): RamadhanConfig {
    val parsedFirstNight = firstNightDate?.trim()?.takeIf { it.isNotEmpty() }?.let {
        DtoParsing.date(it) ?: throw IllegalArgumentException("Tanggal malam pertama tidak valid")
    }
    return RamadhanConfig(
        enabled = enabled,
        firstNightDate = parsedFirstNight,
        nights = nights,
        imsakOffsetMinutes = imsakOffsetMinutes,
        imsak20AssetId = imsak20AssetId,
        imsak10AssetId = imsak10AssetId,
        imsak5AssetId = imsak5AssetId,
        imsakNowAssetId = imsakNowAssetId,
    )
}

fun RamadhanOfficerAssignment.toDto(): RamadhanOfficerDto = RamadhanOfficerDto(
    id = id,
    date = date.toString(),
    role = role.id,
    officerId = officerId,
)

fun RamadhanOfficerRequest.toPair(): Pair<Pair<LocalDate, RamadhanRole>, String> {
    val parsedDate = DtoParsing.date(date)
        ?: throw IllegalArgumentException("Tanggal petugas tidak valid")
    val parsedRole = DtoParsing.ramadhanRole(role)
        ?: throw IllegalArgumentException("Peran petugas Ramadhan tidak valid")
    if (officerId.isBlank()) {
        throw IllegalArgumentException("Petugas wajib dipilih")
    }
    return (parsedDate to parsedRole) to officerId
}

fun PengajianEvent.toDto(): PengajianEventDto = PengajianEventDto(
    id = id,
    title = title,
    date = date.toString(),
    startTime = startTime.format(java.time.format.DateTimeFormatter.ofPattern("HH:mm")),
    endTime = endTime.format(java.time.format.DateTimeFormatter.ofPattern("HH:mm")),
    focusMode = focusMode,
    isEnabled = isEnabled,
    hasImage = hasImage,
    imageVersion = imageVersion,
    imageUrl = if (hasImage) "/api/v1/pengajian/$id/image?v=$imageVersion" else null,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

fun PengajianRequest.toDomain(id: String): PengajianEvent {
    val parsedDate = date.trim().takeIf { it.isNotEmpty() }?.let {
        DtoParsing.date(it) ?: throw IllegalArgumentException("Tanggal pengajian tidak valid")
    } ?: throw IllegalArgumentException("Tanggal pengajian wajib diisi")
    val parsedStart = DtoParsing.time(startTime.trim())
        ?: throw IllegalArgumentException("Jam mulai pengajian tidak valid")
    val parsedEnd = DtoParsing.time(endTime.trim())
        ?: throw IllegalArgumentException("Jam selesai pengajian tidak valid")
    return PengajianEvent(
        id = id,
        title = title,
        date = parsedDate,
        startTime = parsedStart,
        endTime = parsedEnd,
        focusMode = focusMode,
        isEnabled = isEnabled,
    )
}

fun DisplayResolution.toDto(): DisplayResolutionDto = DisplayResolutionDto(
    width = width,
    height = height,
    detected = detected,
    detectedAt = detectedAtMillis,
    message = if (detected) {
        "TV masjid 16:9 dengan resolusi $label. Banner boleh resolusi apa pun asalkan " +
            "rasionya 16:9 (mis. 1280×720, 1920×1080, 3840×2160); gambar yang lebih besar " +
            "daripada layar dikecilkan otomatis."
    } else {
        "Resolusi TV belum dilaporkan (tidak menghalangi unggah). Banner dinilai dari rasio " +
            "16:9."
    },
)
