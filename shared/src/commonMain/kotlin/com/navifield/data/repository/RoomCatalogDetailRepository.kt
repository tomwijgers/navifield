package com.navifield.data.repository

import com.navifield.data.local.dao.CatalogDetailDao
import com.navifield.data.local.mapper.toDomain
import com.navifield.domain.model.AlbumDetail
import com.navifield.domain.model.ArtistDetail
import com.navifield.domain.model.PlaylistDetail
import com.navifield.domain.repository.CatalogDetailRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

/**
 * Pure Room-backed [CatalogDetailRepository] providing reactive Album, Artist, and Playlist details.
 */
class RoomCatalogDetailRepository(
    private val catalogDetailDao: CatalogDetailDao,
) : CatalogDetailRepository {
    override fun observeAlbumDetail(albumId: String): Flow<AlbumDetail?> =
        combine(
            catalogDetailDao.observeAlbumById(albumId),
            catalogDetailDao.observeTracksByAlbum(albumId),
        ) { albumEntity, trackEntities ->
            val album = albumEntity?.toDomain() ?: return@combine null
            val tracks = trackEntities.map { it.toDomain() }
            val computedDuration = tracks.sumOf { it.durationSec }.takeIf { it > 0 } ?: album.durationSec
            AlbumDetail(
                album = album,
                tracks = tracks,
                totalDurationSec = computedDuration,
            )
        }

    override fun observeArtistDetail(artistId: String): Flow<ArtistDetail?> =
        combine(
            catalogDetailDao.observeArtistById(artistId),
            catalogDetailDao.observeAlbumsByArtist(artistId),
            catalogDetailDao.observeTracksByArtist(artistId),
        ) { artistEntity, albumEntities, trackEntities ->
            val artist = artistEntity?.toDomain() ?: return@combine null
            ArtistDetail(
                artist = artist,
                albums = albumEntities.map { it.toDomain() },
                tracks = trackEntities.map { it.toDomain() },
            )
        }

    override fun observePlaylistDetail(playlistId: String): Flow<PlaylistDetail?> =
        combine(
            catalogDetailDao.observePlaylistById(playlistId),
            catalogDetailDao.observeTracksForPlaylist(playlistId),
        ) { playlistEntity, trackEntities ->
            val playlist = playlistEntity?.toDomain() ?: return@combine null
            val tracks = trackEntities.map { it.toDomain() }
            val computedDuration = tracks.sumOf { it.durationSec }.takeIf { it > 0 } ?: playlist.durationSec
            val collageIds =
                if (playlist.coverArtId == null) {
                    tracks.mapNotNull { it.coverArtId?.takeIf(String::isNotBlank) }
                        .distinct()
                        .take(4)
                } else {
                    emptyList()
                }
            PlaylistDetail(
                id = playlist.id,
                name = playlist.name,
                coverArtId = playlist.coverArtId,
                collageCoverArtIds = collageIds,
                origin = playlist.origin,
                tracks = tracks,
                totalDurationSec = computedDuration,
            )
        }
}
