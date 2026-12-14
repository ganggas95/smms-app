package com.alhikmah.smms.server.routes

import com.alhikmah.smms.domain.DomainError
import com.alhikmah.smms.domain.Outcome
import com.alhikmah.smms.domain.model.AudioEvent
import com.alhikmah.smms.domain.media.AudioPreviewStartResult
import com.alhikmah.smms.domain.model.AudioPriorityEvent
import com.alhikmah.smms.domain.model.InspirationItem
import com.alhikmah.smms.domain.model.MediaCategory
import com.alhikmah.smms.domain.model.MediaKind
import com.alhikmah.smms.domain.model.MediaPresentation
import com.alhikmah.smms.domain.model.MediaSlide
import com.alhikmah.smms.domain.model.MediaSourceType
import com.alhikmah.smms.server.SmmsApi
import com.alhikmah.smms.server.authPrincipal
import com.alhikmah.smms.server.clientIp
import com.alhikmah.smms.server.dto.AudioEventDto
import com.alhikmah.smms.server.dto.AudioEventsDto
import com.alhikmah.smms.server.dto.AudioMarkersDto
import com.alhikmah.smms.server.dto.AudioPreviewStateDto
import com.alhikmah.smms.server.dto.AudioPriorityEventsDto
import com.alhikmah.smms.server.dto.InspirationDto
import com.alhikmah.smms.server.dto.InspirationListDto
import com.alhikmah.smms.server.dto.InspirationRequest
import com.alhikmah.smms.server.dto.MediaAssetDto
import com.alhikmah.smms.server.dto.MediaAssetListDto
import com.alhikmah.smms.server.dto.MediaSlideDto
import com.alhikmah.smms.server.dto.MediaSlideListDto
import com.alhikmah.smms.server.dto.MediaSlideRequest
import com.alhikmah.smms.server.dto.toDomain
import com.alhikmah.smms.server.dto.toDto
import com.alhikmah.smms.server.receiveJson
import com.alhikmah.smms.server.respondError
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.PartData
import io.ktor.server.application.call
import io.ktor.server.request.contentLength
import io.ktor.server.request.receiveMultipart
import io.ktor.server.response.header
import io.ktor.server.response.respond
import io.ktor.server.response.respondBytes
import io.ktor.server.routing.Route
import io.ktor.server.routing.delete
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.put
import io.ktor.utils.io.readRemaining
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.io.readByteArray

private const val MAX_ASSET_UPLOAD = 129L * 1024 * 1024

