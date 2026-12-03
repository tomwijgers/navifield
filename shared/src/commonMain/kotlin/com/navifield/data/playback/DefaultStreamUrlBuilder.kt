package com.navifield.data.playback

import com.navifield.domain.auth.SubsonicAuthSigner
import com.navifield.domain.model.AppResult
import com.navifield.domain.model.AudioCodec
import com.navifield.domain.model.DomainError
import com.navifield.domain.model.StreamQualityConfig
import com.navifield.domain.model.Track
import com.navifield.domain.playback.StreamUrlBuilder
import com.navifield.domain.repository.AppPreferencesRepository
import com.navifield.domain.repository.SecretStore
import io.ktor.http.URLBuilder
import io.ktor.http.takeFrom
import kotlinx.coroutines.flow.firstOrNull

/**
 * Default [StreamUrlBuilder] signing just-in-time `/rest/stream` URLs and formatting canonical quality labels.
 */
class DefaultStreamUrlBuilder(
    private val preferencesRepository: AppPreferencesRepository,
    private val secretStore: SecretStore,
    private val authSigner: SubsonicAuthSigner,
) : StreamUrlBuilder {
    override suspend fun buildStreamUrl(
        trackId: String,
        quality: StreamQualityConfig,
    ): AppResult<String> {
        val config =
            preferencesRepository.observeServerConfig().firstOrNull()
                ?: return AppResult.Failure(DomainError.Unauthorized)
        val password =
            secretStore.getNavidromePassword()?.takeIf { it.isNotEmpty() }
                ?: return AppResult.Failure(DomainError.Unauthorized)
        val signedParams = authSigner.signParams(username = config.username, password = password)
        val baseUrl = config.baseUrl.trimEnd('/')

        val url =
            URLBuilder().apply {
                takeFrom("$baseUrl/rest/stream")
                parameters.append("id", trackId)
                if (quality.mode == StreamQualityConfig.Mode.ORIGINAL_RAW) {
                    parameters.append("format", AudioCodec.RAW.apiValue)
                } else {
                    val effectiveCodec =
                        if (quality.codec == AudioCodec.RAW) AudioCodec.OPUS else quality.codec
                    parameters.append("format", effectiveCodec.apiValue)
                    parameters.append("maxBitRate", quality.maxBitrateKbps.toString())
                    parameters.append("estimateContentLength", "true")
                }
                signedParams.forEach { (key, value) ->
                    parameters.append(key, value)
                }
            }.buildString()

        return AppResult.Success(url)
    }

    override fun formatQualityLabel(
        quality: StreamQualityConfig,
        track: Track?,
    ): String =
        when (quality.mode) {
            StreamQualityConfig.Mode.ORIGINAL_RAW -> {
                val suffix = track?.suffix?.trim()?.takeIf { it.isNotEmpty() }?.uppercase()
                val bitRate = track?.bitRateKbps?.takeIf { it > 0 }
                when {
                    suffix != null && bitRate != null -> "$suffix $bitRate kbps"
                    suffix != null -> suffix
                    else -> "Original"
                }
            }
            StreamQualityConfig.Mode.TRANSCODED -> {
                val effectiveCodec =
                    if (quality.codec == AudioCodec.RAW) AudioCodec.OPUS else quality.codec
                "${effectiveCodec.name} ${quality.maxBitrateKbps} kbps"
            }
        }
}
