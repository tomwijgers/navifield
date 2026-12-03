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
import io.ktor.http.contentLength
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import okio.Buffer
import java.io.IOException

internal const val MAX_COVER_ART_BYTES = 20L * 1024L * 1024L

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
            val snapshot = try { diskCache.openSnapshot(cacheKey) } catch (_: IOException) { null }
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
        val declaredLength = response.contentLength()
        if (declaredLength != null && declaredLength > MAX_COVER_ART_BYTES) {
            throw IOException("Cover art exceeds maximum allowed size ($declaredLength bytes)")
        }
        val parsedContentType = response.contentType()
        val mimeType = parsedContentType?.let { "${it.contentType}/${it.contentSubtype}" }
        if (
            parsedContentType != null &&
            parsedContentType.contentType != "image" &&
            !(parsedContentType.contentType == "application" && parsedContentType.contentSubtype == "octet-stream")
        ) {
            throw IOException("Unexpected cover art content type: $mimeType")
        }
        val bytes = response.readRawBytes()
        if (bytes.isEmpty() || bytes.size.toLong() > MAX_COVER_ART_BYTES) {
            throw IOException("Cover art response size out of range (${bytes.size} bytes)")
        }
        if (!hasValidImageMagicBytes(bytes)) {
            throw IOException("Cover art response is not a valid image payload")
        }

        if (options.diskCachePolicy.writeEnabled && diskCache != null) {
            val editor = runCatching { diskCache.openEditor(cacheKey) }.getOrNull()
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
                } catch (cancelled: CancellationException) {
                    runCatching { editor.abort() }
                    throw cancelled
                } catch (_: IOException) {
                    runCatching { editor.abort() }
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

    private fun hasValidImageMagicBytes(bytes: ByteArray): Boolean {
        if (bytes.size >= 3 &&
            bytes[0] == 0xFF.toByte() &&
            bytes[1] == 0xD8.toByte() &&
            bytes[2] == 0xFF.toByte()
        ) {
            return true // JPEG
        }
        if (bytes.size >= 8 &&
            bytes[0] == 0x89.toByte() &&
            bytes[1] == 0x50.toByte() &&
            bytes[2] == 0x4E.toByte() &&
            bytes[3] == 0x47.toByte() &&
            bytes[4] == 0x0D.toByte() &&
            bytes[5] == 0x0A.toByte() &&
            bytes[6] == 0x1A.toByte() &&
            bytes[7] == 0x0A.toByte()
        ) {
            return true // PNG
        }
        if (bytes.size >= 6 &&
            bytes[0] == 'G'.code.toByte() &&
            bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() &&
            bytes[3] == '8'.code.toByte() &&
            (bytes[4] == '7'.code.toByte() || bytes[4] == '9'.code.toByte()) &&
            bytes[5] == 'a'.code.toByte()
        ) {
            return true // GIF87a / GIF89a
        }
        if (bytes.size >= 12 &&
            bytes[0] == 'R'.code.toByte() &&
            bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() &&
            bytes[3] == 'F'.code.toByte() &&
            bytes[8] == 'W'.code.toByte() &&
            bytes[9] == 'E'.code.toByte() &&
            bytes[10] == 'B'.code.toByte() &&
            bytes[11] == 'P'.code.toByte()
        ) {
            return true // WebP
        }
        if (bytes.size >= 2 &&
            bytes[0] == 0x42.toByte() &&
            bytes[1] == 0x4D.toByte()
        ) {
            return true // BMP
        }
        if (bytes.size >= 12 &&
            bytes[4] == 'f'.code.toByte() &&
            bytes[5] == 't'.code.toByte() &&
            bytes[6] == 'y'.code.toByte() &&
            bytes[7] == 'p'.code.toByte()
        ) {
            return true // ISO BMFF (AVIF / HEIF)
        }
        return false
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
