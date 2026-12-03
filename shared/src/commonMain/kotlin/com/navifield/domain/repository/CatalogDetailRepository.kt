package com.navifield.domain.repository

import com.navifield.domain.model.AlbumDetail
import com.navifield.domain.model.ArtistDetail
import com.navifield.domain.model.PlaylistDetail
import kotlinx.coroutines.flow.Flow

interface CatalogDetailRepository {
    fun observeAlbumDetail(albumId: String): Flow<AlbumDetail?>

    fun observeArtistDetail(artistId: String): Flow<ArtistDetail?>

    fun observePlaylistDetail(playlistId: String): Flow<PlaylistDetail?>
}
