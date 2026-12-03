package com.navifield.data.network

import com.navifield.domain.model.DomainError
import io.ktor.client.call.NoTransformationFoundException
import io.ktor.client.plugins.ClientRequestException
import io.ktor.client.plugins.ServerResponseException
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.JsonConvertException
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerializationException

/**
 * Checks whether [throwable] or any cause in its chain represents a TLS/SSL handshake or certificate failure.
 */
expect fun isTlsException(throwable: Throwable): Boolean

/**
 * Maps Subsonic API error codes and network/TLS exceptions into typed [DomainError] values.
 */
object SubsonicErrorMapper {
    private val exceptionPrefixRegex = Regex("^(?:[a-zA-Z0-9_.]+(?:Exception|Throwable):\\s*)+")

    fun mapHttpStatus(status: HttpStatusCode): DomainError =
        if (status.value == 401 || status.value == 403) {
            DomainError.Unauthorized
        } else {
            DomainError.ServerError(
                code = status.value,
                message = status.description,
            )
        }

    fun mapSubsonicError(error: SubsonicErrorDto?): DomainError {
        if (error == null) {
            return DomainError.ServerError(code = -1, message = "Unknown server error")
        }
        return when (error.code) {
            40, 50 -> DomainError.Unauthorized
            else -> DomainError.ServerError(code = error.code, message = error.message)
        }
    }

    fun mapThrowable(throwable: Throwable): DomainError {
        if (throwable is CancellationException) throw throwable

        if (isTlsException(throwable)) {
            val rawMessage = throwable.message?.lineSequence()?.firstOrNull().orEmpty()
            val sanitized =
                HttpClientFactory.sanitizeLogMessage(rawMessage)
                    .replace(exceptionPrefixRegex, "")
                    .trim()
            return DomainError.TlsError(sanitized.ifBlank { "TLS handshake failed" })
        }

        return when (throwable) {
            is ClientRequestException -> mapHttpStatus(throwable.response.status)
            is ServerResponseException -> {
                val status = throwable.response.status
                DomainError.ServerError(status.value, status.description)
            }
            is JsonConvertException,
            is NoTransformationFoundException,
            is SerializationException,
            -> DomainError.ServerError(code = -1, message = "Unexpected response format from server")
            else -> DomainError.NetworkUnavailable
        }
    }
}
