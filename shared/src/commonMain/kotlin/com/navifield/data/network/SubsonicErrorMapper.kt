package com.navifield.data.network

import com.navifield.domain.model.DomainError
import io.ktor.client.plugins.ClientRequestException
import io.ktor.client.plugins.ServerResponseException
import io.ktor.serialization.JsonConvertException
import kotlinx.coroutines.CancellationException

/**
 * Checks whether [throwable] or any cause in its chain represents a TLS/SSL handshake or certificate failure.
 */
expect fun isTlsException(throwable: Throwable): Boolean

/**
 * Maps Subsonic API error codes and network/TLS exceptions into typed [DomainError] values.
 */
object SubsonicErrorMapper {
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
            return DomainError.TlsError(rawMessage.ifBlank { "TLS handshake failed" })
        }

        return when (throwable) {
            is ClientRequestException -> {
                val status = throwable.response.status
                if (status.value == 401 || status.value == 403) {
                    DomainError.Unauthorized
                } else {
                    DomainError.ServerError(status.value, status.description)
                }
            }
            is ServerResponseException -> {
                val status = throwable.response.status
                DomainError.ServerError(status.value, status.description)
            }
            is JsonConvertException ->
                DomainError.ServerError(code = -1, message = "Unexpected response format from server")
            else -> DomainError.NetworkUnavailable
        }
    }
}
