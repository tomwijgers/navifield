package com.navifield.domain.repository

import com.navifield.domain.model.Album
import com.navifield.domain.model.AppResult
import com.navifield.domain.model.Track
import kotlinx.coroutines.flow.Flow

interface FavoritesRepository {
    fun observeFavoriteTracks(limit: Int = 20): Flow<List<Track>>

    fun observeFavoriteAlbums(limit: Int = 20): Flow<List<Album>>

    fun observeFavoriteTrackIds(): Flow<Set<String>>

    suspend fun toggleTrackFavorite(trackId: String): AppResult<Boolean>

    suspend fun toggleAlbumFavorite(albumId: String): AppResult<Boolean>

    suspend fun flushPendingFavorites(): AppResult<Int>
}
