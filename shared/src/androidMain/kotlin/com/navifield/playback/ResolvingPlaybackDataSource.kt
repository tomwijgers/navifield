package com.navifield.playback

import android.content.Context
import android.net.Uri
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import com.navifield.domain.model.DomainError
import com.navifield.domain.model.ResolvedMediaSource
import com.navifield.domain.model.StorageTier
import com.navifield.domain.model.Track
import com.navifield.domain.playback.PlaybackSourceResolver
import com.navifield.domain.repository.ConnectivityObserver
import kotlinx.coroutines.runBlocking
import okhttp3.Call
import java.io.File
import java.io.IOException
import java.io.InterruptedIOException
import java.util.concurrent.ConcurrentHashMap

data class ResolvedTrackInfo(
    val qualityLabel: String,
    val sourceTier: StorageTier?,
)

class OfflineTrackUnavailableException(
    val trackId: String,
    message: String = "Track $trackId is unavailable offline",
) : IOException(message)

class PlaybackSourceResolutionException(
    val domainError: DomainError,
    message: String = "Failed to resolve playback source",
) : IOException(message)

class TrackLookupRegistry {
    private val tracks = ConcurrentHashMap<String, Track>()

    fun register(items: List<Track>) {
        items.forEach { tracks[it.id] = it }
    }

    fun get(trackId: String): Track? = tracks[trackId]

    fun retainOnly(activeTrackIds: Set<String>) {
        tracks.keys.retainAll(activeTrackIds)
    }

    fun clear() {
        tracks.clear()
    }
}

class ResolvedTrackMetadataRegistry {
    private val resolved = ConcurrentHashMap<String, ResolvedTrackInfo>()

    fun put(
        trackId: String,
        info: ResolvedTrackInfo,
    ) {
        resolved[trackId] = info
    }

    fun get(trackId: String): ResolvedTrackInfo? = resolved[trackId]

    fun remove(trackId: String) {
        resolved.remove(trackId)
    }

    fun retainOnly(activeTrackIds: Set<String>) {
        resolved.keys.retainAll(activeTrackIds)
    }

    fun clear() {
        resolved.clear()
    }
}

/**
 * Just-in-time Media3 [ResolvingDataSource] resolving `navifield://track/<id>` URIs only when
 * ExoPlayer opens the data source, supporting mid-queue transport transitions and offline sources.
 */
@UnstableApi
class ResolvingPlaybackDataSource private constructor() {
    class Factory(
        context: Context,
        okHttpCallFactory: Call.Factory,
        private val trackRegistry: TrackLookupRegistry,
        private val resolvedMetadataRegistry: ResolvedTrackMetadataRegistry,
        private val playbackSourceResolver: PlaybackSourceResolver,
        private val connectivityObserver: ConnectivityObserver,
    ) : DataSource.Factory {
        private val upstreamFactory =
            DefaultDataSource.Factory(
                context.applicationContext,
                OkHttpDataSource.Factory(okHttpCallFactory),
            )

        val resolver: ResolvingDataSource.Resolver =
            ResolvingDataSource.Resolver { dataSpec: DataSpec ->
                val trackId =
                    Media3MetadataMapper.parseTrackId(dataSpec.uri)
                        ?: return@Resolver dataSpec
                val track =
                    trackRegistry.get(trackId)
                        ?: run {
                            resolvedMetadataRegistry.remove(trackId)
                            throw OfflineTrackUnavailableException(trackId, "Track $trackId not found in playback registry")
                        }
                val source =
                    try {
                        runBlocking {
                            playbackSourceResolver.resolve(
                                track = track,
                                isOnline = connectivityObserver.isCurrentlyOnline(),
                            )
                        }
                    } catch (e: InterruptedException) {
                        Thread.currentThread().interrupt()
                        throw InterruptedIOException("Playback source resolution interrupted").apply { initCause(e) }
                    }
                when (source) {
                    is ResolvedMediaSource.RemoteStream -> {
                        resolvedMetadataRegistry.put(
                            trackId,
                            ResolvedTrackInfo(qualityLabel = source.qualityLabel, sourceTier = null),
                        )
                        dataSpec.withUri(Uri.parse(source.url))
                    }
                    is ResolvedMediaSource.LocalFile -> {
                        resolvedMetadataRegistry.put(
                            trackId,
                            ResolvedTrackInfo(qualityLabel = source.qualityLabel, sourceTier = source.tier),
                        )
                        dataSpec.withUri(Uri.fromFile(File(source.filePath)))
                    }
                    is ResolvedMediaSource.Error -> {
                        resolvedMetadataRegistry.remove(trackId)
                        throw PlaybackSourceResolutionException(source.error)
                    }
                    ResolvedMediaSource.UnavailableOffline -> {
                        resolvedMetadataRegistry.remove(trackId)
                        throw OfflineTrackUnavailableException(trackId)
                    }
                }
            }

        private val resolvingFactory = ResolvingDataSource.Factory(upstreamFactory, resolver)

        override fun createDataSource(): DataSource = resolvingFactory.createDataSource()
    }
}
