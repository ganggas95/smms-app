package com.alhikmah.smms.server.routes

import com.alhikmah.smms.domain.DomainError
import com.alhikmah.smms.domain.Outcome
import com.alhikmah.smms.server.SmmsApi
import com.alhikmah.smms.server.authPrincipal
import com.alhikmah.smms.server.clientIp
import com.alhikmah.smms.server.dto.BackupCreateRequest
import com.alhikmah.smms.server.dto.BackupListDto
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
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.utils.io.readRemaining
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.io.readByteArray

private const val MAX_BACKUP_UPLOAD_BYTES = 513L * 1024 * 1024

fun Route.backupRoutes(api: SmmsApi) {
    post("/backup") {
        val body = call.receiveJson<BackupCreateRequest>() ?: return@post
        when (
            val outcome = api.backup.create(
                passphrase = body.passphrase?.takeIf { it.isNotBlank() },
                adminId = call.authPrincipal().admin.id,
                ip = call.clientIp(),
            )
        ) {
            is Outcome.Failure -> call.respondError(outcome.error)
            is Outcome.Success -> call.respond(HttpStatusCode.Created, outcome.value.toDto())
        }
    }

    get("/backup/list") {
        call.respond(BackupListDto(api.backup.list().map { it.toDto() }))
    }

    get("/backup/download/{name}") {
        val name = call.parameters["name"] ?: run {
            call.respondError(DomainError.Validation("name", "Nama backup wajib diisi"))
            return@get
        }
        val file = api.backup.file(name)
        if (file == null || !file.isFile) {
            call.respondError(DomainError.NotFound("Backup tidak ditemukan"))
            return@get
        }
        call.response.header(
            HttpHeaders.ContentDisposition,
            "attachment; filename=\"${file.name}\"",
        )
        call.respondBytes(file.readBytes(), ContentType.Application.OctetStream)
    }

    post("/backup/restore") {
        val contentLength = call.request.contentLength()
        if (contentLength != null && contentLength > MAX_BACKUP_UPLOAD_BYTES) {
            call.respondError(DomainError.PayloadTooLarge("Ukuran upload maksimal 512 MB."))
            return@post
        }
        val multipart = try {
            call.receiveMultipart()
        } catch (error: CancellationException) {
            throw error
        } catch (_: Throwable) {
            call.respondError(DomainError.Validation("file", "Form restore tidak valid"))
            return@post
        }

        var bytes: ByteArray? = null
        var passphrase: String? = null
        var tooLarge = false
        try {
            var part = multipart.readPart()
            while (part != null) {
                when (part) {
                    is PartData.FileItem -> if (bytes == null) {
                        val source = part.provider().readRemaining(MAX_BACKUP_UPLOAD_BYTES + 1L)
                        val data = source.readByteArray()
                        source.close()
                        if (data.size.toLong() > MAX_BACKUP_UPLOAD_BYTES) {
                            tooLarge = true
                        } else {
                            bytes = data
                        }
                    }
                    is PartData.FormItem -> if (part.name == "passphrase") {
                        passphrase = part.value
                    }
                    else -> Unit
                }
                part.dispose()
                part = multipart.readPart()
            }
        } catch (error: CancellationException) {
            throw error
        } catch (_: Throwable) {
            call.respondError(DomainError.Validation("file", "Form restore tidak valid"))
            return@post
        }

        if (tooLarge) {
            call.respondError(DomainError.PayloadTooLarge("Ukuran file backup maksimal 512 MB."))
            return@post
        }
        val fileBytes = bytes
        if (fileBytes == null || fileBytes.isEmpty()) {
            call.respondError(DomainError.Validation("file", "File backup wajib diunggah"))
            return@post
        }
        when (
            val outcome = api.backup.restore(
                bytes = fileBytes,
                passphrase = passphrase?.takeIf { it.isNotBlank() },
                adminId = call.authPrincipal().admin.id,
                ip = call.clientIp(),
            )
        ) {
            is Outcome.Failure -> call.respondError(outcome.error)
            is Outcome.Success -> call.respond(outcome.value.toDto())
        }
    }
}
