package com.alhikmah.smms.server.routes

import com.alhikmah.smms.domain.DomainError
import com.alhikmah.smms.domain.Outcome
import com.alhikmah.smms.domain.display.CountdownCopy
import com.alhikmah.smms.domain.display.CountdownWordingConfig
import com.alhikmah.smms.domain.display.CountdownWordingLimits
import com.alhikmah.smms.domain.display.PriorityState
import com.alhikmah.smms.domain.display.normalized
import com.alhikmah.smms.domain.model.Announcement
import com.alhikmah.smms.domain.model.BackgroundMode
import com.alhikmah.smms.domain.model.DisplayBackground
import com.alhikmah.smms.domain.model.DisplayConfig
import com.alhikmah.smms.domain.model.DisplayThemeId
import com.alhikmah.smms.domain.settings.AppSettingKeys
import com.alhikmah.smms.domain.model.FridayRole
import com.alhikmah.smms.domain.model.FridayService
import com.alhikmah.smms.domain.model.IqamahOverride
import com.alhikmah.smms.domain.model.IqamahRule
import com.alhikmah.smms.domain.model.Officer
import com.alhikmah.smms.domain.model.OfficerAssignment
import com.alhikmah.smms.domain.csv.CsvPrayerParser
import com.alhikmah.smms.domain.csv.CsvPrayerRow
import com.alhikmah.smms.domain.model.AuxiliaryTimeName
import com.alhikmah.smms.domain.model.FridayConfig
import com.alhikmah.smms.domain.model.LowPowerConfig
import com.alhikmah.smms.domain.model.MosqueLogo
import com.alhikmah.smms.domain.model.PrayerName
import com.alhikmah.smms.domain.model.PrayerSchedule
import com.alhikmah.smms.domain.model.PrayerSource
import com.alhikmah.smms.server.SmmsApi
import com.alhikmah.smms.server.authPrincipal
import com.alhikmah.smms.server.clientIp
import com.alhikmah.smms.server.dto.AnnouncementDto
import com.alhikmah.smms.server.dto.CsvImportIssueDto
import com.alhikmah.smms.server.dto.CsvImportRequest
import com.alhikmah.smms.server.dto.CsvImportResultDto
import com.alhikmah.smms.server.dto.CsvPreviewRowDto
import com.alhikmah.smms.server.dto.AnnouncementRequest
import com.alhikmah.smms.server.dto.AuxiliaryTimeDto
import com.alhikmah.smms.server.dto.AuxiliaryTimeListDto
import com.alhikmah.smms.server.dto.AuxiliaryTimeRequest
import com.alhikmah.smms.server.dto.AuxiliaryVisibilityDto
import com.alhikmah.smms.server.dto.AssignmentDto
import com.alhikmah.smms.platform.display.FocusPreviewControllerImpl
import com.alhikmah.smms.server.dto.AudioMarkersDto
import com.alhikmah.smms.server.dto.AssignmentRequest
import com.alhikmah.smms.server.dto.DisplayBackgroundRequest
import com.alhikmah.smms.server.dto.FocusBackgroundRequest
import com.alhikmah.smms.server.dto.FocusPreviewResponse
import com.alhikmah.smms.server.dto.FocusPreviewRequest
import com.alhikmah.smms.server.dto.FocusBackgroundDto
import com.alhikmah.smms.server.dto.DisplayConfigDto
import com.alhikmah.smms.server.dto.DisplayConfigRequest
import com.alhikmah.smms.server.dto.CountdownWordingDto
import com.alhikmah.smms.server.dto.DisplayThemeDto
import com.alhikmah.smms.server.dto.DisplayThemeRequest
import com.alhikmah.smms.server.dto.DtoParsing
import com.alhikmah.smms.server.dto.FridayAssignmentDto
import com.alhikmah.smms.server.dto.FridayConfigDto
import com.alhikmah.smms.server.dto.FridayListDto
import com.alhikmah.smms.server.dto.LowPowerConfigDto
import com.alhikmah.smms.server.dto.FridayRequest
import com.alhikmah.smms.server.dto.FridayServiceDto
import com.alhikmah.smms.server.dto.IqamahOverrideDto
import com.alhikmah.smms.server.dto.IqamahOverrideRequest
import com.alhikmah.smms.server.dto.IqamahRuleDto
import com.alhikmah.smms.server.dto.IqamahRulesDto
import com.alhikmah.smms.server.dto.IqamahRulesUpdateRequest
import com.alhikmah.smms.server.dto.MosqueUpdateRequest
import com.alhikmah.smms.server.dto.OfficerDto
import com.alhikmah.smms.server.dto.OfficerRequest
import com.alhikmah.smms.server.dto.PrayerDto
import com.alhikmah.smms.server.dto.PrayerListDto
import com.alhikmah.smms.server.dto.PrayerUpsertRequest
import com.alhikmah.smms.server.dto.toAssignmentMap
import com.alhikmah.smms.server.dto.toDomain
import com.alhikmah.smms.server.dto.toDto
import com.alhikmah.smms.server.receiveJson
import com.alhikmah.smms.server.respondError
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.PartData
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.call
import io.ktor.server.request.contentLength
import io.ktor.server.request.receiveMultipart
import io.ktor.server.response.header
import io.ktor.server.response.respond
import io.ktor.server.response.respondBytes
import io.ktor.server.response.respondText
import io.ktor.server.routing.Route
import io.ktor.server.routing.delete
import io.ktor.server.routing.get
import io.ktor.server.routing.patch
import io.ktor.server.routing.post
import io.ktor.server.routing.put
import io.ktor.utils.io.readRemaining
import java.io.File
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.io.readByteArray

private suspend fun ApplicationCall.validationFailure(field: String, message: String) {
    respondError(DomainError.Validation(field, message))
}

private fun newId(): String = UUID.randomUUID().toString()

private const val MAX_MULTIPART_BYTES = 9 * 1024 * 1024L
private const val CSV_MAX_BODY_BYTES = 2 * 1024 * 1024

fun Route.configurationRoutes(api: SmmsApi) {
    mosqueRoutes(api)
    prayerRoutes(api)
    iqamahRoutes(api)
    officerRoutes(api)
    assignmentRoutes(api)
    fridayRoutes(api)
    auxiliaryTimeRoutes(api)
    announcementRoutes(api)
    displayRoutes(api)
}

