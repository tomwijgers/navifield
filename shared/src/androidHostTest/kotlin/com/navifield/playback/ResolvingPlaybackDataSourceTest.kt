package com.navifield.playback

import android.content.Context
import android.net.Uri
import androidx.media3.datasource.DataSpec
import androidx.test.core.app.ApplicationProvider
import com.navifield.domain.model.DomainError
import com.navifield.domain.model.NetworkTransport
import com.navifield.domain.model.ResolvedMediaSource
import com.navifield.domain.model.StorageTier
import com.navifield.domain.model.Track
import com.navifield.domain.playback.PlaybackSourceResolver
import com.navifield.domain.repository.ConnectivityObserver
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ResolvingPlaybackDataSourceTest {
    @Test
    fun resolvesRemoteStreamJustInTimeAndCapturesQualityLabel() {
        val track = sampleTrack("tr-1")
        val registry = TrackLookupRegistry().apply { register(listOf(track)) }
        val resolvedStore = ResolvedTrackMetadataRegistry()
        val resolver =
            FakePlaybackSourceResolver { _, isOnline ->
                if (isOnline) {
                    ResolvedMediaSource.RemoteStream(
                        url = "https://music.example.com/rest/stream?id=tr-1&format=opus",
                        qualityLabel = "OPUS 192 kbps",
                    )
                } else {
                    ResolvedMediaSource.UnavailableOffline
                }
            }
        val factory =
            ResolvingPlaybackDataSource.Factory(
                context = ApplicationProvider.getApplicationContext<Context>(),
                okHttpCallFactory = OkHttpClient(),
                trackRegistry = registry,
                resolvedMetadataRegistry = resolvedStore,
                playbackSourceResolver = resolver,
                connectivityObserver = FakeConnectivity(online = true),
            )

        val resolvedSpec =
            factory.resolver.resolveDataSpec(
                DataSpec(Uri.parse("navifield://track/tr-1")),
            )

        assertEquals("https://music.example.com/rest/stream?id=tr-1&format=opus", resolvedSpec.uri.toString())
        assertEquals(
            ResolvedTrackInfo(qualityLabel = "OPUS 192 kbps", sourceTier = null),
            resolvedStore.get("tr-1"),
        )
    }

    @Test
    fun resolvesLocalFileUriAndCapturesStorageTier() {
        val track = sampleTrack("tr-2")
        val registry = TrackLookupRegistry().apply { register(listOf(track)) }
        val resolvedStore = ResolvedTrackMetadataRegistry()
        val localFile = File("/data/user/0/com.navifield.app/files/offline_verified/tr-2.flac")
        val resolver =
            FakePlaybackSourceResolver { _, _ ->
                ResolvedMediaSource.LocalFile(
                    filePath = localFile.absolutePath,
                    tier = StorageTier.PERMANENT,
                    qualityLabel = "FLAC 980 kbps",
                )
            }
        val factory =
            ResolvingPlaybackDataSource.Factory(
                context = ApplicationProvider.getApplicationContext<Context>(),
                okHttpCallFactory = OkHttpClient(),
                trackRegistry = registry,
                resolvedMetadataRegistry = resolvedStore,
                playbackSourceResolver = resolver,
                connectivityObserver = FakeConnectivity(online = false),
            )

        val resolvedSpec =
            factory.resolver.resolveDataSpec(
                DataSpec(Uri.parse("navifield://track/tr-2")),
            )

        assertEquals(Uri.fromFile(localFile), resolvedSpec.uri)
        assertEquals(
            ResolvedTrackInfo(qualityLabel = "FLAC 980 kbps", sourceTier = StorageTier.PERMANENT),
            resolvedStore.get("tr-2"),
        )
    }

    @Test
    fun throwsOfflineTrackUnavailableExceptionWhenSourceIsUnavailableOffline() {
        val track = sampleTrack("tr-3")
        val registry = TrackLookupRegistry().apply { register(listOf(track)) }
        val resolvedStore =
            ResolvedTrackMetadataRegistry().apply {
                put("tr-3", ResolvedTrackInfo("OPUS 192 kbps", null))
            }
        val resolver =
            FakePlaybackSourceResolver { _, _ -> ResolvedMediaSource.UnavailableOffline }
        val factory =
            ResolvingPlaybackDataSource.Factory(
                context = ApplicationProvider.getApplicationContext<Context>(),
                okHttpCallFactory = OkHttpClient(),
                trackRegistry = registry,
                resolvedMetadataRegistry = resolvedStore,
                playbackSourceResolver = resolver,
                connectivityObserver = FakeConnectivity(online = false),
            )

        val thrown =
            assertThrows(OfflineTrackUnavailableException::class.java) {
                factory.resolver.resolveDataSpec(DataSpec(Uri.parse("navifield://track/tr-3")))
            }

        assertEquals("tr-3", thrown.trackId)
        assertNull(resolvedStore.get("tr-3"))
    }

    @Test
    fun throwsPlaybackSourceResolutionExceptionWhenResolverReturnsError() {
        val track = sampleTrack("tr-4")
        val registry = TrackLookupRegistry().apply { register(listOf(track)) }
        val resolvedStore = ResolvedTrackMetadataRegistry()
        val resolver =
            FakePlaybackSourceResolver { _, _ -> ResolvedMediaSource.Error(DomainError.Unauthorized) }
        val factory =
            ResolvingPlaybackDataSource.Factory(
                context = ApplicationProvider.getApplicationContext<Context>(),
                okHttpCallFactory = OkHttpClient(),
                trackRegistry = registry,
                resolvedMetadataRegistry = resolvedStore,
                playbackSourceResolver = resolver,
                connectivityObserver = FakeConnectivity(online = true),
            )

        val thrown =
            assertThrows(PlaybackSourceResolutionException::class.java) {
                factory.resolver.resolveDataSpec(DataSpec(Uri.parse("navifield://track/tr-4")))
            }

        assertEquals(DomainError.Unauthorized, thrown.domainError)
        assertNull(resolvedStore.get("tr-4"))
    }

    @Test
    fun wrapsInterruptedExceptionIntoInterruptedIoExceptionAndRetainsActiveRegistryIds() {
        val t1 = sampleTrack("tr-1")
        val t2 = sampleTrack("tr-2")
        val registry = TrackLookupRegistry().apply { register(listOf(t1, t2)) }
        val resolvedStore =
            ResolvedTrackMetadataRegistry().apply {
                put("tr-1", ResolvedTrackInfo("FLAC 980 kbps", null))
                put("tr-2", ResolvedTrackInfo("OPUS 192 kbps", null))
            }
        val interruptingResolver =
            FakePlaybackSourceResolver { _, _ -> throw InterruptedException("Loader cancelled") }
        val factory =
            ResolvingPlaybackDataSource.Factory(
                context = ApplicationProvider.getApplicationContext<Context>(),
                okHttpCallFactory = OkHttpClient(),
                trackRegistry = registry,
                resolvedMetadataRegistry = resolvedStore,
                playbackSourceResolver = interruptingResolver,
                connectivityObserver = FakeConnectivity(online = true),
            )

        try {
            assertThrows(java.io.InterruptedIOException::class.java) {
                factory.resolver.resolveDataSpec(DataSpec(Uri.parse("navifield://track/tr-1")))
            }
            assertEquals(true, Thread.currentThread().isInterrupted)
        } finally {
            Thread.interrupted()
        }

        registry.retainOnly(setOf("tr-2"))
        resolvedStore.retainOnly(setOf("tr-2"))
        assertNull(registry.get("tr-1"))
        assertEquals(t2, registry.get("tr-2"))
        assertNull(resolvedStore.get("tr-1"))
        assertEquals("OPUS 192 kbps", resolvedStore.get("tr-2")?.qualityLabel)
    }

    private fun sampleTrack(id: String) =
        Track(
            id = id,
            albumId = "al-1",
            artistId = "ar-1",
            title = "Song $id",
            artistName = "Artist",
            albumTitle = "Album",
            durationSec = 200,
            trackNumber = 1,
            discNumber = 1,
            genre = "Ambient",
            year = 2024,
            bitRateKbps = 980,
            suffix = "flac",
            sizeBytes = 10_000L,
            coverArtId = "cov-1",
            createdAt = null,
            isStarred = false,
        )

    private fun interface FakePlaybackSourceResolver : PlaybackSourceResolver

    private class FakeConnectivity(online: Boolean) : ConnectivityObserver {
        private val onlineFlow = MutableStateFlow(online)
        private val transportFlow = MutableStateFlow(if (online) NetworkTransport.WIFI else NetworkTransport.NONE)

        override fun observeIsOnline(): Flow<Boolean> = onlineFlow

        override suspend fun isCurrentlyOnline(): Boolean = onlineFlow.value

        override fun observeTransport(): Flow<NetworkTransport> = transportFlow

        override suspend fun currentTransport(): NetworkTransport = transportFlow.value
    }
}
