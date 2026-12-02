package com.navifield.ui.art

import coil3.intercept.Interceptor
import coil3.request.CachePolicy
import coil3.request.ImageResult
import com.navifield.domain.model.CoverArtRequest
import com.navifield.domain.repository.ConnectivityObserver
import com.navifield.domain.repository.CoverArtUrlBuilder

/**
 * Coil [Interceptor] deriving cache keys strictly from [CoverArtUrlBuilder.cacheKey] and
 * resolving signed URLs lazily when online (or using a cache-only synthetic URI offline).
 */
class CoverArtInterceptor(
    private val coverArtUrlBuilder: CoverArtUrlBuilder,
    private val connectivityObserver: ConnectivityObserver,
) : Interceptor {
    override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
        val request = chain.request
        val coverArtRequest = request.data as? CoverArtRequest ?: return chain.proceed()
        val cacheKey = coverArtUrlBuilder.cacheKey(coverArtRequest.coverArtId, coverArtRequest.sizeBucket)
        val isOnline = connectivityObserver.isCurrentlyOnline()
        val resolvedUrl =
            if (isOnline) {
                coverArtUrlBuilder.buildUrl(coverArtRequest.coverArtId, coverArtRequest.sizeBucket)
            } else {
                null
            }

        val updatedBuilder =
            request.newBuilder()
                .memoryCacheKey(cacheKey)
                .diskCacheKey(cacheKey)

        if (resolvedUrl != null) {
            updatedBuilder.data(resolvedUrl)
        } else {
            updatedBuilder
                .data("https://offline.navifield.local/cover/$cacheKey")
                .networkCachePolicy(CachePolicy.DISABLED)
        }

        return chain.withRequest(updatedBuilder.build()).proceed()
    }
}