private fun Route.mosqueRoutes(api: SmmsApi) {
    get("/mosque/profile") {
        val profile = api.mosques.getProfile()
        if (profile == null) {
            call.respondError(DomainError.NotFound("Profil masjid belum tersedia"))
        } else {
            call.respond(profile.toDto())
        }
    }

    patch("/mosque/profile") {
        val body = call.receiveJson<MosqueUpdateRequest>() ?: return@patch
        val existing = api.mosques.getProfile()
        when (
            val outcome = api.mosques.updateProfile(
                body.toDomain(existing),
                adminId = call.authPrincipal().admin.id,
                ip = call.clientIp(),
            )
        ) {
            is Outcome.Failure -> call.respondError(outcome.error)
            is Outcome.Success -> call.respond(outcome.value.toDto())
        }
    }

    get("/mosque/logo") {
        val profile = api.mosques.getProfile()
        if (profile == null) {
            call.respondError(DomainError.NotFound("Profil masjid belum tersedia"))
            return@get
        }
        val file = profile.logoPath?.let(::File)
        if (file == null || !file.isFile) {
            call.respondError(DomainError.NotFound("Logo masjid belum tersedia"))
            return@get
        }
        val contentType = when (file.extension.lowercase()) {
            "png" -> ContentType.Image.PNG
            "webp" -> ContentType.parse("image/webp")
            else -> ContentType.Image.JPEG
        }
        call.response.header(HttpHeaders.CacheControl, "public, max-age=31536000, immutable")
        call.response.header(HttpHeaders.ETag, "\"logo-${profile.updatedAt}\"")
        call.respondBytes(file.readBytes(), contentType)
    }

    post("/mosque/logo") {
        val contentLength = call.request.contentLength()
        if (contentLength != null && contentLength > MAX_MULTIPART_BYTES) {
            call.respondError(DomainError.PayloadTooLarge("Ukuran upload logo maksimal 2 MB."))
            return@post
        }

        val multipart = try {
            call.receiveMultipart()
        } catch (error: CancellationException) {
            throw error
        } catch (_: Throwable) {
            call.validationFailure("file", "Form upload tidak valid")
            return@post
        }

        var bytes: ByteArray? = null
        var tooLarge = false
        try {
            var part = multipart.readPart()
            while (part != null) {
                if (part is PartData.FileItem && bytes == null) {
                    val source = try {
                        part.provider().readRemaining(MosqueLogo.MAX_IMAGE_BYTES + 1L)
                    } catch (error: CancellationException) {
                        throw error
                    } catch (_: Throwable) {
                        null
                    }
                    if (source == null) {
                        tooLarge = true
                    } else {
                        val data = source.readByteArray()
                        source.close()
                        if (data.size > MosqueLogo.MAX_IMAGE_BYTES) {
                            tooLarge = true
                        } else {
                            bytes = data
                        }
                    }
                }
                part.dispose()
                part = multipart.readPart()
            }
        } catch (error: CancellationException) {
            throw error
        } catch (_: Throwable) {
            call.validationFailure("file", "Form upload tidak valid")
            return@post
        }

        if (tooLarge) {
            call.respondError(DomainError.PayloadTooLarge("Ukuran logo maksimal 2 MB."))
            return@post
        }
        val fileBytes = bytes
        if (fileBytes == null || fileBytes.isEmpty()) {
            call.validationFailure("file", "File logo wajib diunggah")
            return@post
        }
        when (
            val outcome = api.mosques.saveLogo(
                bytes = fileBytes,
                adminId = call.authPrincipal().admin.id,
                ip = call.clientIp(),
            )
        ) {
            is Outcome.Failure -> call.respondError(outcome.error)
            is Outcome.Success -> call.respond(outcome.value.toDto())
        }
    }

    delete("/mosque/logo") {
        when (
            val outcome = api.mosques.deleteLogo(
                adminId = call.authPrincipal().admin.id,
                ip = call.clientIp(),
            )
        ) {
            is Outcome.Failure -> call.respondError(outcome.error)
            is Outcome.Success -> call.respond(outcome.value.toDto())
        }
    }
}

