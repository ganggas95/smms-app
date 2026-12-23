package com.alhikmah.smms.server.routes

import com.alhikmah.smms.domain.DomainError
import com.alhikmah.smms.domain.Outcome
import com.alhikmah.smms.server.SmmsApi
import com.alhikmah.smms.server.authPrincipal
import com.alhikmah.smms.server.clientIp
import com.alhikmah.smms.server.dto.PengajianListDto
import com.alhikmah.smms.server.dto.PengajianRequest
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

private const val MAX_PENGAJIAN_IMAGE_BYTES = 8 * 1024 * 1024
private const val MAX_PENGAJIAN_UPLOAD_BYTES = 9 * 1024 * 1024L

fun Route.pengajianRoutes(api: SmmsApi) {
    get("/pengajian") {
        val items = api.pengajian.observeAll().first().map { it.toDto() }
        call.respond(PengajianListDto(items))
    }

    post("/pengajian") {
        val body = call.receiveJson<PengajianRequest>() ?: return@post
        val event = runCatching { body.toDomain("") }.getOrElse {
            call.respondError(
                DomainError.Validation("body", it.message ?: "Pengajian tidak valid"),
            )
            return@post
        }
        when (
            val outcome = api.pengajian.create(
                event,
                adminId = call.authPrincipal().admin.id,
                ip = call.clientIp(),
            )
        ) {
            is Outcome.Failure -> call.respondError(outcome.error)
            is Outcome.Success -> call.respond(HttpStatusCode.Created, outcome.value.toDto())
        }
    }

    put("/pengajian/{id}") {
        val id = call.parameters["id"] ?: run {
            call.respondError(DomainError.Validation("id", "ID wajib diisi"))
            return@put
        }
        val body = call.receiveJson<PengajianRequest>() ?: return@put
        val event = runCatching { body.toDomain(id) }.getOrElse {
            call.respondError(
                DomainError.Validation("body", it.message ?: "Pengajian tidak valid"),
            )
            return@put
        }
        when (
            val outcome = api.pengajian.update(
                event,
                adminId = call.authPrincipal().admin.id,
                ip = call.clientIp(),
            )
        ) {
            is Outcome.Failure -> call.respondError(outcome.error)
            is Outcome.Success -> call.respond(outcome.value.toDto())
        }
    }

    delete("/pengajian/{id}") {
        val id = call.parameters["id"] ?: run {
            call.respondError(DomainError.Validation("id", "ID wajib diisi"))
            return@delete
        }
        when (
            val outcome = api.pengajian.delete(
                id,
                adminId = call.authPrincipal().admin.id,
                ip = call.clientIp(),
            )
        ) {
            is Outcome.Failure -> call.respondError(outcome.error)
            is Outcome.Success -> call.respond(HttpStatusCode.NoContent)
        }
    }

    post("/pengajian/{id}/image") {
        val id = call.parameters["id"] ?: run {
            call.respondError(DomainError.Validation("id", "ID wajib diisi"))
            return@post
        }
        val contentLength = call.request.contentLength()
        if (contentLength != null && contentLength > MAX_PENGAJIAN_UPLOAD_BYTES) {
            call.respondError(DomainError.PayloadTooLarge("Ukuran upload maksimal 8 MB."))
            return@post
        }
        val target = api.tvResolution()
        if (target == null || !target.detected) {
            call.respondError(
                DomainError.Conflict(
                    "Resolusi TV belum terdeteksi. Buka aplikasi SMMS di TV sekali agar " +
                        "resolusinya terkirim, lalu unggah banner lagi.",
                ),
            )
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

        var bytes: ByteArray? = null
        var tooLarge = false
        try {
            var part = multipart.readPart()
            while (part != null) {
                if (part is PartData.FileItem && bytes == null) {
                    val source = try {
                        part.provider().readRemaining(MAX_PENGAJIAN_IMAGE_BYTES + 1L)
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
                        if (data.size > MAX_PENGAJIAN_IMAGE_BYTES) {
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
            call.respondError(DomainError.Validation("file", "Form upload tidak valid"))
            return@post
        }

        if (tooLarge) {
            call.respondError(DomainError.PayloadTooLarge("Ukuran gambar maksimal 8 MB."))
            return@post
        }
        val fileBytes = bytes
        if (fileBytes == null || fileBytes.isEmpty()) {
            call.respondError(DomainError.Validation("file", "File gambar wajib diunggah"))
            return@post
        }
        when (
            val outcome = api.pengajian.saveImage(
                id = id,
                bytes = fileBytes,
                target = target,
                adminId = call.authPrincipal().admin.id,
                ip = call.clientIp(),
            )
        ) {
            is Outcome.Failure -> call.respondError(outcome.error)
            is Outcome.Success -> call.respond(outcome.value.toDto())
        }
    }

    delete("/pengajian/{id}/image") {
        val id = call.parameters["id"] ?: run {
            call.respondError(DomainError.Validation("id", "ID wajib diisi"))
            return@delete
        }
        when (
            val outcome = api.pengajian.deleteImage(
                id,
                adminId = call.authPrincipal().admin.id,
                ip = call.clientIp(),
            )
        ) {
            is Outcome.Failure -> call.respondError(outcome.error)
            is Outcome.Success -> call.respond(outcome.value.toDto())
        }
    }

    get("/pengajian/{id}/image") {
        val id = call.parameters["id"] ?: run {
            call.respondError(DomainError.Validation("id", "ID wajib diisi"))
            return@get
        }
        val event = api.pengajian.get(id) ?: run {
            call.respondError(DomainError.NotFound("Pengajian tidak ditemukan"))
            return@get
        }
        val path = event.imagePath
        val file = path?.let(::File)
        if (file == null || !file.isFile) {
            call.respondError(DomainError.NotFound("Banner pengajian belum tersedia"))
            return@get
        }
        val version = event.imageVersion?.toString() ?: "0"
        call.response.header(HttpHeaders.CacheControl, "public, max-age=31536000, immutable")
        call.response.header(HttpHeaders.ETag, "\"pengajian-$id-$version\"")
        call.respondBytes(file.readBytes(), ContentType.Image.JPEG)
    }
}
