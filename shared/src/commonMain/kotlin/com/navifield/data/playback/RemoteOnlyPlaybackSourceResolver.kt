package com.navifield.data.playback

import com.navifield.domain.model.AppResult
import com.navifield.domain.model.NetworkTransport
import com.navifield.domain.model.ResolvedMediaSource
import com.navifield.domain.model.Track
import com.navifield.domain.playback.PlaybackSourceResolver
import com.navifield.domain.playback.StreamUrlBuilder
import com.navifield.domain.repository.ConnectivityObserver
import com.navifield.domain.repository.PlaybackSettingsRepository
import kotlinx.coroutines.flow.first

/**
 * Online-only [PlaybackSourceResolver] selecting Wi-Fi or Cellular stream quality based on [NetworkTransport].
 */
class RemoteOnlyPlaybackSourceResolver(
    private val streamUrlBuilder: StreamUrlBuilder,
    private val playbackSettingsRepository: PlaybackSettingsRepository,
    private val connectivityObserver: ConnectivityObserver,
) : PlaybackSourceResolver {
    override suspend fun resolve(
        track: Track,
        isOnline: Boolean,
    ): ResolvedMediaSource {
        if (!isOnline) return ResolvedMediaSource.UnavailableOffline

        val quality =
            when (connectivityObserver.currentTransport()) {
                NetworkTransport.NONE -> return ResolvedMediaSource.UnavailableOffline
                NetworkTransport.CELLULAR -> playbackSettingsRepository.observeCellularStreamQuality().first()
                NetworkTransport.WIFI, NetworkTransport.OTHER ->
                    playbackSettingsRepository.observeWifiStreamQuality().first()
            }

        return when (val urlResult = streamUrlBuilder.buildStreamUrl(track.id, quality)) {
            is AppResult.Success ->
                ResolvedMediaSource.RemoteStream(
                    url = urlResult.value,
                    qualityLabel = streamUrlBuilder.formatQualityLabel(quality, track),
                )
            is AppResult.Failure -> ResolvedMediaSource.Error(urlResult.error)
        }
    }
}