private fun Route.prayerRoutes(api: SmmsApi) {
    get("/prayers") {
        val rawDate = call.request.queryParameters["date"]
        val date = rawDate?.let { DtoParsing.date(it) }
        if (rawDate != null && date == null) {
            call.validationFailure("date", "Tanggal tidak valid")
            return@get
        }
        val items = api.prayers.getDay(date ?: LocalDate.now(api.clock.zone()))
            .map { it.toDto() }
        call.respond(PrayerListDto(items))
    }

    get("/prayers/month") {
        val month = runCatching { YearMonth.parse(call.request.queryParameters["month"]) }.getOrNull()
        if (month == null) {
            call.validationFailure("month", "Format bulan harus YYYY-MM")
            return@get
        }
        val items = api.prayers.getRange(month.atDay(1), month.atEndOfMonth()).map { it.toDto() }
        call.respond(PrayerListDto(items))
    }

    post("/prayers") {
        val body = call.receiveJson<PrayerUpsertRequest>() ?: return@post
        val schedule = runCatching { body.toDomain(newId()) }.getOrElse {
            call.validationFailure("body", it.message ?: "Data jadwal tidak valid")
            return@post
        }
        when (
            val outcome = api.prayers.upsert(
                schedule,
                adminId = call.authPrincipal().admin.id,
                ip = call.clientIp(),
            )
        ) {
            is Outcome.Failure -> call.respondError(outcome.error)
            is Outcome.Success -> call.respond(HttpStatusCode.Created, outcome.value.toDto())
        }
    }

    put("/prayers/{id}") {
        val id = call.parameters["id"] ?: run {
            call.validationFailure("id", "ID jadwal wajib diisi")
            return@put
        }
        val body = call.receiveJson<PrayerUpsertRequest>() ?: return@put
        val schedule = runCatching { body.toDomain(id) }.getOrElse {
            call.validationFailure("body", it.message ?: "Data jadwal tidak valid")
            return@put
        }
        when (
            val outcome = api.prayers.upsert(
                schedule,
                adminId = call.authPrincipal().admin.id,
                ip = call.clientIp(),
            )
        ) {
            is Outcome.Failure -> call.respondError(outcome.error)
            is Outcome.Success -> call.respond(outcome.value.toDto())
        }
    }

    post("/prayers/import") {
        val contentLength = call.request.contentLength()
        if (contentLength != null && contentLength > CSV_MAX_BODY_BYTES) {
            call.respondError(DomainError.PayloadTooLarge("Ukuran CSV maksimal 2 MB."))
            return@post
        }
        val body = call.receiveJson<CsvImportRequest>() ?: return@post
        if (body.csv.toByteArray(Charsets.UTF_8).size > CSV_MAX_BODY_BYTES) {
            call.respondError(DomainError.PayloadTooLarge("Ukuran CSV maksimal 2 MB."))
            return@post
        }
        val parsed = CsvPrayerParser.parse(body.csv)
        val issues = parsed.issues.map { CsvImportIssueDto(it.line, it.message) }
        val preview = parsed.rows.map {
            CsvPreviewRowDto(it.line, it.date.toString(), it.prayer.id, it.time.toString())
        }
        if (!parsed.ok) {
            call.respond(
                CsvImportResultDto(
                    ok = false,
                    dryRun = body.dryRun,
                    preview = preview,
                    issues = issues,
                ),
            )
            return@post
        }
        if (body.dryRun) {
            call.respond(
                CsvImportResultDto(
                    ok = true,
                    dryRun = true,
                    preview = preview,
                ),
            )
            return@post
        }
        val schedules = parsed.rows.map { row ->
            PrayerSchedule(
                id = newId(),
                date = row.date,
                prayer = row.prayer,
                time = row.time,
                source = PrayerSource.CSV,
                isApproved = true,
            )
        }
        when (
            val outcome = api.prayers.upsertAll(
                schedules = schedules,
                adminId = call.authPrincipal().admin.id,
                ip = call.clientIp(),
            )
        ) {
            is Outcome.Failure -> call.respondError(outcome.error)
            is Outcome.Success -> call.respond(
                CsvImportResultDto(
                    ok = true,
                    dryRun = false,
                    imported = outcome.value.size,
                    preview = preview,
                ),
            )
        }
    }

    get("/prayers/export.csv") {
        val month = runCatching { YearMonth.parse(call.request.queryParameters["month"]) }.getOrNull()
        if (month == null) {
            call.validationFailure("month", "Format bulan harus YYYY-MM")
            return@get
        }
        val rows = api.prayers.getRange(month.atDay(1), month.atEndOfMonth())
            .map {
                CsvPrayerRow(
                    line = 0,
                    date = it.date,
                    prayer = it.prayer,
                    time = it.time,
                )
            }
        call.response.header(
            HttpHeaders.ContentDisposition,
            "attachment; filename=\"smms-prayers-$month.csv\"",
        )
        call.respondText(CsvPrayerParser.toCsv(rows), ContentType.Text.CSV)
    }

    delete("/prayers/{id}") {
        val id = call.parameters["id"] ?: run {
            call.validationFailure("id", "ID jadwal wajib diisi")
            return@delete
        }
        when (
            val outcome = api.prayers.delete(
                id,
                adminId = call.authPrincipal().admin.id,
                ip = call.clientIp(),
            )
        ) {
            is Outcome.Failure -> call.respondError(outcome.error)
            is Outcome.Success -> call.respond(HttpStatusCode.NoContent)
        }
    }
}

private fun Route.iqamahRoutes(api: SmmsApi) {
    get("/iqamah-rules") {
        call.respond(IqamahRulesDto(api.iqamah.getRules().map { it.toDto() }))
    }

    put("/iqamah-rules") {
        val body = call.receiveJson<IqamahRulesUpdateRequest>() ?: return@put
        val rules = mutableListOf<IqamahRule>()
        for (dto in body.rules) {
            val prayer = DtoParsing.prayer(dto.prayer)
            if (prayer == null) {
                call.validationFailure("prayer", "Nama shalat tidak valid: ${dto.prayer}")
                return@put
            }
            rules += IqamahRule(prayer, dto.intervalMinutes)
        }
        val updated = mutableListOf<IqamahRuleDto>()
        for (rule in rules) {
            when (
                val outcome = api.iqamah.updateRule(
                    rule,
                    adminId = call.authPrincipal().admin.id,
                    ip = call.clientIp(),
                )
            ) {
                is Outcome.Failure -> {
                    call.respondError(outcome.error)
                    return@put
                }
                is Outcome.Success -> updated += outcome.value.toDto()
            }
        }
        call.respond(IqamahRulesDto(updated))
    }

    get("/iqamah-overrides") {
        val rawDate = call.request.queryParameters["date"]
        val date = rawDate?.let { DtoParsing.date(it) }
        if (date == null) {
            call.validationFailure("date", "Parameter date wajib berformat YYYY-MM-DD")
            return@get
        }
        call.respond(api.iqamah.getOverrides(date).map { it.toDto() })
    }

    post("/iqamah-overrides") {
        val body = call.receiveJson<IqamahOverrideRequest>() ?: return@post
        val date = DtoParsing.date(body.date)
        val prayer = DtoParsing.prayer(body.prayer)
        if (date == null || prayer == null) {
            call.validationFailure("body", "Tanggal atau nama shalat tidak valid")
            return@post
        }
        val override = IqamahOverride(
            id = "",
            date = date,
            prayer = prayer,
            intervalMinutes = body.intervalMinutes,
            note = body.note,
        )
        when (
            val outcome = api.iqamah.setOverride(
                override,
                adminId = call.authPrincipal().admin.id,
                ip = call.clientIp(),
            )
        ) {
            is Outcome.Failure -> call.respondError(outcome.error)
            is Outcome.Success -> call.respond(HttpStatusCode.Created, outcome.value.toDto())
        }
    }

    delete("/iqamah-overrides/{id}") {
        val id = call.parameters["id"] ?: run {
            call.validationFailure("id", "ID override wajib diisi")
            return@delete
        }
        when (
            val outcome = api.iqamah.deleteOverride(
                id,
                adminId = call.authPrincipal().admin.id,
                ip = call.clientIp(),
            )
        ) {
            is Outcome.Failure -> call.respondError(outcome.error)
            is Outcome.Success -> call.respond(HttpStatusCode.NoContent)
        }
    }
}

