package com.navifield.playback

import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.navifield.domain.model.Track

/**
 * Maps domain [Track] instances to Media3 [MediaItem]s using non-secret `navifield://` placeholder URIs.
 */
object Media3MetadataMapper {
    private const val SCHEME = "navifield"
    private const val HOST_TRACK = "track"
    private const val HOST_COVER = "cover"
    private const val COVER_SIZE_PARAM = "size"
    private const val DEFAULT_COVER_SIZE_PX = "512"

    fun trackUri(trackId: String): Uri =
        Uri.Builder()
            .scheme(SCHEME)
            .authority(HOST_TRACK)
            .appendPath(trackId)
            .build()

    fun coverUri(coverArtId: String): Uri =
        Uri.Builder()
            .scheme(SCHEME)
            .authority(HOST_COVER)
            .appendPath(coverArtId)
            .appendQueryParameter(COVER_SIZE_PARAM, DEFAULT_COVER_SIZE_PX)
            .build()

    fun parseTrackId(uri: Uri?): String? {
        if (uri == null || uri.scheme != SCHEME || uri.host != HOST_TRACK) return null
        return uri.pathSegments.firstOrNull()?.takeIf { it.isNotBlank() }
    }

    fun parseCoverArtId(uri: Uri?): String? {
        if (uri == null || uri.scheme != SCHEME || uri.host != HOST_COVER) return null
        return uri.pathSegments.firstOrNull()?.takeIf { it.isNotBlank() }
    }

    fun toMediaItem(track: Track): MediaItem {
        val artworkUri =
            track.coverArtId
                ?.takeIf { it.isNotBlank() }
                ?.let(::coverUri)
        val metadata =
            MediaMetadata.Builder()
                .setTitle(track.title)
                .setArtist(track.artistName)
                .setAlbumTitle(track.albumTitle)
                .setTrackNumber(track.trackNumber.takeIf { it > 0 })
                .setDiscNumber(track.discNumber.takeIf { it > 0 })
                .setArtworkUri(artworkUri)
                .build()

        return MediaItem.Builder()
            .setMediaId(track.id)
            .setUri(trackUri(track.id))
            .setMediaMetadata(metadata)
            .build()
    }
}
