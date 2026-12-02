package com.navifield.data.art

import coil3.ImageLoader
import com.navifield.domain.dispatchers.AppDispatchers
import com.navifield.domain.repository.DisconnectCleaner
import kotlinx.coroutines.withContext

/**
 * Clears Coil memory and disk caches (`cache/cover_art/`) when disconnecting from a server.
 */
class CoverArtCacheManager(
    private val imageLoaderProvider: () -> ImageLoader,
    private val dispatchers: AppDispatchers,
) : DisconnectCleaner {
    override suspend fun clearLocalData() =
        withContext(dispatchers.io) {
            val loader = imageLoaderProvider()
            loader.memoryCache?.clear()
            loader.diskCache?.clear()
            Unit
        }
}