private fun Route.officerRoutes(api: SmmsApi) {
    get("/officers") {
        call.respond(api.officers.observeAll().first().map { it.toDto() })
    }

    post("/officers") {
        val body = call.receiveJson<OfficerRequest>() ?: return@post
        val officer = runCatching { body.toDomain(id = "", existing = null) }.getOrElse {
            call.validationFailure("body", it.message ?: "Data petugas tidak valid")
            return@post
        }
        when (
            val outcome = api.officers.create(
                officer,
                adminId = call.authPrincipal().admin.id,
                ip = call.clientIp(),
            )
        ) {
            is Outcome.Failure -> call.respondError(outcome.error)
            is Outcome.Success -> call.respond(HttpStatusCode.Created, outcome.value.toDto())
        }
    }

    patch("/officers/{id}") {
        val id = call.parameters["id"] ?: run {
            call.validationFailure("id", "ID petugas wajib diisi")
            return@patch
        }
        val existing = api.officers.get(id)
        if (existing == null) {
            call.respondError(DomainError.NotFound("Petugas tidak ditemukan"))
            return@patch
        }
        val body = call.receiveJson<OfficerRequest>() ?: return@patch
        val officer = runCatching { body.toDomain(id, existing) }.getOrElse {
            call.validationFailure("body", it.message ?: "Data petugas tidak valid")
            return@patch
        }
        when (
            val outcome = api.officers.update(
                officer,
                adminId = call.authPrincipal().admin.id,
                ip = call.clientIp(),
            )
        ) {
            is Outcome.Failure -> call.respondError(outcome.error)
            is Outcome.Success -> call.respond(outcome.value.toDto())
        }
    }

    delete("/officers/{id}") {
        val id = call.parameters["id"] ?: run {
            call.validationFailure("id", "ID petugas wajib diisi")
            return@delete
        }
        when (
            val outcome = api.officers.archive(
                id,
                adminId = call.authPrincipal().admin.id,
                ip = call.clientIp(),
            )
        ) {
            is Outcome.Failure -> call.respondError(outcome.error)
            is Outcome.Success -> call.respond(HttpStatusCode.NoContent)
        }
    }
}

private fun Route.assignmentRoutes(api: SmmsApi) {
    get("/assignments") {
        val rawDate = call.request.queryParameters["date"]
        val date = rawDate?.let { DtoParsing.date(it) } ?: LocalDate.now(api.clock.zone())
        if (rawDate != null && DtoParsing.date(rawDate) == null) {
            call.validationFailure("date", "Tanggal tidak valid")
            return@get
        }
        call.respond(api.assignments.getDay(date).map { it.toDto() })
    }

    post("/assignments") {
        val body = call.receiveJson<AssignmentRequest>() ?: return@post
        val assignment = runCatching { body.toDomain() }.getOrElse {
            call.validationFailure("body", it.message ?: "Data penugasan tidak valid")
            return@post
        }
        when (
            val outcome = api.assignments.save(
                assignment,
                adminId = call.authPrincipal().admin.id,
                ip = call.clientIp(),
            )
        ) {
            is Outcome.Failure -> call.respondError(outcome.error)
            is Outcome.Success -> call.respond(HttpStatusCode.Created, outcome.value.toDto())
        }
    }

    put("/assignments/{id}") {
        val id = call.parameters["id"] ?: run {
            call.validationFailure("id", "ID penugasan wajib diisi")
            return@put
        }
        val body = call.receiveJson<AssignmentRequest>() ?: return@put
        val assignment = runCatching { body.toDomain().copy(id = id) }.getOrElse {
            call.validationFailure("body", it.message ?: "Data penugasan tidak valid")
            return@put
        }
        when (
            val outcome = api.assignments.save(
                assignment,
                adminId = call.authPrincipal().admin.id,
                ip = call.clientIp(),
            )
        ) {
            is Outcome.Failure -> call.respondError(outcome.error)
            is Outcome.Success -> call.respond(outcome.value.toDto())
        }
    }

    delete("/assignments/{id}") {
        val id = call.parameters["id"] ?: run {
            call.validationFailure("id", "ID penugasan wajib diisi")
            return@delete
        }
        when (
            val outcome = api.assignments.remove(
                id,
                adminId = call.authPrincipal().admin.id,
                ip = call.clientIp(),
            )
        ) {
            is Outcome.Failure -> call.respondError(outcome.error)
            is Outcome.Success -> call.respond(HttpStatusCode.NoContent)
        }
    }
}