fun Route.contentRoutes(api: SmmsApi) {
    get("/inspirations") {
        val activeOnly = call.request.queryParameters["active"]?.toBooleanStrictOrNull() ?: false
        val items = if (activeOnly) {
            api.inspirations.observeActive().first()
        } else {
            api.inspirations.observeAll().first()
        }
        call.respond(InspirationListDto(items.map { it.toDto() }))
    }

    post("/inspirations") {
        val body = call.receiveJson<InspirationRequest>() ?: return@post
        val item = body.toDomain("")
        when (
            val outcome = api.inspirations.create(
                item,
                adminId = call.authPrincipal().admin.id,
                ip = call.clientIp(),
            )
        ) {
            is Outcome.Failure -> call.respondError(outcome.error)
            is Outcome.Success -> call.respond(HttpStatusCode.Created, outcome.value.toDto())
        }
    }

    put("/inspirations/{id}") {
        val id = call.parameters["id"] ?: run {
            call.respondError(DomainError.Validation("id", "ID wajib diisi"))
            return@put
        }
        val body = call.receiveJson<InspirationRequest>() ?: return@put
        when (
            val outcome = api.inspirations.update(
                body.toDomain(id),
                adminId = call.authPrincipal().admin.id,
                ip = call.clientIp(),
            )
        ) {
            is Outcome.Failure -> call.respondError(outcome.error)
            is Outcome.Success -> call.respond(outcome.value.toDto())
        }
    }

    delete("/inspirations/{id}") {
        val id = call.parameters["id"] ?: run {
            call.respondError(DomainError.Validation("id", "ID wajib diisi"))
            return@delete
        }
        when (
            val outcome = api.inspirations.delete(
                id,
                adminId = call.authPrincipal().admin.id,
                ip = call.clientIp(),
            )
        ) {
            is Outcome.Failure -> call.respondError(outcome.error)
            is Outcome.Success -> call.respond(HttpStatusCode.NoContent)
        }
    }

    get("/media/assets") {
        val kind = call.request.queryParameters["kind"]?.let { MediaKind.fromId(it) }
        val assets = api.media.getAssets().filter { kind == null || it.kind == kind }
        call.respond(MediaAssetListDto(assets.map { it.toDto() }))
    }

    post("/media/assets") {
        val contentLength = call.request.contentLength()
        if (contentLength != null && contentLength > MAX_ASSET_UPLOAD) {
            call.respondError(DomainError.PayloadTooLarge("Ukuran media maksimal 128 MB."))
            return@post
        }
        val multipart = try {
            call.receiveMultipart()
        } catch (error: CancellationException) {
            throw error
        } catch (_: Throwable) {
            call.respondError(DomainError.Validation("file", "Form upload tidak valid"))
            return@post
        }
        var kind: MediaKind? = null
        var category: MediaCategory? = null
        var title = ""
        var bytes: ByteArray? = null
        var extension = "bin"
        var tooLarge = false
        try {
            var part = multipart.readPart()
            while (part != null) {
                when (part) {
                    is PartData.FileItem -> if (bytes == null) {
                        val name = part.originalFileName.orEmpty()
                        extension = name.substringAfterLast('.', "bin")
                        val source = part.provider().readRemaining(MAX_ASSET_UPLOAD + 1L)
                        val data = source.readByteArray()
                        source.close()
                        if (data.size > MAX_ASSET_UPLOAD) tooLarge = true else bytes = data
                    }
                    is PartData.FormItem -> when (part.name) {
                        "kind" -> kind = MediaKind.fromId(part.value)
                        "category" -> category = MediaCategory.fromId(part.value)
                        "title" -> title = part.value
                    }
                    else -> Unit
                }
                part.dispose()
                part = multipart.readPart()
            }
        } catch (error: CancellationException) {
            throw error
        } catch (_: Throwable) {
            call.respondError(DomainError.Validation("file", "Form upload tidak valid"))
            return@post
        }
        if (tooLarge) {
            call.respondError(DomainError.PayloadTooLarge("Ukuran media maksimal 128 MB."))
            return@post
        }
        val selectedKind = kind ?: run {
            call.respondError(DomainError.Validation("kind", "Jenis media wajib diisi"))
            return@post
        }
        val data = bytes ?: run {
            call.respondError(DomainError.Validation("file", "File media wajib diunggah"))
            return@post
        }
        when (
            val outcome = api.media.createAsset(
                kind = selectedKind,
                category = category,
                title = title,
                extension = extension,
                bytes = data,
                adminId = call.authPrincipal().admin.id,
                ip = call.clientIp(),
            )
        ) {
            is Outcome.Failure -> call.respondError(outcome.error)
            is Outcome.Success -> call.respond(HttpStatusCode.Created, outcome.value.toDto())
        }
    }

    delete("/media/assets/{id}") {
        val id = call.parameters["id"] ?: run {
            call.respondError(DomainError.Validation("id", "ID wajib diisi"))
            return@delete
        }
        when (
            val outcome = api.media.deleteAsset(
                id,
                adminId = call.authPrincipal().admin.id,
                ip = call.clientIp(),
            )
        ) {
            is Outcome.Failure -> call.respondError(outcome.error)
            is Outcome.Success -> call.respond(HttpStatusCode.NoContent)
        }
    }

    get("/media/assets/{id}/stream") {
        val id = call.parameters["id"] ?: run {
            call.respondError(DomainError.Validation("id", "ID wajib diisi"))
            return@get
        }
        val asset = api.media.getAsset(id) ?: run {
            call.respondError(DomainError.NotFound("Media tidak ditemukan"))
            return@get
        }
        val file = asset.filePath?.let(::File)
        if (file == null || !file.isFile) {
            call.respondError(DomainError.NotFound("File media tidak ditemukan"))
            return@get
        }
        val contentType = ContentType.parse(asset.mimeType ?: "application/octet-stream")
        val range = call.request.headers[HttpHeaders.Range]
        if (range == null) {
            call.response.header(HttpHeaders.AcceptRanges, "bytes")
            call.respondBytes(file.readBytes(), contentType)
        } else {
            val match = Regex("^bytes=(\\d+)-(\\d*)$").find(range)
            if (match == null) {
                call.respond(HttpStatusCode.RequestedRangeNotSatisfiable)
                return@get
            }
            val start = match.groupValues[1].toLongOrNull() ?: 0L
            val bytes = file.readBytes()
            val end = match.groupValues[2].toLongOrNull()?.coerceAtMost(bytes.size - 1L)
                ?: (bytes.size - 1L)
            if (start !in 0 until bytes.size || end < start) {
                call.respond(HttpStatusCode.RequestedRangeNotSatisfiable)
                return@get
            }
            val slice = bytes.copyOfRange(start.toInt(), (end + 1).toInt())
            call.response.header(HttpHeaders.AcceptRanges, "bytes")
            call.response.header(HttpHeaders.ContentRange, "bytes $start-$end/${bytes.size}")
            call.respondBytes(slice, contentType, HttpStatusCode.PartialContent)
        }
    }

    post("/media/assets/{id}/play-on-tv") {
        val id = call.parameters["id"] ?: run {
            call.respondError(DomainError.Validation("id", "ID wajib diisi"))
            return@post
        }
        val asset = api.media.getAsset(id) ?: run {
            call.respondError(DomainError.NotFound("Media tidak ditemukan"))
            return@post
        }
        if (asset.kind != MediaKind.AUDIO) {
            call.respondError(DomainError.Validation("kind", "Hanya file audio yang dapat diputar di TV"))
            return@post
        }
        val hasSource = when (asset.sourceType) {
            MediaSourceType.FILE -> asset.filePath?.let { File(it).isFile } == true
            MediaSourceType.URL ->
                asset.url?.startsWith("http://") == true || asset.url?.startsWith("https://") == true
            MediaSourceType.YOUTUBE -> false
        }
        if (!hasSource) {
            call.respondError(DomainError.NotFound("Sumber audio tidak ditemukan"))
            return@post
        }
        when (api.audioPreview.play(asset)) {
            AudioPreviewStartResult.STARTED -> {
                api.audit.record(
                    adminId = call.authPrincipal().admin.id,
                    action = "AUDIO_PREVIEW_TV_START",
                    entityType = "audio_preview",
                    entityId = asset.id,
                    summary = mapOf(
                        "assetId" to asset.id,
                        "title" to asset.title,
                        "sourceType" to asset.sourceType.id,
                    ),
                    ip = call.clientIp(),
                )
                call.respond(HttpStatusCode.Accepted, api.audioPreview.state.value.toDto())
            }

            AudioPreviewStartResult.SCHEDULED_AUDIO_ACTIVE -> call.respondError(
                DomainError.Conflict(
                    "Audio terjadwal sedang aktif. Tunggu sampai audio tersebut selesai.",
                ),
            )

            AudioPreviewStartResult.UNAVAILABLE -> call.respondError(
                DomainError.ProviderUnavailable("Pemutar audio TV belum siap."),
            )
        }
    }

    get("/media/audio-preview") {
        call.respond(api.audioPreview.state.value.toDto())
    }

    delete("/media/audio-preview") {
        val previous = api.audioPreview.state.value
        api.audioPreview.stop()
        api.audit.record(
            adminId = call.authPrincipal().admin.id,
            action = "AUDIO_PREVIEW_TV_STOP",
            entityType = "audio_preview",
            entityId = previous.assetId,
            summary = mapOf(
                "assetId" to previous.assetId,
                "title" to previous.title,
            ),
            ip = call.clientIp(),
        )
        call.respond(HttpStatusCode.NoContent)
    }

    get("/audio-markers") {
        call.respond(AudioMarkersDto(api.media.getAudioMarkers().map { it.toDto() }))
    }

    put("/audio-markers") {
        val body = call.receiveJson<AudioMarkersDto>() ?: return@put
        val markers = body.markers.mapNotNull { dto ->
            runCatching { dto.toDomain() }.getOrNull()
        }
        if (markers.size != body.markers.size) {
            call.respondError(DomainError.Validation("markers", "Slot penanda audio tidak dikenal"))
            return@put
        }
        when (
            val outcome = api.media.replaceAudioMarkers(
                markers,
                adminId = call.authPrincipal().admin.id,
                ip = call.clientIp(),
            )
        ) {
            is Outcome.Failure -> call.respondError(outcome.error)
            is Outcome.Success -> call.respond(AudioMarkersDto(outcome.value.map { it.toDto() }))
        }
    }

    get("/audio-events") {
        val events = api.media.getAudioEvents().map { it.toDto() }
        call.respond(AudioEventsDto(events))
    }

    put("/audio-events") {
        val body = call.receiveJson<AudioEventsDto>() ?: return@put
        val events = body.events.mapNotNull { dto ->
            com.alhikmah.smms.domain.model.PrayerName.fromId(dto.prayer)?.let { prayer ->
                AudioEvent(
                    prayer = prayer,
                    assetId = dto.assetId,
                    leadMinutes = dto.leadMinutes,
                    loop = dto.loop,
                    enabled = dto.enabled,
                    assetIds = dto.assetIds.ifEmpty { listOfNotNull(dto.assetId) },
                )
            }
        }
        if (events.size != body.events.size) {
            call.respondError(DomainError.Validation("prayer", "Nama shalat tidak dikenal"))
            return@put
        }
        when (
            val outcome = api.media.replaceAudioEvents(
                events,
                adminId = call.authPrincipal().admin.id,
                ip = call.clientIp(),
            )
        ) {
            is Outcome.Failure -> call.respondError(outcome.error)
            is Outcome.Success -> call.respond(AudioEventsDto(outcome.value.map { it.toDto() }))
        }
    }

    get("/audio-priority-events") {
        val events = api.media.getAudioPriorityEvents().map { it.toDto() }
        call.respond(AudioPriorityEventsDto(events))
    }

    put("/audio-priority-events") {
        val body = call.receiveJson<AudioPriorityEventsDto>() ?: return@put
        val events = body.events.mapNotNull { dto ->
            com.alhikmah.smms.domain.model.PrayerName.fromId(dto.prayer)?.let { prayer ->
                AudioPriorityEvent(
                    prayer = prayer,
                    assetId = dto.assetId,
                    leadMinutes = dto.leadMinutes,
                    loop = dto.loop,
                    enabled = dto.enabled,
                    assetIds = dto.assetIds.ifEmpty { listOfNotNull(dto.assetId) },
                )
            }
        }
        if (events.size != body.events.size) {
            call.respondError(DomainError.Validation("prayer", "Nama shalat tidak dikenal"))
            return@put
        }
        when (
            val outcome = api.media.replaceAudioPriorityEvents(
                events,
                adminId = call.authPrincipal().admin.id,
                ip = call.clientIp(),
            )
        ) {
            is Outcome.Failure -> call.respondError(outcome.error)
            is Outcome.Success -> call.respond(AudioPriorityEventsDto(outcome.value.map { it.toDto() }))
        }
    }

    get("/media-slides") {
        call.respond(MediaSlideListDto(api.media.getMediaSlides().map { it.toDto() }))
    }

    post("/media-slides") {
        val body = call.receiveJson<MediaSlideRequest>() ?: return@post
        val slide = runCatching { body.toDomain("") }.getOrElse {
            call.respondError(DomainError.Validation("body", it.message ?: "Slide media tidak valid"))
            return@post
        }
        when (
            val outcome = api.media.saveMediaSlide(
                slide,
                adminId = call.authPrincipal().admin.id,
                ip = call.clientIp(),
            )
        ) {
            is Outcome.Failure -> call.respondError(outcome.error)
            is Outcome.Success -> call.respond(HttpStatusCode.Created, outcome.value.toDto())
        }
    }

    put("/media-slides/{id}") {
        val id = call.parameters["id"] ?: run {
            call.respondError(DomainError.Validation("id", "ID wajib diisi"))
            return@put
        }
        val body = call.receiveJson<MediaSlideRequest>() ?: return@put
        val slide = runCatching { body.toDomain(id) }.getOrElse {
            call.respondError(DomainError.Validation("body", it.message ?: "Slide media tidak valid"))
            return@put
        }
        when (
            val outcome = api.media.saveMediaSlide(
                slide,
                adminId = call.authPrincipal().admin.id,
                ip = call.clientIp(),
            )
        ) {
            is Outcome.Failure -> call.respondError(outcome.error)
            is Outcome.Success -> call.respond(outcome.value.toDto())
        }
    }

    delete("/media-slides/{id}") {
        val id = call.parameters["id"] ?: run {
            call.respondError(DomainError.Validation("id", "ID wajib diisi"))
            return@delete
        }
        when (
            val outcome = api.media.deleteMediaSlide(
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

private fun InspirationRequest.toDomain(id: String): InspirationItem =
    InspirationItem(
        id = id,
        category = com.alhikmah.smms.domain.model.InspirationCategory.fromId(category)
            ?: com.alhikmah.smms.domain.model.InspirationCategory.QUOTE,
        arabicText = arabicText,
        text = text,
        source = source,
        sortOrder = sortOrder,
        isActive = isActive,
        fridayOnly = fridayOnly,
        ramadhanOnly = ramadhanOnly,
    )

private fun MediaSlideRequest.toDomain(id: String): MediaSlide =
    MediaSlide(
        id = id,
        title = title,
        sourceType = MediaSourceType.fromId(sourceType)
            ?: throw IllegalArgumentException("Jenis sumber media tidak valid"),
        url = url,
        assetId = assetId,
        presentation = MediaPresentation.fromId(presentation) ?: MediaPresentation.ROTATION,
        durationSeconds = durationSeconds,
        activeFrom = activeFrom,
        activeUntil = activeUntil,
        priority = priority,
        enabled = enabled,
    )

private fun com.alhikmah.smms.domain.media.AudioPreviewState.toDto(): AudioPreviewStateDto =
    AudioPreviewStateDto(
        state = if (isActive) "PLAYING" else "IDLE",
        assetId = assetId,
        title = title,
        startedAt = startedAt,
        message = error,
    )
