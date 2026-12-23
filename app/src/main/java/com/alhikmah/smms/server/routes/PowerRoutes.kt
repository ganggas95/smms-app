package com.alhikmah.smms.server.routes

import com.alhikmah.smms.domain.Outcome
import com.alhikmah.smms.domain.power.PowerConfigUpdate
import com.alhikmah.smms.server.SmmsApi
import com.alhikmah.smms.server.authPrincipal
import com.alhikmah.smms.server.clientIp
import com.alhikmah.smms.server.dto.PowerAutomationConfigDto
import com.alhikmah.smms.server.dto.PowerConfigRequest
import com.alhikmah.smms.server.dto.PowerSwitchRequest
import com.alhikmah.smms.server.dto.toDomain
import com.alhikmah.smms.server.dto.toDto
import com.alhikmah.smms.server.receiveJson
import com.alhikmah.smms.server.respondError
import io.ktor.server.application.call
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.put

fun Route.powerRoutes(api: SmmsApi) {
    get("/power/status") {
        val force = call.request.queryParameters["refresh"] == "1"
        call.respond(api.power.status(force).toDto())
    }

    get("/power/config") {
        call.respond(api.power.config().toDto())
    }

    put("/power/config") {
        val body = call.receiveJson<PowerConfigRequest>() ?: return@put
        when (
            val outcome = api.power.updateConfig(
                PowerConfigUpdate(
                    enabled = body.enabled,
                    deviceUrl = body.deviceUrl,
                    token = body.token,
                ),
            )
        ) {
            is Outcome.Failure -> call.respondError(outcome.error)
            is Outcome.Success -> {
                api.audit.record(
                    adminId = call.authPrincipal().admin.id,
                    action = "POWER_CONFIG_UPDATE",
                    entityType = "power",
                    entityId = "esp32",
                    summary = mapOf(
                        "enabled" to outcome.value.enabled.toString(),
                        "deviceUrl" to outcome.value.deviceUrl,
                        "hasToken" to outcome.value.token.isNotBlank().toString(),
                    ),
                    ip = call.clientIp(),
                )
                call.respond(outcome.value.toDto())
            }
        }
    }

    get("/power/automation") {
        call.respond(api.power.automationConfig().toDto())
    }

    put("/power/automation") {
        val body = call.receiveJson<PowerAutomationConfigDto>() ?: return@put
        when (val outcome = api.power.updateAutomationConfig(body.toDomain())) {
            is Outcome.Failure -> call.respondError(outcome.error)
            is Outcome.Success -> {
                api.audit.record(
                    adminId = call.authPrincipal().admin.id,
                    action = "POWER_AUTOMATION_UPDATE",
                    entityType = "power",
                    entityId = "automation",
                    summary = mapOf(
                        "autoOnEnabled" to outcome.value.autoOnEnabled.toString(),
                        "autoOnLeadSeconds" to outcome.value.autoOnLeadSeconds.toString(),
                        "autoOffEnabled" to outcome.value.autoOffEnabled.toString(),
                    ),
                    ip = call.clientIp(),
                )
                call.respond(outcome.value.toDto())
            }
        }
    }

    post("/power/switch") {
        val body = call.receiveJson<PowerSwitchRequest>() ?: return@post
        when (val outcome = api.power.switch(body.on)) {
            is Outcome.Failure -> call.respondError(outcome.error)
            is Outcome.Success -> {
                api.audit.record(
                    adminId = call.authPrincipal().admin.id,
                    action = "POWER_SWITCH",
                    entityType = "power",
                    entityId = "esp32",
                    summary = mapOf(
                        "on" to body.on.toString(),
                        "relayOn" to outcome.value.relayOn?.toString(),
                    ),
                    ip = call.clientIp(),
                )
                call.respond(outcome.value.toDto())
            }
        }
    }
}