private fun Route.fridayRoutes(api: SmmsApi) {
    get("/friday-services") {
        val rawFrom = call.request.queryParameters["from"]
        val from = rawFrom?.let { DtoParsing.date(it) } ?: LocalDate.now(api.clock.zone())
        if (rawFrom != null && DtoParsing.date(rawFrom) == null) {
            call.validationFailure("from", "Tanggal tidak valid")
            return@get
        }
        val limit = (call.request.queryParameters["limit"]?.toIntOrNull() ?: 10).coerceIn(1, 50)
        val services = api.friday.observeUpcoming(from, limit).first()
        val items = services.map { service ->
            service.toDto(api.friday.getAssignments(service.id))
        }
        call.respond(FridayListDto(items))
    }

    get("/friday-services/{id}") {
        val id = call.parameters["id"] ?: run {
            call.validationFailure("id", "ID Jumat wajib diisi")
            return@get
        }
        val service = api.friday.getById(id)
        if (service == null) {
            call.respondError(DomainError.NotFound("Jadwal Jumat tidak ditemukan"))
            return@get
        }
        call.respond(service.toDto(api.friday.getAssignments(id)))
    }

    post("/friday-services") {
        val body = call.receiveJson<FridayRequest>() ?: return@post
        val service = runCatching { body.toDomain(newId()) }.getOrElse {
            call.validationFailure("body", it.message ?: "Data Jumat tidak valid")
            return@post
        }
        val assignments = runCatching { body.toAssignmentMap() }.getOrElse {
            call.validationFailure("assignments", it.message ?: "Peran Jumat tidak valid")
            return@post
        }
        when (
            val outcome = api.friday.save(
                service,
                assignments,
                adminId = call.authPrincipal().admin.id,
                ip = call.clientIp(),
            )
        ) {
            is Outcome.Failure -> call.respondError(outcome.error)
            is Outcome.Success -> {
                val saved = outcome.value
                call.respond(
                    HttpStatusCode.Created,
                    saved.toDto(api.friday.getAssignments(saved.id)),
                )
            }
        }
    }

    put("/friday-services/{id}") {
        val id = call.parameters["id"] ?: run {
            call.validationFailure("id", "ID Jumat wajib diisi")
            return@put
        }
        val body = call.receiveJson<FridayRequest>() ?: return@put
        val service = runCatching { body.toDomain(id) }.getOrElse {
            call.validationFailure("body", it.message ?: "Data Jumat tidak valid")
            return@put
        }
        val assignments = runCatching { body.toAssignmentMap() }.getOrElse {
            call.validationFailure("assignments", it.message ?: "Peran Jumat tidak valid")
            return@put
        }
        when (
            val outcome = api.friday.save(
                service,
                assignments,
                adminId = call.authPrincipal().admin.id,
                ip = call.clientIp(),
            )
        ) {
            is Outcome.Failure -> call.respondError(outcome.error)
            is Outcome.Success -> {
                val saved = outcome.value
                call.respond(saved.toDto(api.friday.getAssignments(saved.id)))
            }
        }
    }

    delete("/friday-services/{id}") {
        val id = call.parameters["id"] ?: run {
            call.validationFailure("id", "ID Jumat wajib diisi")
            return@delete
        }
        when (
            val outcome = api.friday.delete(
                id,
                adminId = call.authPrincipal().admin.id,
                ip = call.clientIp(),
            )
        ) {
            is Outcome.Failure -> call.respondError(outcome.error)
            is Outcome.Success -> call.respond(HttpStatusCode.NoContent)
        }
    }

    get("/friday/config") {
        call.respond(api.friday.getConfig().toDto())
    }

    put("/friday/config") {
        val body = call.receiveJson<FridayConfigDto>() ?: return@put
        when (
            val outcome = api.friday.updateConfig(
                body.toDomain(),
                adminId = call.authPrincipal().admin.id,
                ip = call.clientIp(),
            )
        ) {
            is Outcome.Failure -> call.respondError(outcome.error)
            is Outcome.Success -> call.respond(outcome.value.toDto())
        }
    }
}

private fun Route.auxiliaryTimeRoutes(api: SmmsApi) {
    get("/auxiliary-times/month") {
        val month = runCatching { YearMonth.parse(call.request.queryParameters["month"]) }.getOrNull()
        if (month == null) {
            call.validationFailure("month", "Format bulan harus YYYY-MM")
            return@get
        }
        val items = api.prayers.getAuxiliaryRange(month.atDay(1), month.atEndOfMonth())
            .map { it.toDto() }
        call.respond(AuxiliaryTimeListDto(items))
    }

    post("/auxiliary-times") {
        val body = call.receiveJson<AuxiliaryTimeRequest>() ?: return@post
        val time = runCatching { body.toDomain(newId()) }.getOrElse {
            call.validationFailure("body", it.message ?: "Waktu tambahan tidak valid")
            return@post
        }
        when (
            val outcome = api.prayers.upsertAuxiliary(
                time,
                adminId = call.authPrincipal().admin.id,
                ip = call.clientIp(),
            )
        ) {
            is Outcome.Failure -> call.respondError(outcome.error)
            is Outcome.Success -> call.respond(HttpStatusCode.Created, outcome.value.toDto())
        }
    }

    put("/auxiliary-times/{id}") {
        val id = call.parameters["id"] ?: run {
            call.validationFailure("id", "ID waktu tambahan wajib diisi")
            return@put
        }
        val body = call.receiveJson<AuxiliaryTimeRequest>() ?: return@put
        val time = runCatching { body.toDomain(id) }.getOrElse {
            call.validationFailure("body", it.message ?: "Waktu tambahan tidak valid")
            return@put
        }
        when (
            val outcome = api.prayers.upsertAuxiliary(
                time,
                adminId = call.authPrincipal().admin.id,
                ip = call.clientIp(),
            )
        ) {
            is Outcome.Failure -> call.respondError(outcome.error)
            is Outcome.Success -> call.respond(outcome.value.toDto())
        }
    }

    delete("/auxiliary-times/{id}") {
        val id = call.parameters["id"] ?: run {
            call.validationFailure("id", "ID waktu tambahan wajib diisi")
            return@delete
        }
        when (
            val outcome = api.prayers.deleteAuxiliary(
                id,
                adminId = call.authPrincipal().admin.id,
                ip = call.clientIp(),
            )
        ) {
            is Outcome.Failure -> call.respondError(outcome.error)
            is Outcome.Success -> call.respond(HttpStatusCode.NoContent)
        }
    }
}

private fun Route.announcementRoutes(api: SmmsApi) {
    get("/announcements") {
        val activeOnly = call.request.queryParameters["active"]?.toBooleanStrictOrNull() ?: false
        val items = if (activeOnly) {
            api.announcements.activeNow(api.clock.nowMillis())
        } else {
            api.announcements.observeAll().first()
        }
        call.respond(items.map { it.toDto() })
    }

    post("/announcements") {
        val body = call.receiveJson<AnnouncementRequest>() ?: return@post
        val announcement = runCatching { body.toDomain(newId()) }.getOrElse {
            call.validationFailure("body", it.message ?: "Data pengumuman tidak valid")
            return@post
        }
        when (
            val outcome = api.announcements.create(
                announcement,
                adminId = call.authPrincipal().admin.id,
                ip = call.clientIp(),
            )
        ) {
            is Outcome.Failure -> call.respondError(outcome.error)
            is Outcome.Success -> call.respond(HttpStatusCode.Created, outcome.value.toDto())
        }
    }

    put("/announcements/{id}") {
        val id = call.parameters["id"] ?: run {
            call.validationFailure("id", "ID pengumuman wajib diisi")
            return@put
        }
        val body = call.receiveJson<AnnouncementRequest>() ?: return@put
        val announcement = runCatching { body.toDomain(id) }.getOrElse {
            call.validationFailure("body", it.message ?: "Data pengumuman tidak valid")
            return@put
        }
        when (
            val outcome = api.announcements.update(
                announcement,
                adminId = call.authPrincipal().admin.id,
                ip = call.clientIp(),
            )
        ) {
            is Outcome.Failure -> call.respondError(outcome.error)
            is Outcome.Success -> call.respond(outcome.value.toDto())
        }
    }

    delete("/announcements/{id}") {
        val id = call.parameters["id"] ?: run {
            call.validationFailure("id", "ID pengumuman wajib diisi")
            return@delete
        }
        when (
            val outcome = api.announcements.archive(
                id,
                adminId = call.authPrincipal().admin.id,
                ip = call.clientIp(),
            )
        ) {
            is Outcome.Failure -> call.respondError(outcome.error)
            is Outcome.Success -> call.respond(HttpStatusCode.NoContent)
        }
    }
}

