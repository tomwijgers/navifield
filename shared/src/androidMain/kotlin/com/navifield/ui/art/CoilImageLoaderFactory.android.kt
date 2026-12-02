package com.navifield.ui.art

import android.content.Context
import coil3.ImageLoader
import coil3.decode.Decoder
import coil3.disk.DiskCache
import coil3.network.ktor3.KtorNetworkFetcherFactory
import io.ktor.client.HttpClient
import okio.Path.Companion.toOkioPath
import java.io.File

const val COVER_ART_CACHE_DIR = "cover_art"
const val COVER_ART_MAX_DISK_BYTES = 250L * 1024L * 1024L

/**
 * Creates Coil 3 [ImageLoader] configured with [CoverArtKeyer], [CoverArtFetcher.Factory],
 * and an isolated 250 MB LRU disk cache.
 */
object CoilImageLoaderFactory {
    fun create(
        context: Context,
        httpClient: HttpClient,
        coverArtKeyer: CoverArtKeyer,
        coverArtFetcherFactory: CoverArtFetcher.Factory,
        extraDecoderFactory: Decoder.Factory? = null,
    ): ImageLoader {
        val cacheDir = File(context.applicationContext.cacheDir, COVER_ART_CACHE_DIR)
        return ImageLoader.Builder(context.applicationContext)
            .components {
                extraDecoderFactory?.let { add(it) }
                add(coverArtKeyer)
                add(coverArtFetcherFactory)
                add(KtorNetworkFetcherFactory(httpClient = { httpClient }))
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.toOkioPath())
                    .maxSizeBytes(COVER_ART_MAX_DISK_BYTES)
                    .build()
            }
            .build()
    }
}
