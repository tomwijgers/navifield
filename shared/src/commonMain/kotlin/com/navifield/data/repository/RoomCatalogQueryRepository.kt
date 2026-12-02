package com.navifield.data.repository

import com.navifield.data.local.dao.CatalogQueryDao
import com.navifield.data.local.mapper.toDomain
import com.navifield.domain.model.Album
import com.navifield.domain.model.CatalogSearchResult
import com.navifield.domain.model.LibraryFilter
import com.navifield.domain.model.LibraryItems
import com.navifield.domain.model.LibrarySort
import com.navifield.domain.model.ServerPlaylist
import com.navifield.domain.repository.CatalogQueryRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/**
 * Pure Room-backed [CatalogQueryRepository] delivering offline search, library browsing, and Home shelves.
 */
class RoomCatalogQueryRepository(
    private val catalogQueryDao: CatalogQueryDao,
) : CatalogQueryRepository {
    override fun searchCatalog(
        query: String,
        genre: String?,
    ): Flow<CatalogSearchResult> {
        val pattern = toLikePatternOrNull(query)
        val normalizedGenre = genre?.trim()?.takeIf { it.isNotEmpty() }
        if (pattern == null && normalizedGenre == null) {
            return flowOf(CatalogSearchResult())
        }
        return combine(
            catalogQueryDao.searchTracks(pattern, normalizedGenre).map { list -> list.map { it.toDomain() } },
            catalogQueryDao.searchAlbums(pattern, normalizedGenre).map { list -> list.map { it.toDomain() } },
            catalogQueryDao.searchArtists(pattern, normalizedGenre).map { list -> list.map { it.toDomain() } },
            catalogQueryDao.searchPlaylists(pattern, normalizedGenre).map { list -> list.map { it.toDomain() } },
        ) { tracks, albums, artists, playlists ->
            CatalogSearchResult(
                tracks = tracks,
                albums = albums,
                artists = artists,
                playlists = playlists,
            )
        }
    }

    override fun observeLibrary(
        filter: LibraryFilter,
        sort: LibrarySort,
        offlineOnly: Boolean,
    ): Flow<LibraryItems> {
        if (offlineOnly || filter == LibraryFilter.DOWNLOADED) {
            return flowOf(
                when (filter) {
                    LibraryFilter.PLAYLISTS -> LibraryItems.Playlists(emptyList())
                    LibraryFilter.ALBUMS -> LibraryItems.Albums(emptyList())
                    LibraryFilter.ARTISTS -> LibraryItems.Artists(emptyList())
                    LibraryFilter.DOWNLOADED -> LibraryItems.Downloaded(emptyList())
                    LibraryFilter.FAVORITES -> LibraryItems.Favorites(emptyList(), emptyList())
                },
            )
        }

        return when (filter) {
            LibraryFilter.PLAYLISTS -> {
                val flow =
                    when (sort) {
                        LibrarySort.RECENTS -> catalogQueryDao.observePlaylistsByRecents()
                        LibrarySort.ALPHABETICAL -> catalogQueryDao.observePlaylistsByAlpha()
                    }
                flow.map { items -> LibraryItems.Playlists(items.map { it.toDomain() }) }
            }
            LibraryFilter.ALBUMS -> {
                val flow =
                    when (sort) {
                        LibrarySort.RECENTS -> catalogQueryDao.observeAlbumsByRecents()
                        LibrarySort.ALPHABETICAL -> catalogQueryDao.observeAlbumsByAlpha()
                    }
                flow.map { items -> LibraryItems.Albums(items.map { it.toDomain() }) }
            }
            LibraryFilter.ARTISTS -> {
                val flow =
                    when (sort) {
                        LibrarySort.RECENTS -> catalogQueryDao.observeArtistsByRecents()
                        LibrarySort.ALPHABETICAL -> catalogQueryDao.observeArtistsByAlpha()
                    }
                flow.map { items -> LibraryItems.Artists(items.map { it.toDomain() }) }
            }
            LibraryFilter.FAVORITES -> {
                val albumsFlow =
                    when (sort) {
                        LibrarySort.RECENTS -> catalogQueryDao.observeStarredAlbumsByRecents()
                        LibrarySort.ALPHABETICAL -> catalogQueryDao.observeStarredAlbumsByAlpha()
                    }
                val tracksFlow =
                    when (sort) {
                        LibrarySort.RECENTS -> catalogQueryDao.observeStarredTracksByRecents()
                        LibrarySort.ALPHABETICAL -> catalogQueryDao.observeStarredTracksByAlpha()
                    }
                combine(albumsFlow, tracksFlow) { albums, tracks ->
                    LibraryItems.Favorites(
                        albums = albums.map { it.toDomain() },
                        tracks = tracks.map { it.toDomain() },
                    )
                }
            }
            LibraryFilter.DOWNLOADED -> flowOf(LibraryItems.Downloaded(emptyList()))
        }
    }

    override fun observeGenres(): Flow<List<String>> = catalogQueryDao.observeGenreNames()

    override fun observeRecentlyAddedAlbums(limit: Int): Flow<List<Album>> =
        catalogQueryDao.observeRecentlyAddedAlbums(limit).map { items -> items.map { it.toDomain() } }

    override fun observeServerPlaylists(limit: Int): Flow<List<ServerPlaylist>> =
        catalogQueryDao.observeRecentServerPlaylists(limit).map { items -> items.map { it.toDomain() } }

    private fun toLikePatternOrNull(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        val escaped =
            buildString(trimmed.length + 4) {
                for (ch in trimmed) {
                    when (ch) {
                        '\\', '%', '_' -> {
                            append('\\')
                            append(ch)
                        }
                        else -> append(ch)
                    }
                }
            }
        return "%$escaped%"
    }
}
