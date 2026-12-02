package com.navifield.domain.model

/**
 * Typed domain failure hierarchy mapped at repository and service boundaries.
 */
sealed interface DomainError {
    data object NetworkUnavailable : DomainError

    data class TlsError(val message: String) : DomainError

    data object Unauthorized : DomainError

    data class InvalidUrl(val rawUrl: String) : DomainError

    data class InsufficientStorage(val requiredBytes: Long, val availableBytes: Long) : DomainError

    data class VerificationFailed(val trackId: String, val reason: String) : DomainError

    data class ServerError(val code: Int, val message: String) : DomainError

    data class AiUnavailable(val reason: String) : DomainError
}
