package com.navifield.data.art

import com.navifield.domain.auth.SubsonicAuthSigner
import com.navifield.domain.model.CoverArtSizeBucket
import com.navifield.domain.repository.AppPreferencesRepository
import com.navifield.domain.repository.CoverArtUrlBuilder
import com.navifield.domain.repository.SecretStore
import io.ktor.http.URLBuilder
import io.ktor.http.takeFrom
import kotlinx.coroutines.flow.firstOrNull

/**
 * Default [CoverArtUrlBuilder] generating salted `/rest/getCoverArt` URLs and salt-invariant cache keys.
 */
class DefaultCoverArtUrlBuilder(
    private val preferencesRepository: AppPreferencesRepository,
    private val secretStore: SecretStore,
    private val authSigner: SubsonicAuthSigner,
) : CoverArtUrlBuilder {
    override suspend fun buildUrl(
        coverArtId: String,
        sizeBucket: CoverArtSizeBucket,
    ): String? {
        if (coverArtId.isBlank()) return null
        val config = preferencesRepository.observeServerConfig().firstOrNull() ?: return null
        val password = secretStore.getNavidromePassword()?.takeIf { it.isNotEmpty() } ?: return null
        val signedParams = authSigner.signParams(username = config.username, password = password)
        val baseUrl = config.baseUrl.trimEnd('/')

        return URLBuilder().apply {
            takeFrom("$baseUrl/rest/getCoverArt")
            parameters.append("id", coverArtId)
            parameters.append("size", sizeBucket.px.toString())
            signedParams.forEach { (key, value) ->
                parameters.append(key, value)
            }
        }.buildString()
    }

    override fun cacheKey(
        coverArtId: String,
        sizeBucket: CoverArtSizeBucket,
    ): String = "cover_${coverArtId}_${sizeBucket.px}"
}
