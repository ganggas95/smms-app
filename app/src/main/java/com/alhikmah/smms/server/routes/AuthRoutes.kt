package com.alhikmah.smms.server.routes

import com.alhikmah.smms.domain.Outcome
import com.alhikmah.smms.server.SmmsApi
import com.alhikmah.smms.server.authPrincipal
import com.alhikmah.smms.server.clientIp
import com.alhikmah.smms.server.dto.AuthResponse
import com.alhikmah.smms.server.dto.ChangePasswordRequest
import com.alhikmah.smms.server.dto.LoginRequest
import com.alhikmah.smms.server.dto.SessionResponse
import com.alhikmah.smms.server.dto.SetupRequest
import com.alhikmah.smms.server.dto.SetupStatusDto
import com.alhikmah.smms.server.dto.toDto
import com.alhikmah.smms.server.receiveJson
import com.alhikmah.smms.server.respondError
import com.alhikmah.smms.server.security.AuthCookies
import com.alhikmah.smms.server.userAgent
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.call
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.post

fun Route.publicAuthRoutes(api: SmmsApi) {
    post("/auth/login") {
        val body = call.receiveJson<LoginRequest>() ?: return@post
        when (val outcome = api.auth.login(body.username, body.password, call.clientIp(), call.userAgent())) {
            is Outcome.Failure -> call.respondError(outcome.error)
            is Outcome.Success -> {
                val token = outcome.value
                val maxAge = api.sessionConfig.absoluteMinutes * 60
                AuthCookies.setSession(call, token.rawToken, maxAge)
                AuthCookies.setCsrf(call, token.csrfToken, maxAge)
                call.respond(
                    AuthResponse(
                        admin = token.admin.toDto(),
                        csrfToken = token.csrfToken,
                        expiresAt = token.session.expiresAt,
                    ),
                )
            }
        }
    }

    get("/setup/status") {
        call.respond(SetupStatusDto(initialized = api.admins.count() > 0))
    }

    post("/setup") {
        val body = call.receiveJson<SetupRequest>() ?: return@post
        when (
            val outcome = api.auth.setup(
                pin = body.pin,
                username = body.username,
                password = body.password,
                ip = call.clientIp(),
                userAgent = call.userAgent(),
            )
        ) {
            is Outcome.Failure -> call.respondError(outcome.error)
            is Outcome.Success -> {
                val token = outcome.value
                val maxAge = api.sessionConfig.absoluteMinutes * 60
                AuthCookies.setSession(call, token.rawToken, maxAge)
                AuthCookies.setCsrf(call, token.csrfToken, maxAge)
                call.respond(
                    HttpStatusCode.Created,
                    AuthResponse(
                        admin = token.admin.toDto(),
                        csrfToken = token.csrfToken,
                        expiresAt = token.session.expiresAt,
                    ),
                )
            }
        }
    }
}

fun Route.authenticatedSessionRoutes(api: SmmsApi) {
    get("/auth/session") {
        val principal = call.authPrincipal()
        val csrf = call.request.cookies[AuthCookies.CSRF_COOKIE]
            ?.takeIf { it.isNotBlank() }
            ?: api.csrf.newToken().also {
                AuthCookies.setCsrf(call, it, api.sessionConfig.absoluteMinutes * 60)
            }
        call.respond(SessionResponse(admin = principal.admin.toDto(), csrfToken = csrf))
    }

    post("/auth/logout") {
        api.auth.logout(call.authPrincipal())
        AuthCookies.clear(call)
        call.respond(HttpStatusCode.NoContent)
    }

    post("/auth/password") {
        val body = call.receiveJson<ChangePasswordRequest>() ?: return@post
        val principal = call.authPrincipal()
        when (
            val outcome = api.auth.changePassword(
                adminId = principal.admin.id,
                currentPassword = body.currentPassword,
                newPassword = body.newPassword,
                ip = call.clientIp(),
            )
        ) {
            is Outcome.Failure -> call.respondError(outcome.error)
            is Outcome.Success -> {
                AuthCookies.clear(call)
                call.respond(HttpStatusCode.NoContent)
            }
        }
    }
}
