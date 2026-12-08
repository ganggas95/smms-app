package com.alhikmah.smms.server.routes

import com.alhikmah.smms.domain.DomainError
import com.alhikmah.smms.domain.Outcome
import com.alhikmah.smms.server.SmmsApi
import com.alhikmah.smms.server.authPrincipal
import com.alhikmah.smms.server.clientIp
import com.alhikmah.smms.server.dto.RamadhanConfigDto
import com.alhikmah.smms.server.dto.RamadhanOfficerListDto
import com.alhikmah.smms.server.dto.RamadhanOfficersRequest
import com.alhikmah.smms.server.dto.toDomain
import com.alhikmah.smms.server.dto.toDto
import com.alhikmah.smms.server.dto.toPair
import com.alhikmah.smms.server.receiveJson
import com.alhikmah.smms.server.respondError
import io.ktor.server.application.call
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.put

fun Route.ramadhanRoutes(api: SmmsApi) {
    get("/ramadhan/config") {
        call.respond(api.ramadhan.getConfig().toDto())
    }

    put("/ramadhan/config") {
        val body = call.receiveJson<RamadhanConfigDto>() ?: return@put
        val config = runCatching { body.toDomain() }.getOrElse {
            call.respondError(DomainError.Validation("body", it.message ?: "Konfigurasi Ramadhan tidak valid"))
            return@put
        }
        when (
            val outcome = api.ramadhan.updateConfig(
                config,
                adminId = call.authPrincipal().admin.id,
                ip = call.clientIp(),
            )
        ) {
            is Outcome.Failure -> call.respondError(outcome.error)
            is Outcome.Success -> call.respond(outcome.value.toDto())
        }
    }

    get("/ramadhan/officers") {
        val items = api.ramadhan.getOfficers().map { it.toDto() }
        call.respond(RamadhanOfficerListDto(items))
    }

    put("/ramadhan/officers") {
        val body = call.receiveJson<RamadhanOfficersRequest>() ?: return@put
        val pairs = runCatching { body.assignments.map { it.toPair() } }.getOrElse {
            call.respondError(DomainError.Validation("assignments", it.message ?: "Petugas tidak valid"))
            return@put
        }
        if (pairs.map { it.first }.distinct().size != pairs.size) {
            call.respondError(
                DomainError.Validation("assignments", "Setiap malam hanya boleh punya satu petugas per peran."),
            )
            return@put
        }
        when (
            val outcome = api.ramadhan.replaceOfficers(
                pairs.toMap(),
                adminId = call.authPrincipal().admin.id,
                ip = call.clientIp(),
            )
        ) {
            is Outcome.Failure -> call.respondError(outcome.error)
            is Outcome.Success -> call.respond(
                RamadhanOfficerListDto(outcome.value.map { it.toDto() }),
            )
        }
    }
}
