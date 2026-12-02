package com.navifield.domain.repository

import com.navifield.domain.model.Album
import com.navifield.domain.model.CatalogSearchResult
import com.navifield.domain.model.LibraryFilter
import com.navifield.domain.model.LibraryItems
import com.navifield.domain.model.LibrarySort
import com.navifield.domain.model.ServerPlaylist
import kotlinx.coroutines.flow.Flow

interface CatalogQueryRepository {
    fun searchCatalog(
        query: String,
        genre: String?,
    ): Flow<CatalogSearchResult>

    fun observeLibrary(
        filter: LibraryFilter,
        sort: LibrarySort,
        offlineOnly: Boolean,
    ): Flow<LibraryItems>

    fun observeGenres(): Flow<List<String>>

    fun observeRecentlyAddedAlbums(limit: Int = 20): Flow<List<Album>>

    fun observeServerPlaylists(limit: Int = 20): Flow<List<ServerPlaylist>>
}