private fun Route.displayRoutes(api: SmmsApi) {
    get("/display/config") {
        call.respond(api.display.getAll().map { it.toDto() })
    }

    get("/display/theme") {
        val raw = api.settings.get(AppSettingKeys.DISPLAY_THEME)
        val theme = DisplayThemeId.resolve(raw)
        call.respond(DisplayThemeDto(themeId = theme.id))
    }

    put("/display/theme") {
        val body = call.receiveJson<DisplayThemeRequest>() ?: return@put
        val theme = DisplayThemeId.fromId(body.themeId)
        if (theme == null) {
            call.validationFailure(
                "themeId",
                "Tema tidak dikenal. Pilihan: ${DisplayThemeId.entries.joinToString(", ") { it.id }}",
            )
            return@put
        }
        api.settings.put(AppSettingKeys.DISPLAY_THEME, theme.id)
        api.audit.record(
            adminId = call.authPrincipal().admin.id,
            action = "DISPLAY_THEME_UPDATE",
            entityType = "display_theme",
            entityId = "default",
            summary = mapOf("themeId" to theme.id),
            ip = call.clientIp(),
        )
        call.respond(DisplayThemeDto(themeId = theme.id))
    }

    get("/display/countdown-wording") {
        val raw = api.settings.get(AppSettingKeys.DISPLAY_COUNTDOWN_WORDING)
        call.respond(CountdownWordingConfig.decode(raw).toDto())
    }

    put("/display/countdown-wording") {
        val body = call.receiveJson<CountdownWordingDto>() ?: return@put
        val config = body.toDomain().normalized()
        val copies = listOf(
            "preAzan" to config.preAzan,
            "azan" to config.azan,
            "preIqamah" to config.preIqamah,
            "iqamah" to config.iqamah,
            "recovery" to config.recovery,
            "fridayKhutbah" to config.fridayKhutbah,
            "fridayShalat" to config.fridayShalat,
        )
        val error = copies.firstNotNullOfOrNull { (field, copy) ->
            validateCountdownCopy(field, copy)
        }
        if (error != null) {
            call.validationFailure(error.first, error.second)
            return@put
        }
        api.settings.put(AppSettingKeys.DISPLAY_COUNTDOWN_WORDING, config.encode())
        api.audit.record(
            adminId = call.authPrincipal().admin.id,
            action = "DISPLAY_COUNTDOWN_WORDING_UPDATE",
            entityType = "display_countdown_wording",
            entityId = "default",
            summary = buildMap {
                copies.forEach { (field, copy) ->
                    put("${field}Title", copy.title.take(60))
                    put("${field}SilentIcons", copy.silentIcons.toString())
                }
            },
            ip = call.clientIp(),
        )
        call.respond(config.toDto())
    }

    get("/display/auxiliary-times") {
        val enabled = api.settings.get(AppSettingKeys.DISPLAY_AUXILIARY_TIMES)
            .orEmpty()
            .split(',')
            .mapNotNull { AuxiliaryTimeName.fromId(it) }
            .map { it.id }
            .distinct()
        call.respond(AuxiliaryVisibilityDto(enabled))
    }

    put("/display/auxiliary-times") {
        val body = call.receiveJson<AuxiliaryVisibilityDto>() ?: return@put
        val enabled = body.enabled.mapNotNull { AuxiliaryTimeName.fromId(it) }
        if (enabled.map { it.id }.distinct().size != body.enabled.distinct().size) {
            call.validationFailure("enabled", "Nama waktu tambahan tidak dikenal")
            return@put
        }
        val normalized = enabled.map { it.id }.distinct()
        api.settings.put(AppSettingKeys.DISPLAY_AUXILIARY_TIMES, normalized.joinToString(","))
        api.audit.record(
            adminId = call.authPrincipal().admin.id,
            action = "AUXILIARY_VISIBILITY_UPDATE",
            entityType = "display_auxiliary_times",
            entityId = "default",
            summary = mapOf("enabled" to normalized.joinToString(",")),
            ip = call.clientIp(),
        )
        call.respond(AuxiliaryVisibilityDto(normalized))
    }

    get("/display/low-power") {
        call.respond(loadLowPower(api).toDto())
    }

    put("/display/low-power") {
        val body = call.receiveJson<LowPowerConfigDto>() ?: return@put
        val config = runCatching { body.toDomain() }.getOrElse {
            call.validationFailure("body", it.message ?: "Konfigurasi low power tidak valid")
            return@put
        }
        if (config.durationMinutes !in LowPowerConfig.MIN_DURATION_MINUTES..LowPowerConfig.MAX_DURATION_MINUTES) {
            call.validationFailure("durationMinutes", "Durasi harus 1–720 menit")
            return@put
        }
        if (config.dimPercent !in 0..LowPowerConfig.MAX_DIM_PERCENT) {
            call.validationFailure("dimPercent", "Peredupan harus 0–60%")
            return@put
        }
        api.settings.put(AppSettingKeys.DISPLAY_LOW_POWER_ENABLED, config.enabled.toString())
        api.settings.put(
            AppSettingKeys.DISPLAY_LOW_POWER_START,
            config.start.format(java.time.format.DateTimeFormatter.ofPattern("HH:mm")),
        )
        api.settings.put(
            AppSettingKeys.DISPLAY_LOW_POWER_DURATION_MINUTES,
            config.durationMinutes.toString(),
        )
        api.settings.put(AppSettingKeys.DISPLAY_LOW_POWER_DIM_PERCENT, config.dimPercent.toString())
        api.audit.record(
            adminId = call.authPrincipal().admin.id,
            action = "DISPLAY_LOW_POWER_UPDATE",
            entityType = "display_low_power",
            entityId = "default",
            summary = mapOf(
                "enabled" to config.enabled.toString(),
                "start" to config.start.toString(),
                "durationMinutes" to config.durationMinutes.toString(),
                "dimPercent" to config.dimPercent.toString(),
            ),
            ip = call.clientIp(),
        )
        call.respond(config.toDto())
    }

    post("/display/focus-preview") {
        val body = call.receiveJson<FocusPreviewRequest>() ?: return@post
        val previewState = PriorityState.entries
            .firstOrNull { it.name == body.state.uppercase() }
        if (previewState == null || previewState == PriorityState.NORMAL_ROTATION) {
            call.validationFailure("state", "State fokus tidak valid")
            return@post
        }
        val copy = body.copy.toDomain().normalized()
        val copyError = validateCountdownCopy("copy", copy)
        if (copyError != null) {
            call.validationFailure(copyError.first, copyError.second)
            return@post
        }
        if (body.opacityPercent !in 0..100 || body.panelOpacityPercent !in 0..100) {
            call.validationFailure("opacityPercent", "Opacity harus 0–100 persen")
            return@post
        }
        val preview = api.focusPreview.show(
            state = previewState,
            copy = copy,
            opacityPercent = body.opacityPercent,
            panelOpacityPercent = body.panelOpacityPercent,
        )
        api.audit.record(
            adminId = call.authPrincipal().admin.id,
            action = "DISPLAY_FOCUS_PREVIEW",
            entityType = "display_focus_preview",
            entityId = previewState.name,
            summary = mapOf(
                "state" to previewState.name,
                "durationSeconds" to FocusPreviewControllerImpl.DURATION_SECONDS.toString(),
            ),
            ip = call.clientIp(),
        )
        call.respond(
            HttpStatusCode.Accepted,
            FocusPreviewResponse(
                durationSeconds = FocusPreviewControllerImpl.DURATION_SECONDS,
                expiresAt = preview.expiresAt,
            ),
        )
    }

    get("/display/focus-background") {
        call.respond(api.focusBackground.get().toDto())
    }

    put("/display/focus-background") {
        val body = call.receiveJson<FocusBackgroundRequest>() ?: return@put
        when (
            val outcome = api.focusBackground.update(
                opacityPercent = body.opacityPercent,
                panelOpacityPercent = body.panelOpacityPercent,
                adminId = call.authPrincipal().admin.id,
                ip = call.clientIp(),
            )
        ) {
            is Outcome.Failure -> call.respondError(outcome.error)
            is Outcome.Success -> call.respond(outcome.value.toDto())
        }
    }

    post("/display/focus-background/image") {
        val contentLength = call.request.contentLength()
        if (contentLength != null && contentLength > MAX_MULTIPART_BYTES) {
            call.respondError(DomainError.PayloadTooLarge("Ukuran upload maksimal 8 MB."))
            return@post
        }
        val multipart = try {
            call.receiveMultipart()
        } catch (error: CancellationException) {
            throw error
        } catch (_: Throwable) {
            call.validationFailure("file", "Form upload tidak valid")
            return@post
        }
        var bytes: ByteArray? = null
        var tooLarge = false
        try {
            var part = multipart.readPart()
            while (part != null) {
                if (part is PartData.FileItem && bytes == null) {
                    val source = try {
                        part.provider().readRemaining(DisplayBackground.MAX_IMAGE_BYTES + 1L)
                    } catch (error: CancellationException) {
                        throw error
                    } catch (_: Throwable) {
                        null
                    }
                    if (source == null) {
                        tooLarge = true
                    } else {
                        val data = source.readByteArray()
                        source.close()
                        if (data.size > DisplayBackground.MAX_IMAGE_BYTES) {
                            tooLarge = true
                        } else {
                            bytes = data
                        }
                    }
                }
                part.dispose()
                part = multipart.readPart()
            }
        } catch (error: CancellationException) {
            throw error
        } catch (_: Throwable) {
            call.validationFailure("file", "Form upload tidak valid")
            return@post
        }
        if (tooLarge) {
            call.respondError(DomainError.PayloadTooLarge("Ukuran gambar maksimal 8 MB."))
            return@post
        }
        val fileBytes = bytes
        if (fileBytes == null || fileBytes.isEmpty()) {
            call.validationFailure("file", "File gambar wajib diunggah")
            return@post
        }
        when (
            val outcome = api.focusBackground.saveImage(
                bytes = fileBytes,
                adminId = call.authPrincipal().admin.id,
                ip = call.clientIp(),
            )
        ) {
            is Outcome.Failure -> call.respondError(outcome.error)
            is Outcome.Success -> call.respond(outcome.value.toDto())
        }
    }

    delete("/display/focus-background/image") {
        when (
            val outcome = api.focusBackground.deleteImage(
                adminId = call.authPrincipal().admin.id,
                ip = call.clientIp(),
            )
        ) {
            is Outcome.Failure -> call.respondError(outcome.error)
            is Outcome.Success -> call.respond(outcome.value.toDto())
        }
    }

    get("/display/focus-background/image") {
        val background = api.focusBackground.get()
        val path = background.imagePath
        if (path == null) {
            call.respondError(DomainError.NotFound("Background fokus belum tersedia"))
            return@get
        }
        val file = File(path)
        if (!file.isFile) {
            call.respondError(DomainError.NotFound("Background fokus belum tersedia"))
            return@get
        }
        val version = background.imageVersion?.toString() ?: "0"
        call.response.header(HttpHeaders.CacheControl, "public, max-age=31536000, immutable")
        call.response.header(HttpHeaders.ETag, "\"focus-bg-$version\"")
        call.respondBytes(file.readBytes(), ContentType.Image.JPEG)
    }

    get("/display/background") {
        call.respond(api.background.get().toDto())
    }

    put("/display/background") {
        val body = call.receiveJson<DisplayBackgroundRequest>() ?: return@put
        val mode = BackgroundMode.fromId(body.mode)
        if (mode == null) {
            call.validationFailure("mode", "Mode background harus THEME, COLOR, atau IMAGE")
            return@put
        }
        val config = DisplayBackground(
            mode = mode,
            colorHex = body.color,
            dimPercent = body.dimPercent,
        )
        when (
            val outcome = api.background.update(
                config = config,
                adminId = call.authPrincipal().admin.id,
                ip = call.clientIp(),
            )
        ) {
            is Outcome.Failure -> call.respondError(outcome.error)
            is Outcome.Success -> call.respond(outcome.value.toDto())
        }
    }

    post("/display/background/image") {
        val contentLength = call.request.contentLength()
        if (contentLength != null && contentLength > MAX_MULTIPART_BYTES) {
            call.respondError(DomainError.PayloadTooLarge("Ukuran upload maksimal 8 MB."))
            return@post
        }

        val multipart = try {
            call.receiveMultipart()
        } catch (error: CancellationException) {
            throw error
        } catch (_: Throwable) {
            call.validationFailure("file", "Form upload tidak valid")
            return@post
        }

        var bytes: ByteArray? = null
        var tooLarge = false
        try {
            var part = multipart.readPart()
            while (part != null) {
                if (part is PartData.FileItem && bytes == null) {
                    val source = try {
                        part.provider().readRemaining(DisplayBackground.MAX_IMAGE_BYTES + 1L)
                    } catch (error: CancellationException) {
                        throw error
                    } catch (_: Throwable) {
                        null
                    }
                    if (source == null) {
                        tooLarge = true
                    } else {
                        val data = source.readByteArray()
                        source.close()
                        if (data.size > DisplayBackground.MAX_IMAGE_BYTES) {
                            tooLarge = true
                        } else {
                            bytes = data
                        }
                    }
                }
                part.dispose()
                part = multipart.readPart()
            }
        } catch (error: CancellationException) {
            throw error
        } catch (_: Throwable) {
            call.validationFailure("file", "Form upload tidak valid")
            return@post
        }

        if (tooLarge) {
            call.respondError(DomainError.PayloadTooLarge("Ukuran gambar maksimal 8 MB."))
            return@post
        }
        val fileBytes = bytes
        if (fileBytes == null || fileBytes.isEmpty()) {
            call.validationFailure("file", "File gambar wajib diunggah")
            return@post
        }
        when (
            val outcome = api.background.saveImage(
                bytes = fileBytes,
                adminId = call.authPrincipal().admin.id,
                ip = call.clientIp(),
            )
        ) {
            is Outcome.Failure -> call.respondError(outcome.error)
            is Outcome.Success -> call.respond(outcome.value.toDto())
        }
    }

    delete("/display/background/image") {
        when (
            val outcome = api.background.deleteImage(
                adminId = call.authPrincipal().admin.id,
                ip = call.clientIp(),
            )
        ) {
            is Outcome.Failure -> call.respondError(outcome.error)
            is Outcome.Success -> call.respond(outcome.value.toDto())
        }
    }

    get("/display/background/image") {
        val background = api.background.get()
        val path = background.imagePath
        if (path == null) {
            call.respondError(DomainError.NotFound("Background gambar belum tersedia"))
            return@get
        }
        val file = File(path)
        if (!file.isFile) {
            call.respondError(DomainError.NotFound("Background gambar belum tersedia"))
            return@get
        }
        val version = background.imageVersion?.toString() ?: "0"
        call.response.header(HttpHeaders.CacheControl, "public, max-age=31536000, immutable")
        call.response.header(HttpHeaders.ETag, "\"bg-$version\"")
        call.respondBytes(file.readBytes(), ContentType.Image.JPEG)
    }

    put("/display/config") {
        val body = call.receiveJson<DisplayConfigRequest>() ?: return@put
        val configs = body.configs.map { dto ->
            runCatching { dto.toDomain() }.getOrElse {
                call.validationFailure("configs", it.message ?: "Konfigurasi slide tidak valid")
                return@put
            }
        }
        when (
            val outcome = api.display.updateAll(
                configs,
                adminId = call.authPrincipal().admin.id,
                ip = call.clientIp(),
            )
        ) {
            is Outcome.Failure -> call.respondError(outcome.error)
            is Outcome.Success -> call.respond(outcome.value.map { it.toDto() })
        }
    }
}

