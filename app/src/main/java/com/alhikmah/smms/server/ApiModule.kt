package com.alhikmah.smms.server

import com.alhikmah.smms.domain.DomainError
import com.alhikmah.smms.server.dto.ApiError
import com.alhikmah.smms.server.dto.ErrorResponse
import com.alhikmah.smms.server.dto.HealthResponse
import com.alhikmah.smms.server.routes.authenticatedSessionRoutes
import com.alhikmah.smms.server.routes.backupRoutes
import com.alhikmah.smms.server.routes.contentRoutes
import com.alhikmah.smms.server.routes.configurationRoutes
import com.alhikmah.smms.server.routes.pengajianRoutes
import com.alhikmah.smms.server.routes.powerRoutes
import com.alhikmah.smms.server.routes.publicAuthRoutes
import com.alhikmah.smms.server.routes.ramadhanRoutes
import com.alhikmah.smms.server.routes.syncRoutes
import com.alhikmah.smms.server.routes.systemRoutes
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCallPipeline
import io.ktor.server.application.call
import io.ktor.server.application.install
import io.ktor.server.application.log
import io.ktor.server.request.httpMethod
import io.ktor.server.request.path
import io.ktor.server.plugins.calllogging.CallLogging
import io.ktor.server.plugins.compression.Compression
import io.ktor.server.plugins.compression.gzip
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.plugins.defaultheaders.DefaultHeaders
import io.ktor.server.plugins.statuspages.StatusPages
import io.ktor.server.response.respond
import io.ktor.server.routing.get
import io.ktor.server.routing.route
import io.ktor.server.routing.routing
import io.ktor.serialization.kotlinx.json.json
import com.alhikmah.smms.server.security.AuthCookies
import kotlinx.serialization.json.Json
import org.slf4j.event.Level

/**
 * Android-free API module used by both the embedded server and JVM tests.
 */
fun Application.smmsApiModule(api: SmmsApi) {
    install(ContentNegotiation) {
        json(
            Json {
                ignoreUnknownKeys = true
                encodeDefaults = true
                explicitNulls = false
            },
        )
    }
    install(DefaultHeaders) {
        header("X-Content-Type-Options", "nosniff")
        header("Referrer-Policy", "no-referrer")
        header("X-Frame-Options", "DENY")
    }
    install(CallLogging) {
        level = Level.INFO
        // Jansi has no native TTY implementation on Android; colored logging only adds
        // "No implementation found" errors to logcat, so keep call logs plain.
        disableDefaultColors()
    }
    install(Compression) {
        gzip()
    }
    install(StatusPages) {
        exception<DomainError> { call, cause ->
            call.respondError(cause)
        }
        exception<Throwable> { call, cause ->
            call.application.log.error("Unhandled API error", cause)
            call.respond(
                HttpStatusCode.InternalServerError,
                ErrorResponse(ApiError("INTERNAL_ERROR", "Terjadi kesalahan internal")),
            )
        }
    }

    // LAN-only policy applies to the API and the static dashboard.
    intercept(ApplicationCallPipeline.Plugins) {
        if (!api.ipAllowlist.isAllowed(call.clientIp())) {
            call.respond(
                HttpStatusCode.Forbidden,
                ErrorResponse(ApiError("FORBIDDEN", "Akses hanya diizinkan dari jaringan lokal")),
            )
            finish()
            return@intercept
        }
    }

    // Session + CSRF guard for protected API paths. Public paths are explicitly allow-listed so
    // the dashboard login/setup flow works without a session.
    intercept(ApplicationCallPipeline.Plugins) {
        val path = call.request.path()
        if (!path.startsWith("/api/v1/") || isPublicApiPath(path)) {
            return@intercept
        }
        val principal = api.auth.authenticate(call.request.cookies[AuthCookies.SESSION_COOKIE])
        if (principal == null) {
            call.respond(
                HttpStatusCode.Unauthorized,
                ErrorResponse(ApiError("UNAUTHORIZED", "Sesi tidak valid atau sudah kedaluwarsa")),
            )
            finish()
            return@intercept
        }
        if (call.request.httpMethod in MUTATING_METHODS && !api.csrf.validate(call)) {
            call.respond(
                HttpStatusCode.Forbidden,
                ErrorResponse(ApiError("FORBIDDEN", "Token CSRF tidak valid")),
            )
            finish()
            return@intercept
        }
        call.attributes.put(AuthPrincipalKey, principal)
    }

    routing {
        route("/api/v1") {
            get("/health") {
                call.respond(
                    HealthResponse(
                        status = "ok",
                        version = api.version,
                        serverTime = api.clock.now().toString(),
                    ),
                )
            }

            publicAuthRoutes(api)
            authenticatedSessionRoutes(api)
            configurationRoutes(api)
            ramadhanRoutes(api)
            pengajianRoutes(api)
            systemRoutes(api)
            powerRoutes(api)
            backupRoutes(api)
            contentRoutes(api)
            syncRoutes(api)
        }
    }
}

private fun isPublicApiPath(path: String): Boolean =
    path == "/api/v1/health" ||
        path == "/api/v1/setup/status" ||
        path == "/api/v1/auth/login" ||
        path == "/api/v1/setup"
