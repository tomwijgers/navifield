package com.navifield.data.network

import com.navifield.domain.auth.ServerUrlValidator
import com.navifield.domain.auth.SubsonicAuthSigner
import com.navifield.domain.model.AppResult
import com.navifield.domain.model.ConnectionTestResult
import com.navifield.domain.model.DomainError
import com.navifield.domain.model.ServerConfig
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlin.time.TimeSource

/**
 * Ktor API client for validating Navidrome connectivity and credentials via `/rest/ping`.
 */
class NavidromeAuthApi(
    private val httpClient: HttpClient,
    private val authSigner: SubsonicAuthSigner,
) {
    suspend fun ping(
        baseUrl: String,
        username: String,
        password: String,
    ): AppResult<ConnectionTestResult> {
        val normalizedUrl =
            when (val validated = ServerUrlValidator.validateAndNormalize(baseUrl)) {
                is AppResult.Success -> validated.value
                is AppResult.Failure -> return validated
            }

        val trimmedUser = username.trim()
        if (trimmedUser.isEmpty() || password.isEmpty()) {
            return AppResult.Failure(DomainError.Unauthorized)
        }

        val signedParams = authSigner.signParams(username = trimmedUser, password = password)
        val mark = TimeSource.Monotonic.markNow()

        return try {
            val response =
                httpClient.get("$normalizedUrl/rest/ping") {
                    url {
                        signedParams.forEach { (key, value) ->
                            parameters.append(key, value)
                        }
                    }
                }
            val latencyMs = mark.elapsedNow().inWholeMilliseconds

            if (!response.status.isSuccess()) {
                return AppResult.Failure(
                    DomainError.ServerError(
                        code = response.status.value,
                        message = response.status.description,
                    ),
                )
            }

            val envelope = response.body<SubsonicPingEnvelope>()
            val payload = envelope.subsonicResponse
            if (payload.status != "ok") {
                return AppResult.Failure(SubsonicErrorMapper.mapSubsonicError(payload.error))
            }

            AppResult.Success(
                ConnectionTestResult(
                    config =
                        ServerConfig(
                            baseUrl = normalizedUrl,
                            username = trimmedUser,
                            serverVersion = payload.serverVersion ?: payload.version,
                            serverType = payload.type,
                            openSubsonic = payload.openSubsonic,
                        ),
                    latencyMs = latencyMs,
                ),
            )
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (throwable: Throwable) {
            AppResult.Failure(SubsonicErrorMapper.mapThrowable(throwable))
        }
    }
}
