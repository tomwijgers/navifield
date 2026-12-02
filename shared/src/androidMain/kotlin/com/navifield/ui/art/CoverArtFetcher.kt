package com.navifield.ui.art

import coil3.ImageLoader
import coil3.decode.DataSource
import coil3.decode.ImageSource
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.fetch.SourceFetchResult
import coil3.key.Keyer
import coil3.request.Options
import com.navifield.domain.model.CoverArtRequest
import com.navifield.domain.repository.ConnectivityObserver
import com.navifield.domain.repository.CoverArtUrlBuilder
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.statement.readRawBytes
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import okio.Buffer
import java.io.IOException

/**
 * Derives Coil memory cache keys synchronously from [CoverArtUrlBuilder.cacheKey] with zero I/O.
 */
class CoverArtKeyer(
    private val coverArtUrlBuilder: CoverArtUrlBuilder,
) : Keyer<CoverArtRequest> {
    override fun key(
        data: CoverArtRequest,
        options: Options,
    ): String = coverArtUrlBuilder.cacheKey(data.coverArtId, data.sizeBucket)
}

/**
 * Disk-first Coil [Fetcher] for [CoverArtRequest] that reads `cache/cover_art/` before checking
 * connectivity or resolving salted URLs, and short-circuits offline cache misses with zero network calls.
 */
class CoverArtFetcher(
    private val data: CoverArtRequest,
    private val options: Options,
    private val imageLoader: ImageLoader,
    private val coverArtUrlBuilder: CoverArtUrlBuilder,
    private val connectivityObserver: ConnectivityObserver,
    private val httpClient: HttpClient,
) : Fetcher {
    override suspend fun fetch(): FetchResult {
        val cacheKey = options.diskCacheKey ?: coverArtUrlBuilder.cacheKey(data.coverArtId, data.sizeBucket)
        val diskCache = imageLoader.diskCache

        if (options.diskCachePolicy.readEnabled && diskCache != null) {
            val snapshot = diskCache.openSnapshot(cacheKey)
            if (snapshot != null) {
                return SourceFetchResult(
                    source =
                        ImageSource(
                            file = snapshot.data,
                            fileSystem = diskCache.fileSystem,
                            diskCacheKey = cacheKey,
                            closeable = snapshot,
                        ),
                    mimeType = null,
                    dataSource = DataSource.DISK,
                )
            }
        }

        if (!options.networkCachePolicy.readEnabled || !connectivityObserver.isCurrentlyOnline()) {
            throw IOException("Cover art $cacheKey unavailable offline")
        }

        val url =
            coverArtUrlBuilder.buildUrl(data.coverArtId, data.sizeBucket)
                ?: throw IOException("Cover art URL unavailable for $cacheKey")
        val response = httpClient.get(url)
        if (!response.status.isSuccess()) {
            throw IOException("Cover art request failed with HTTP ${response.status.value}")
        }
        val bytes = response.readRawBytes()
        if (bytes.isEmpty()) {
            throw IOException("Cover art response body is empty")
        }
        val mimeType = response.contentType()?.let { "${it.contentType}/${it.contentSubtype}" }

        if (options.diskCachePolicy.writeEnabled && diskCache != null) {
            val editor = diskCache.openEditor(cacheKey)
            if (editor != null) {
                try {
                    diskCache.fileSystem.write(editor.data) {
                        write(bytes)
                    }
                    val snapshot = editor.commitAndOpenSnapshot()
                    if (snapshot != null) {
                        return SourceFetchResult(
                            source =
                                ImageSource(
                                    file = snapshot.data,
                                    fileSystem = diskCache.fileSystem,
                                    diskCacheKey = cacheKey,
                                    closeable = snapshot,
                                ),
                            mimeType = mimeType,
                            dataSource = DataSource.NETWORK,
                        )
                    }
                } catch (t: Throwable) {
                    runCatching { editor.abort() }
                    throw t
                }
            }
        }

        return SourceFetchResult(
            source =
                ImageSource(
                    source = Buffer().write(bytes),
                    fileSystem = options.fileSystem,
                ),
            mimeType = mimeType,
            dataSource = DataSource.NETWORK,
        )
    }

    class Factory(
        private val coverArtUrlBuilder: CoverArtUrlBuilder,
        private val connectivityObserver: ConnectivityObserver,
        private val httpClient: HttpClient,
    ) : Fetcher.Factory<CoverArtRequest> {
        override fun create(
            data: CoverArtRequest,
            options: Options,
            imageLoader: ImageLoader,
        ): Fetcher =
            CoverArtFetcher(
                data = data,
                options = options,
                imageLoader = imageLoader,
                coverArtUrlBuilder = coverArtUrlBuilder,
                connectivityObserver = connectivityObserver,
                httpClient = httpClient,
            )
    }
}
