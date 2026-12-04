package com.alhikmah.smms.server

import com.alhikmah.smms.server.dto.ApiError
import com.alhikmah.smms.server.dto.ErrorResponse
import com.alhikmah.smms.server.dto.HealthResponse
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.call
import io.ktor.server.application.log
import io.ktor.server.application.install
import io.ktor.server.plugins.calllogging.CallLogging
import io.ktor.server.plugins.compression.Compression
import io.ktor.server.plugins.compression.gzip
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.plugins.defaultheaders.DefaultHeaders
import io.ktor.server.plugins.statuspages.StatusPages
import io.ktor.server.response.respond
import io.ktor.server.response.respondBytes
import io.ktor.server.routing.get
import io.ktor.server.routing.route
import io.ktor.server.routing.routing
import java.time.Instant
import kotlinx.serialization.json.Json
import org.slf4j.event.Level

/**
 * Android-free API module. It is used both by the embedded server and by JVM tests.
 */
fun Application.smmsApiModule(
    version: String,
    networkUrl: () -> String?,
    qrPng: (String) -> ByteArray?,
) {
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
    }
    install(Compression) {
        gzip()
    }
    install(StatusPages) {
        exception<Throwable> { call, cause ->
            call.application.log.error("Unhandled API error", cause)
            call.respond(
                HttpStatusCode.InternalServerError,
                ErrorResponse(ApiError("INTERNAL_ERROR", "Terjadi kesalahan internal")),
            )
        }
    }

    routing {
        route("/api/v1") {
            get("/health") {
                call.respond(
                    HealthResponse(
                        status = "ok",
                        version = version,
                        serverTime = Instant.now().toString(),
                    ),
                )
            }
            get("/system/network") {
                call.respond(mapOf("url" to networkUrl()))
            }
            get("/system/qr.png") {
                val url = networkUrl()
                val png = url?.let(qrPng)
                if (png == null) {
                    call.respond(
                        HttpStatusCode.ServiceUnavailable,
                        ErrorResponse(ApiError("NETWORK_UNAVAILABLE", "Alamat LAN belum tersedia")),
                    )
                } else {
                    call.respondBytes(png, ContentType.Image.PNG)
                }
            }
        }
    }
}
