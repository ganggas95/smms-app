package com.alhikmah.smms.server

import com.alhikmah.smms.domain.DomainError
import com.alhikmah.smms.server.dto.ApiError
import com.alhikmah.smms.server.dto.ErrorResponse
import com.alhikmah.smms.server.security.AuthPrincipal
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.call
import io.ktor.server.plugins.origin
import io.ktor.server.request.httpMethod
import io.ktor.server.request.receive
import io.ktor.server.response.header
import io.ktor.server.response.respond
import io.ktor.util.AttributeKey
import kotlinx.serialization.SerializationException

val AuthPrincipalKey = AttributeKey<AuthPrincipal>("SmmsAuthPrincipal")

internal val MUTATING_METHODS = setOf(
    HttpMethod.Post,
    HttpMethod.Put,
    HttpMethod.Patch,
    HttpMethod.Delete,
)

fun ApplicationCall.authPrincipal(): AuthPrincipal =
    attributes[AuthPrincipalKey]

fun ApplicationCall.clientIp(): String? =
    runCatching { request.origin.remoteAddress }.getOrNull()

fun ApplicationCall.userAgent(): String? =
    request.headers[HttpHeaders.UserAgent]

fun DomainError.toHttpStatus(): HttpStatusCode = when (this) {
    is DomainError.Validation -> HttpStatusCode.BadRequest
    is DomainError.Unauthorized -> HttpStatusCode.Unauthorized
    is DomainError.Forbidden -> HttpStatusCode.Forbidden
    is DomainError.PayloadTooLarge -> HttpStatusCode.PayloadTooLarge
    is DomainError.NotFound -> HttpStatusCode.NotFound
    is DomainError.Duplicate -> HttpStatusCode.Conflict
    is DomainError.Conflict -> HttpStatusCode.Conflict
    is DomainError.InactiveOfficer -> HttpStatusCode.UnprocessableEntity
    is DomainError.RateLimited -> HttpStatusCode.TooManyRequests
    is DomainError.ProviderUnavailable -> HttpStatusCode.ServiceUnavailable
    is DomainError.ProviderDataUnavailable -> HttpStatusCode.NotFound
    is DomainError.ProviderProtocol -> HttpStatusCode.BadGateway
    is DomainError.InvalidSyncData -> HttpStatusCode.UnprocessableEntity
    is DomainError.TimezoneMismatch -> HttpStatusCode.UnprocessableEntity
    is DomainError.SyncNotConfigured -> HttpStatusCode.Conflict
    is DomainError.SyncInProgress -> HttpStatusCode.Conflict
    is DomainError.SourceAckRequired -> HttpStatusCode.BadRequest
    is DomainError.ConflictRequiresConfirmation -> HttpStatusCode.Conflict
    is DomainError.CandidateNotFound -> HttpStatusCode.NotFound
    is DomainError.Storage -> HttpStatusCode.InternalServerError
}

fun DomainError.toApiError(): ApiError = ApiError(
    code = code,
    message = message,
    fields = (this as? DomainError.Validation)?.let { mapOf(it.field to it.message) },
)

suspend fun ApplicationCall.respondError(error: DomainError) {
    if (error is DomainError.RateLimited) {
        response.header(HttpHeaders.RetryAfter, error.retryAfterSeconds.coerceAtLeast(1).toString())
    }
    respond(error.toHttpStatus(), ErrorResponse(error.toApiError()))
}

suspend inline fun <reified T : Any> ApplicationCall.receiveJson(): T? =
    try {
        receive<T>()
    } catch (_: SerializationException) {
        respond(
            HttpStatusCode.BadRequest,
            ErrorResponse(ApiError("VALIDATION_ERROR", "Body permintaan tidak valid")),
        )
        null
    } catch (error: Exception) {
        if (error is kotlinx.coroutines.CancellationException) throw error
        respond(
            HttpStatusCode.BadRequest,
            ErrorResponse(ApiError("VALIDATION_ERROR", "Body permintaan tidak valid")),
        )
        null
    }
