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

    class RateLimited(val retryAfterSeconds: Long) :
        DomainError("RATE_LIMITED", "Terlalu banyak percobaan. Coba lagi nanti.")

    class Storage(message: String, cause: Throwable? = null) :
        DomainError("STORAGE_ERROR", message, cause)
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
