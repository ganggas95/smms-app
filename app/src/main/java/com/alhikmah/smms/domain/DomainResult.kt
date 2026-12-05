package com.alhikmah.smms.domain

sealed class DomainError(
    val code: String,
    override val message: String,
    cause: Throwable? = null,
) : Exception(message, cause) {
    class Validation(val field: String, message: String) :
        DomainError("VALIDATION_ERROR", message)

    class NotFound(message: String) : DomainError("NOT_FOUND", message)

    class Duplicate(message: String) : DomainError("DUPLICATE", message)

    class InactiveOfficer(message: String) : DomainError("INACTIVE_OFFICER", message)

    class Conflict(message: String) : DomainError("CONFLICT", message)

    class Unauthorized(message: String) : DomainError("UNAUTHORIZED", message)

    class Forbidden(message: String) : DomainError("FORBIDDEN", message)

    class PayloadTooLarge(message: String) :
        DomainError("PAYLOAD_TOO_LARGE", message)

    class RateLimited(val retryAfterSeconds: Long) :
        DomainError("RATE_LIMITED", "Terlalu banyak percobaan. Coba lagi nanti.")

    class Storage(message: String, cause: Throwable? = null) :
        DomainError("STORAGE_ERROR", message, cause)

    class ProviderUnavailable(message: String, cause: Throwable? = null) :
        DomainError("PROVIDER_UNAVAILABLE", message, cause)

    class ProviderDataUnavailable(message: String) :
        DomainError("PROVIDER_DATA_UNAVAILABLE", message)

    class ProviderProtocol(message: String) :
        DomainError("PROVIDER_PROTOCOL_ERROR", message)

    class InvalidSyncData(message: String) :
        DomainError("INVALID_SYNC_DATA", message)

    class TimezoneMismatch(message: String) :
        DomainError("TIMEZONE_MISMATCH", message)

    class SyncNotConfigured(message: String) :
        DomainError("SYNC_NOT_CONFIGURED", message)

    class SyncInProgress(message: String) :
        DomainError("SYNC_IN_PROGRESS", message)

    class SourceAckRequired(message: String) :
        DomainError("SOURCE_ACK_REQUIRED", message)

    class ConflictRequiresConfirmation(message: String) :
        DomainError("CONFLICT_REQUIRES_CONFIRMATION", message)

    class CandidateNotFound(message: String) :
        DomainError("CANDIDATE_NOT_FOUND", message)
}

sealed interface Outcome<out T> {
    data class Success<T>(val value: T) : Outcome<T>

    data class Failure(val error: DomainError) : Outcome<Nothing>
}

inline fun <T> runOutcome(block: () -> T): Outcome<T> =
    try {
        Outcome.Success(block())
    } catch (error: DomainError) {
        Outcome.Failure(error)
    } catch (error: Exception) {
        Outcome.Failure(DomainError.Storage("Operasi database gagal", error))
    }
