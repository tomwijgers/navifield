package com.navifield.data.sync

import com.navifield.data.local.dao.AlbumSyncSnapshot
import com.navifield.data.network.mapper.StarredIds
import com.navifield.domain.model.Album
import com.navifield.domain.model.Artist
import com.navifield.domain.model.Genre
import com.navifield.domain.model.ServerPlaylist
import com.navifield.domain.model.ServerPlaylistTrack
import com.navifield.domain.model.SyncState
import com.navifield.domain.model.Track

data class CatalogCounts(
    val artistCount: Int,
    val albumCount: Int,
    val trackCount: Int,
    val playlistCount: Int,
    val genreCount: Int,
)

/**
 * Persistence boundary used by [DefaultCatalogSyncRepository] so sync logic stays testable in commonTest.
 */
interface CatalogLocalStore {
    suspend fun getSyncState(): SyncState?

    suspend fun saveSyncState(state: SyncState)

    suspend fun getAlbumSnapshots(): Map<String, AlbumSyncSnapshot>

    suspend fun getTrackIdsForAlbumIds(albumIds: Set<String>): Set<String>

    suspend fun upsertArtists(artists: List<Artist>)

    suspend fun upsertAlbumsPage(albums: List<Album>)

    suspend fun upsertAlbumWithTracks(
        album: Album,
        tracks: List<Track>,
    )

    suspend fun upsertGenres(genres: List<Genre>)

    suspend fun replacePlaylists(
        playlistsWithTracks: List<Pair<ServerPlaylist, List<ServerPlaylistTrack>>>,
    )

    suspend fun applyStarred(starred: StarredIds)

    suspend fun pruneMissing(
        activeArtistIds: Set<String>,
        activeAlbumIds: Set<String>,
        activeTrackIds: Set<String>,
        activeGenreNames: Set<String>,
        activePlaylistIds: Set<String>,
    )

    suspend fun pruneGenresAndPlaylists(
        activeGenreNames: Set<String>,
        activePlaylistIds: Set<String>,
    )

    suspend fun readCounts(): CatalogCounts
}
