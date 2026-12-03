package com.navifield.data.network

import com.navifield.domain.auth.ServerUrlValidator
import com.navifield.domain.auth.SubsonicAuthSigner
import com.navifield.domain.model.AppResult
import com.navifield.domain.model.DomainError
import com.navifield.domain.model.ServerConfig
import com.navifield.domain.model.StarItemType
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException

/**
 * Ktor API client for Navidrome scrobbling (`/rest/scrobble`) and Favorites (`/rest/star`, `/rest/unstar`).
 */
class NavidromeFeedbackApi(
    private val httpClient: HttpClient,
    private val authSigner: SubsonicAuthSigner,
) {
    suspend fun scrobble(
        config: ServerConfig,
        password: String,
        trackId: String,
        submission: Boolean,
        timeEpochMs: Long? = null,
    ): AppResult<Unit> {
        val extraParams =
            buildMap {
                put("id", trackId)
                put("submission", submission.toString())
                if (timeEpochMs != null) {
                    put("time", timeEpochMs.toString())
                }
            }
        return executeFeedbackRequest(config, password, endpoint = "scrobble", extraParams = extraParams)
    }

    suspend fun star(
        config: ServerConfig,
        password: String,
        itemType: StarItemType,
        itemId: String,
    ): AppResult<Unit> =
        executeFeedbackRequest(
            config = config,
            password = password,
            endpoint = "star",
            extraParams = starParams(itemType, itemId),
        )

    suspend fun unstar(
        config: ServerConfig,
        password: String,
        itemType: StarItemType,
        itemId: String,
    ): AppResult<Unit> =
        executeFeedbackRequest(
            config = config,
            password = password,
            endpoint = "unstar",
            extraParams = starParams(itemType, itemId),
        )

    private fun starParams(
        itemType: StarItemType,
        itemId: String,
    ): Map<String, String> =
        when (itemType) {
            StarItemType.TRACK -> mapOf("id" to itemId)
            StarItemType.ALBUM -> mapOf("albumId" to itemId)
        }

    private suspend fun executeFeedbackRequest(
        config: ServerConfig,
        password: String,
        endpoint: String,
        extraParams: Map<String, String>,
    ): AppResult<Unit> {
        val normalizedUrl =
            when (val validated = ServerUrlValidator.validateAndNormalize(config.baseUrl)) {
                is AppResult.Success -> validated.value
                is AppResult.Failure -> return validated
            }
        val trimmedUser = config.username.trim()
        if (trimmedUser.isEmpty() || password.isEmpty()) {
            return AppResult.Failure(DomainError.Unauthorized)
        }
        val signedParams = authSigner.signParams(username = trimmedUser, password = password)

        return try {
            val response =
                httpClient.get("$normalizedUrl/rest/$endpoint") {
                    url {
                        signedParams.forEach { (key, value) ->
                            parameters.append(key, value)
                        }
                        extraParams.forEach { (key, value) ->
                            parameters.append(key, value)
                        }
                    }
                }
            if (!response.status.isSuccess()) {
                return AppResult.Failure(SubsonicErrorMapper.mapHttpStatus(response.status))
            }
            val payload = response.body<SubsonicPingEnvelope>().subsonicResponse
            if (payload.status != "ok") {
                return AppResult.Failure(SubsonicErrorMapper.mapSubsonicError(payload.error))
            }
            AppResult.Success(Unit)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (throwable: Throwable) {
            AppResult.Failure(SubsonicErrorMapper.mapThrowable(throwable))
        }
    }
}