private fun validateCountdownCopy(
    prefix: String,
    copy: CountdownCopy,
): Pair<String, String>? {
    if (copy.title.length > CountdownWordingLimits.MAX_TITLE) {
        return "$prefix.title" to "Judul maksimal ${CountdownWordingLimits.MAX_TITLE} karakter"
    }
    if (copy.body.length > CountdownWordingLimits.MAX_BODY) {
        return "$prefix.body" to "Isi maksimal ${CountdownWordingLimits.MAX_BODY} karakter"
    }
    if (copy.source.length > CountdownWordingLimits.MAX_SOURCE) {
        return "$prefix.source" to "Sumber maksimal ${CountdownWordingLimits.MAX_SOURCE} karakter"
    }
    if (copy.title.contains('\n') || copy.source.contains('\n')) {
        return "$prefix" to "Judul dan sumber harus satu baris"
    }
    if (copy.title.any { it.code < 0x20 } ||
        copy.source.any { it.code < 0x20 } ||
        copy.body.any { it.code < 0x20 && it != '\n' }
    ) {
        return "$prefix" to "Teks mengandung karakter yang tidak didukung"
    }
    return null
}

private suspend fun loadLowPower(api: SmmsApi): LowPowerConfig {
    val enabled = api.settings.get(AppSettingKeys.DISPLAY_LOW_POWER_ENABLED)
        ?.toBooleanStrictOrNull() ?: false
    val start = DtoParsing.time(
        api.settings.get(AppSettingKeys.DISPLAY_LOW_POWER_START) ?: "00:00",
    ) ?: LocalTime.MIDNIGHT
    val duration = api.settings.get(AppSettingKeys.DISPLAY_LOW_POWER_DURATION_MINUTES)
        ?.toIntOrNull()
        ?.coerceIn(LowPowerConfig.MIN_DURATION_MINUTES, LowPowerConfig.MAX_DURATION_MINUTES)
        ?: LowPowerConfig.DEFAULT_DURATION_MINUTES
    val dim = api.settings.get(AppSettingKeys.DISPLAY_LOW_POWER_DIM_PERCENT)
        ?.toIntOrNull()
        ?.coerceIn(0, LowPowerConfig.MAX_DIM_PERCENT)
        ?: LowPowerConfig.DEFAULT_DIM_PERCENT
    return LowPowerConfig(
        enabled = enabled,
        start = start,
        durationMinutes = duration,
        dimPercent = dim,
    )
}
