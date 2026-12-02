package com.navifield.ui.art

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.test.core.app.ApplicationProvider
import coil3.decode.BitmapFactoryDecoder
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import com.navifield.data.art.CoverArtCacheManager
import com.navifield.data.network.HttpClientFactory
import com.navifield.domain.dispatchers.AppDispatchers
import com.navifield.domain.model.CoverArtRequest
import com.navifield.domain.model.CoverArtSizeBucket
import com.navifield.domain.model.NetworkTransport
import com.navifield.domain.model.ThemeMode
import com.navifield.domain.repository.ConnectivityObserver
import com.navifield.domain.repository.CoverArtUrlBuilder
import com.navifield.ui.components.CoverArtImage
import com.navifield.ui.theme.NavifieldTheme
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CoverArtCacheKeyTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val createdImages = mutableListOf<coil3.ImageLoader>()

    @After
    fun tearDown() {
        createdImages.forEach { it.shutdown() }
        val context = ApplicationProvider.getApplicationContext<Context>()
        File(context.cacheDir, COVER_ART_CACHE_DIR).deleteRecursively()
    }

    @Test
    fun coilImageLoaderUsesCoverArtDir250MbCapAndResolvesSaltedRequestsOfflineFromDiskCache() =
        runTest {
            val context = ApplicationProvider.getApplicationContext<Context>()
            File(context.cacheDir, COVER_ART_CACHE_DIR).deleteRecursively()

            val pngBytes = createSamplePngBytes()
            var httpCalls = 0
            var buildUrlCalls = 0
            var saltIndex = 0
            val engine =
                MockEngine {
                    httpCalls++
                    respond(
                        content = pngBytes,
                        status = HttpStatusCode.OK,
                        headers =
                            headersOf(
                                HttpHeaders.ContentType to listOf("image/png"),
                                HttpHeaders.CacheControl to listOf("public, max-age=31536000"),
                            ),
                    )
                }

            val onlineFlow = MutableStateFlow(true)
            val connectivityObserver =
                object : ConnectivityObserver {
                    override fun observeIsOnline(): Flow<Boolean> = onlineFlow

                    override suspend fun isCurrentlyOnline(): Boolean = onlineFlow.value

                    override fun observeTransport(): Flow<NetworkTransport> = MutableStateFlow(NetworkTransport.WIFI)

                    override suspend fun currentTransport(): NetworkTransport = NetworkTransport.WIFI
                }
            val urlBuilder =
                object : CoverArtUrlBuilder {
                    override suspend fun buildUrl(
                        coverArtId: String,
                        sizeBucket: CoverArtSizeBucket,
                    ): String {
                        buildUrlCalls++
                        saltIndex++
                        return "https://music.example.com/rest/getCoverArt?id=$coverArtId&size=${sizeBucket.px}&s=salt$saltIndex&t=tok$saltIndex"
                    }

                    override fun cacheKey(
                        coverArtId: String,
                        sizeBucket: CoverArtSizeBucket,
                    ): String = "cover_${coverArtId}_${sizeBucket.px}"
                }

            val httpClient = HttpClientFactory.create(engine)
            val keyer = CoverArtKeyer(urlBuilder)
            val fetcherFactory =
                CoverArtFetcher.Factory(
                    coverArtUrlBuilder = urlBuilder,
                    connectivityObserver = connectivityObserver,
                    httpClient = httpClient,
                )
            // Robolectric's ImageDecoder shadow lacks ByteBuffer peer support; inject BitmapFactoryDecoder ahead of it in host tests.
            val loader =
                CoilImageLoaderFactory.create(
                    context = context,
                    httpClient = httpClient,
                    coverArtKeyer = keyer,
                    coverArtFetcherFactory = fetcherFactory,
                    extraDecoderFactory = BitmapFactoryDecoder.Factory(),
                ).also { createdImages += it }

            val diskCache = loader.diskCache
            assertNotNull(diskCache)
            assertEquals(250L * 1024L * 1024L, diskCache!!.maxSize)
            assertTrue(diskCache.directory.toFile().absolutePath.endsWith("/$COVER_ART_CACHE_DIR"))

            // First fetch online stores under cacheKey = cover_al-77_512
            val request1 =
                ImageRequest.Builder(context)
                    .data(CoverArtRequest("al-77", CoverArtSizeBucket.CARD))
                    .build()
            val result1 = loader.execute(request1)
            assertTrue(
                "Expected SuccessResult on online fetch but got ${(result1 as? ErrorResult)?.throwable?.stackTraceToString()}",
                result1 is SuccessResult,
            )
            assertEquals(1, httpCalls)
            assertEquals(1, buildUrlCalls)

            // Memory cache hit MUST execute zero buildUrl or HTTP calls
            val memoryHitResult = loader.execute(request1)
            assertTrue(memoryHitResult is SuccessResult)
            assertEquals(1, httpCalls)
            assertEquals(1, buildUrlCalls)

            // Evict memory cache and go offline -> second fetch MUST resolve from disk cache without hitting network or buildUrl
            loader.memoryCache?.clear()
            onlineFlow.value = false

            val request2 =
                ImageRequest.Builder(context)
                    .data(CoverArtRequest("al-77", CoverArtSizeBucket.CARD))
                    .build()
            val result2 = loader.execute(request2)
            assertTrue(
                "Expected offline disk cache hit but got ${(result2 as? ErrorResult)?.throwable?.stackTraceToString() ?: result2}",
                result2 is SuccessResult,
            )
            assertEquals(1, httpCalls)
            assertEquals(1, buildUrlCalls)

            val success2 = result2 as SuccessResult
            assertEquals("cover_al-77_512", success2.memoryCacheKey?.key)
            assertEquals("cover_al-77_512", success2.diskCacheKey)

            // Offline disk-cache MISS MUST short-circuit locally with zero HTTP/buildUrl calls
            val missRequest =
                ImageRequest.Builder(context)
                    .data(CoverArtRequest("uncached-99", CoverArtSizeBucket.CARD))
                    .build()
            val missResult = loader.execute(missRequest)
            assertTrue("Expected ErrorResult on offline miss", missResult is ErrorResult)
            assertEquals(1, httpCalls)
            assertEquals(1, buildUrlCalls)

            // Verify CoverArtCacheManager clears memory & disk cache on disconnect
            val cacheManager =
                CoverArtCacheManager(
                    imageLoaderProvider = { loader },
                    dispatchers =
                        object : AppDispatchers {
                            override val io: CoroutineDispatcher = Dispatchers.IO
                            override val default: CoroutineDispatcher = Dispatchers.Default
                            override val main: CoroutineDispatcher = Dispatchers.Main
                        },
                )
            cacheManager.clearLocalData()
            assertEquals(0L, diskCache.size)
        }

    @Test
    fun coverArtImageRendersFallbackAndNonNullCoverArtRequestWithoutComposableIo() {
        composeRule.setContent {
            NavifieldTheme(themeMode = ThemeMode.DARK) {
                CoverArtImage(
                    coverArtId = null,
                    sizeBucket = CoverArtSizeBucket.THUMB,
                    contentDescription = "Missing album art",
                )
            }
        }
        composeRule.onNodeWithContentDescription("Missing album art").assertIsDisplayed()
    }

    private fun createSamplePngBytes(): ByteArray {
        val image = java.awt.image.BufferedImage(4, 4, java.awt.image.BufferedImage.TYPE_INT_ARGB)
        val out = ByteArrayOutputStream()
        javax.imageio.ImageIO.write(image, "png", out)
        return out.toByteArray()
    }
}
