package com.alhikmah.smms.server.routes

import com.alhikmah.smms.domain.Outcome
import com.alhikmah.smms.server.SmmsApi
import com.alhikmah.smms.server.authPrincipal
import com.alhikmah.smms.server.clientIp
import com.alhikmah.smms.server.dto.SyncApplyResponse
import com.alhikmah.smms.server.dto.SyncApproveRequest
import com.alhikmah.smms.server.dto.SyncCandidateDto
import com.alhikmah.smms.server.dto.SyncCitiesRequest
import com.alhikmah.smms.server.dto.SyncConfigDto
import com.alhikmah.smms.server.dto.SyncConfigRequest
import com.alhikmah.smms.server.dto.SyncFetchRequest
import com.alhikmah.smms.server.dto.SyncFetchResponse
import com.alhikmah.smms.server.dto.SyncPreviewDto
import com.alhikmah.smms.server.dto.SyncRejectRequest
import com.alhikmah.smms.server.dto.SyncStatusDto
import com.alhikmah.smms.server.dto.SyncStringsDto
import com.alhikmah.smms.server.dto.toDto
import com.alhikmah.smms.server.dto.toModel
import com.alhikmah.smms.server.receiveJson
import com.alhikmah.smms.server.respondError
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.call
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.put

fun Route.syncRoutes(api: SmmsApi) {
    get("/sync/status") {
        call.respond(api.sync.status().toDto())
    }

    get("/sync/config") {
        call.respond(api.sync.config().toDto())
    }

    put("/sync/config") {
        val body = call.receiveJson<SyncConfigRequest>() ?: return@put
        when (
            val outcome = api.sync.saveConfig(
                config = body.toModel(),
                acceptSource = body.acceptSource,
                adminId = call.authPrincipal().admin.id,
                ip = call.clientIp(),
            )
        ) {
            is Outcome.Failure -> call.respondError(outcome.error)
            is Outcome.Success -> call.respond(outcome.value.toDto())
        }
    }

    get("/sync/equran/provinces") {
        when (val outcome = api.sync.provinces()) {
            is Outcome.Failure -> call.respondError(outcome.error)
            is Outcome.Success -> call.respond(SyncStringsDto(outcome.value))
        }
    }

    post("/sync/equran/kabkota") {
        val body = call.receiveJson<SyncCitiesRequest>() ?: return@post
        when (val outcome = api.sync.cities(body.province)) {
            is Outcome.Failure -> call.respondError(outcome.error)
            is Outcome.Success -> call.respond(SyncStringsDto(outcome.value))
        }
    }

    post("/sync/schedules") {
        val body = call.receiveJson<SyncFetchRequest>() ?: return@post
        when (
            val outcome = api.sync.fetchAndStage(
                forceRefresh = body.forceRefresh,
                monthsAhead = body.monthsAhead,
                adminId = call.authPrincipal().admin.id,
                ip = call.clientIp(),
            )
        ) {
            is Outcome.Failure -> call.respondError(outcome.error)
            is Outcome.Success -> {
                val value = outcome.value
                call.respond(
                    SyncFetchResponse(
                        months = value.months,
                        newCount = value.newCount,
                        updateCount = value.updateCount,
                        conflictCount = value.conflictCount,
                        pendingCount = value.pendingCount,
                        usedCacheCount = value.usedCacheCount,
                    ),
                )
            }
        }
    }

    get("/sync/preview") {
        call.respond(
            SyncPreviewDto(
                api.sync.preview().map { it.toDto() },
            ),
        )
    }

    post("/sync/approve") {
        val body = call.receiveJson<SyncApproveRequest>() ?: return@post
        when (
            val outcome = api.sync.approve(
                candidateIds = body.candidateIds,
                confirmConflicts = body.confirmConflicts,
                adminId = call.authPrincipal().admin.id,
                ip = call.clientIp(),
            )
        ) {
            is Outcome.Failure -> call.respondError(outcome.error)
            is Outcome.Success -> call.respond(
                SyncApplyResponse(
                    applied = outcome.value.applied,
                    pending = outcome.value.pending,
                ),
            )
        }
    }

    post("/sync/reject") {
        val body = call.receiveJson<SyncRejectRequest>() ?: return@post
        when (
            val outcome = api.sync.reject(
                candidateIds = body.candidateIds,
                adminId = call.authPrincipal().admin.id,
                ip = call.clientIp(),
            )
        ) {
            is Outcome.Failure -> call.respondError(outcome.error)
            is Outcome.Success -> call.respond(HttpStatusCode.NoContent)
        }
    }
}
