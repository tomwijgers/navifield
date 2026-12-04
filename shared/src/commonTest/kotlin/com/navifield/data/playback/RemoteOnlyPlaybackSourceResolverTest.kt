package com.navifield.data.playback

import com.navifield.domain.model.AppResult
import com.navifield.domain.model.AudioCodec
import com.navifield.domain.model.DomainError
import com.navifield.domain.model.NetworkTransport
import com.navifield.domain.model.ResolvedMediaSource
import com.navifield.domain.model.StreamQualityConfig
import com.navifield.domain.model.Track
import com.navifield.domain.playback.StreamUrlBuilder
import com.navifield.domain.repository.ConnectivityObserver
import com.navifield.domain.repository.PlaybackSettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RemoteOnlyPlaybackSourceResolverTest {
    @Test
    fun selectsWifiQualityForWifiAndOtherTransports() =
        runTest {
            val urlBuilder = FakeStreamUrlBuilder()
            val settings =
                FakePlaybackSettingsRepository(
                    wifi = StreamQualityConfig(StreamQualityConfig.Mode.ORIGINAL_RAW),
                    cellular = StreamQualityConfig(StreamQualityConfig.Mode.TRANSCODED, AudioCodec.OPUS, 192),
                )
            val connectivity = FakeConnectivityObserver(NetworkTransport.WIFI)
            val resolver = RemoteOnlyPlaybackSourceResolver(urlBuilder, settings, connectivity)
            val track = sampleTrack()

            val wifiResolved = resolver.resolve(track, isOnline = true)
            assertTrue(wifiResolved is ResolvedMediaSource.RemoteStream)
            assertEquals("https://server/stream?id=tr-1&mode=ORIGINAL_RAW", wifiResolved.url)
            assertEquals("FLAC 980 kbps", wifiResolved.qualityLabel)

            connectivity.transport.value = NetworkTransport.OTHER
            val otherResolved = resolver.resolve(track, isOnline = true)
            assertTrue(otherResolved is ResolvedMediaSource.RemoteStream)
            assertEquals("https://server/stream?id=tr-1&mode=ORIGINAL_RAW", otherResolved.url)
        }

    @Test
    fun selectsCellularQualityForCellularTransport() =
        runTest {
            val urlBuilder = FakeStreamUrlBuilder()
            val settings =
                FakePlaybackSettingsRepository(
                    wifi = StreamQualityConfig(StreamQualityConfig.Mode.ORIGINAL_RAW),
                    cellular = StreamQualityConfig(StreamQualityConfig.Mode.TRANSCODED, AudioCodec.OPUS, 192),
                )
            val connectivity = FakeConnectivityObserver(NetworkTransport.CELLULAR)
            val resolver = RemoteOnlyPlaybackSourceResolver(urlBuilder, settings, connectivity)

            val resolved = resolver.resolve(sampleTrack(), isOnline = true)
            assertTrue(resolved is ResolvedMediaSource.RemoteStream)
            assertEquals("https://server/stream?id=tr-1&mode=TRANSCODED&codec=OPUS&br=192", resolved.url)
            assertEquals("OPUS 192 kbps", resolved.qualityLabel)
        }

    @Test
    fun returnsUnavailableOfflineWhenOfflineOrTransportIsNoneOrSigningFails() =
        runTest {
            val urlBuilder = FakeStreamUrlBuilder()
            val settings = FakePlaybackSettingsRepository()
            val connectivity = FakeConnectivityObserver(NetworkTransport.WIFI)
            val resolver = RemoteOnlyPlaybackSourceResolver(urlBuilder, settings, connectivity)
            val track = sampleTrack()

            assertEquals(ResolvedMediaSource.UnavailableOffline, resolver.resolve(track, isOnline = false))
            assertEquals(0, urlBuilder.buildCalls)

            connectivity.transport.value = NetworkTransport.NONE
            assertEquals(ResolvedMediaSource.UnavailableOffline, resolver.resolve(track, isOnline = true))
            assertEquals(0, urlBuilder.buildCalls)

            connectivity.transport.value = NetworkTransport.WIFI
            urlBuilder.failWith = DomainError.Unauthorized
            assertEquals(ResolvedMediaSource.Error(DomainError.Unauthorized), resolver.resolve(track, isOnline = true))
        }

    private fun sampleTrack() =
        Track(
            id = "tr-1",
            albumId = "al-1",
            artistId = "ar-1",
            title = "Track",
            artistName = "Artist",
            albumTitle = "Album",
            durationSec = 200,
            trackNumber = 1,
            discNumber = 1,
            genre = "Rock",
            year = 2024,
            bitRateKbps = 980,
            suffix = "flac",
            sizeBytes = 25_000_000L,
            coverArtId = "cov-1",
            createdAt = null,
            isStarred = false,
        )

    private class FakeStreamUrlBuilder : StreamUrlBuilder {
        var buildCalls = 0
        var failWith: DomainError? = null

        override suspend fun buildStreamUrl(
            trackId: String,
            quality: StreamQualityConfig,
        ): AppResult<String> {
            buildCalls++
            failWith?.let { return AppResult.Failure(it) }
            val suffix =
                if (quality.mode == StreamQualityConfig.Mode.ORIGINAL_RAW) {
                    "mode=ORIGINAL_RAW"
                } else {
                    "mode=TRANSCODED&codec=${quality.codec.name}&br=${quality.maxBitrateKbps}"
                }
            return AppResult.Success("https://server/stream?id=$trackId&$suffix")
        }

        override fun formatQualityLabel(
            quality: StreamQualityConfig,
            track: Track?,
        ): String =
            if (quality.mode == StreamQualityConfig.Mode.ORIGINAL_RAW) {
                "FLAC 980 kbps"
            } else {
                "${quality.codec.name} ${quality.maxBitrateKbps} kbps"
            }
    }

    private class FakePlaybackSettingsRepository(
        wifi: StreamQualityConfig = StreamQualityConfig(StreamQualityConfig.Mode.ORIGINAL_RAW),
        cellular: StreamQualityConfig = StreamQualityConfig(StreamQualityConfig.Mode.TRANSCODED, AudioCodec.OPUS, 192),
    ) : PlaybackSettingsRepository {
        private val wifiFlow = MutableStateFlow(wifi)
        private val cellularFlow = MutableStateFlow(cellular)

        override fun observeWifiStreamQuality(): Flow<StreamQualityConfig> = wifiFlow

        override suspend fun setWifiStreamQuality(config: StreamQualityConfig) {
            wifiFlow.value = config
        }

        override suspend fun updateWifiStreamQuality(transform: (StreamQualityConfig) -> StreamQualityConfig) {
            wifiFlow.value = transform(wifiFlow.value)
        }

        override fun observeCellularStreamQuality(): Flow<StreamQualityConfig> = cellularFlow

        override suspend fun setCellularStreamQuality(config: StreamQualityConfig) {
            cellularFlow.value = config
        }

        override suspend fun updateCellularStreamQuality(transform: (StreamQualityConfig) -> StreamQualityConfig) {
            cellularFlow.value = transform(cellularFlow.value)
        }
    }

    private class FakeConnectivityObserver(
        initialTransport: NetworkTransport,
    ) : ConnectivityObserver {
        val transport = MutableStateFlow(initialTransport)
        private val online = MutableStateFlow(initialTransport != NetworkTransport.NONE)

        override fun observeIsOnline(): Flow<Boolean> = online

        override suspend fun isCurrentlyOnline(): Boolean = transport.value != NetworkTransport.NONE

        override fun observeTransport(): Flow<NetworkTransport> = transport

        override suspend fun currentTransport(): NetworkTransport = transport.value
    }
}
