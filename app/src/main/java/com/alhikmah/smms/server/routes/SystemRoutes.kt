package com.alhikmah.smms.server.routes

import com.alhikmah.smms.domain.DomainError
import com.alhikmah.smms.domain.Outcome
import com.alhikmah.smms.domain.time.TimeInfo
import com.alhikmah.smms.domain.time.TimeTrust
import com.alhikmah.smms.domain.model.DisplayResolution
import com.alhikmah.smms.server.SmmsApi
import com.alhikmah.smms.server.authPrincipal
import com.alhikmah.smms.server.clientIp
import com.alhikmah.smms.server.dto.AuditPageDto
import com.alhikmah.smms.server.dto.ManualTimeRequest
import com.alhikmah.smms.server.dto.NetworkDto
import com.alhikmah.smms.server.dto.SystemStatusDto
import com.alhikmah.smms.server.dto.TimeSyncResultDto
import com.alhikmah.smms.server.dto.VersionDto
import com.alhikmah.smms.server.dto.toDto
import com.alhikmah.smms.server.receiveJson
import com.alhikmah.smms.server.respondError
import io.ktor.http.ContentType
import io.ktor.server.application.call
import io.ktor.server.response.respond
import io.ktor.server.response.respondBytes
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import kotlinx.coroutines.flow.first

fun Route.systemRoutes(api: SmmsApi) {
    get("/system/status") {
        val dbHealthy = runCatching { api.settings.get("setup.completed") != null }
            .getOrDefault(false)
        val setupCompleted = runCatching { api.settings.isSetupCompleted() }
            .getOrDefault(false)
        val timeInfo = api.clock.timeInfo
        call.respond(
            SystemStatusDto(
                version = api.version,
                uptimeSeconds = (api.uptimeMillis() / 1000).coerceAtLeast(0),
                serverPort = api.networkPort(),
                databaseHealthy = dbHealthy,
                setupCompleted = setupCompleted,
                lastBackupAt = api.settings.get(com.alhikmah.smms.domain.settings.AppSettingKeys.BACKUP_LAST_CREATED_AT)?.toLongOrNull(),
                lastSyncAt = api.settings.get("sync.last_success_at")?.toLongOrNull(),
                clockWarning = timeInfo.trust == TimeTrust.INVALID,
                timeTrust = timeInfo.trust.name,
                timeSource = timeInfo.sourceDetail ?: timeInfo.source.name,
                lastTimeSyncAt = timeInfo.lastSyncEpochMillis,
                timeSyncError = timeInfo.lastError,
                deviceNow = api.clock.nowMillis(),
                homeLauncher = api.homeLauncher(),
            ),
        )
    }

    get("/system/network") {
        call.respond(
            NetworkDto(
                url = api.networkUrl(),
                ip = api.networkIp(),
                port = api.networkPort(),
                connected = api.networkConnected(),
            ),
        )
    }

    get("/system/version") {
        call.respond(VersionDto(version = api.version))
    }

    get("/system/display") {
        val resolution = api.tvResolution() ?: DisplayResolution.UNKNOWN
        call.respond(resolution.toDto())
    }

    get("/system/qr.png") {
        val url = api.networkUrl()
        val png = url?.let { api.qrPng(it) }
        if (png == null) {
            call.respondError(DomainError.Conflict("Alamat LAN belum tersedia"))
        } else {
            call.respondBytes(png, ContentType.Image.PNG)
        }
    }

    post("/system/time/sync") {
        val timeSync = api.timeSync
        if (timeSync == null) {
            call.respondError(DomainError.Conflict("Sinkronisasi waktu tidak tersedia"))
            return@post
        }
        when (val result = timeSync.syncNow(force = true)) {
            is Outcome.Failure -> call.respondError(result.error)
            is Outcome.Success -> call.respond(
                result.value.toSyncResult(api.clock.nowMillis()),
            )
        }
    }

    post("/system/time") {
        val timeSync = api.timeSync
        if (timeSync == null) {
            call.respondError(DomainError.Conflict("Sinkronisasi waktu tidak tersedia"))
            return@post
        }
        val body = call.receiveJson<ManualTimeRequest>() ?: return@post
        val principal = call.authPrincipal()
        when (
            val result = timeSync.applyManualTime(
                epochMillis = body.epochMillis,
                adminId = principal.admin.id,
                ip = call.clientIp(),
            )
        ) {
            is Outcome.Failure -> call.respondError(result.error)
            is Outcome.Success -> call.respond(
                result.value.toSyncResult(api.clock.nowMillis()),
            )
        }
    }

    get("/audit-logs") {
        val limit = (call.request.queryParameters["limit"]?.toIntOrNull() ?: 50).coerceIn(1, 200)
        val offset = (call.request.queryParameters["offset"]?.toIntOrNull() ?: 0).coerceAtLeast(0)
        val type = call.request.queryParameters["type"]
        val all = api.audit.observePage(limit, offset).first()
        val items = if (type.isNullOrBlank()) all else all.filter { it.entityType == type }
        call.respond(
            AuditPageDto(
                items = items.map { it.toDto() },
                total = api.audit.count(),
                limit = limit,
                offset = offset,
            ),
        )
    }
}

private fun TimeInfo.toSyncResult(deviceNow: Long): TimeSyncResultDto = TimeSyncResultDto(
    trust = trust.name,
    source = sourceDetail ?: source.name,
    deviceNow = deviceNow,
    lastSyncAt = lastSyncEpochMillis,
    error = lastError,
)
