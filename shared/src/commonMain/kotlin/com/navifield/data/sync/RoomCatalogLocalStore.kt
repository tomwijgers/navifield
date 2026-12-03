package com.navifield.data.sync

import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import com.navifield.data.local.NavifieldDatabase
import com.navifield.data.local.dao.AlbumSyncSnapshot
import com.navifield.data.local.dao.CatalogDao
import com.navifield.data.local.mapper.toDomain
import com.navifield.data.local.mapper.toEntity
import com.navifield.data.network.mapper.StarredIds
import com.navifield.domain.model.Album
import com.navifield.domain.model.Artist
import com.navifield.domain.model.Genre
import com.navifield.domain.model.ServerPlaylist
import com.navifield.domain.model.ServerPlaylistTrack
import com.navifield.domain.model.SyncState
import com.navifield.domain.model.Track

private const val SQLITE_IN_CHUNK_SIZE = 500

/**
 * Room-backed transactional [CatalogLocalStore] using `@Upsert` and chunked SQLite parameter batches.
 */
class RoomCatalogLocalStore(
    private val database: NavifieldDatabase,
    private val catalogDao: CatalogDao,
) : CatalogLocalStore {
    override suspend fun getSyncState(): SyncState? = catalogDao.getSyncState()?.toDomain()

    override suspend fun saveSyncState(state: SyncState) {
        catalogDao.upsertSyncState(state.toEntity())
    }

    override suspend fun getAlbumSnapshots(): Map<String, AlbumSyncSnapshot> =
        catalogDao.selectAlbumSyncSnapshots().associateBy { it.id }

    override suspend fun getTrackIdsForAlbumIds(albumIds: Set<String>): Set<String> {
        if (albumIds.isEmpty()) return emptySet()
        val result = linkedSetOf<String>()
        albumIds.chunked(SQLITE_IN_CHUNK_SIZE).forEach { chunk ->
            result += catalogDao.selectTrackIdsByAlbumIds(chunk)
        }
        return result
    }

    override suspend fun upsertArtists(artists: List<Artist>) {
        if (artists.isEmpty()) return
        database.useWriterConnection { writer ->
            writer.immediateTransaction {
                val starredIds = catalogDao.selectStarredArtistIds().toHashSet()
                catalogDao.upsertArtists(
                    artists.map { artist ->
                        artist.copy(isStarred = artist.isStarred || artist.id in starredIds).toEntity()
                    },
                )
            }
        }
    }

    override suspend fun upsertAlbumsPage(albums: List<Album>) {
        if (albums.isEmpty()) return
        database.useWriterConnection { writer ->
            writer.immediateTransaction {
                val starredIds = catalogDao.selectStarredAlbumIds().toHashSet()
                catalogDao.upsertAlbums(
                    albums.map { album ->
                        album.copy(isStarred = album.isStarred || album.id in starredIds).toEntity()
                    },
                )
            }
        }
    }

    override suspend fun upsertAlbumWithTracks(
        album: Album,
        tracks: List<Track>,
    ) {
        database.useWriterConnection { writer ->
            writer.immediateTransaction {
                val starredAlbumIds = catalogDao.selectStarredAlbumIds().toHashSet()
                catalogDao.upsertAlbums(
                    listOf(album.copy(isStarred = album.isStarred || album.id in starredAlbumIds).toEntity()),
                )
                val existingTrackIds = catalogDao.selectTrackIdsForAlbum(album.id)
                val incomingTrackIds = tracks.mapTo(hashSetOf()) { it.id }
                val droppedTrackIds = existingTrackIds.filter { it !in incomingTrackIds }
                droppedTrackIds.chunked(SQLITE_IN_CHUNK_SIZE).forEach { chunk ->
                    catalogDao.deleteTracksByIds(chunk)
                }
                if (tracks.isNotEmpty()) {
                    val starredTrackIds = catalogDao.selectStarredTrackIds().toHashSet()
                    catalogDao.upsertTracks(
                        tracks.map { track ->
                            track.copy(isStarred = track.isStarred || track.id in starredTrackIds).toEntity()
                        },
                    )
                }
            }
        }
    }

    override suspend fun upsertGenres(genres: List<Genre>) {
        if (genres.isEmpty()) return
        database.useWriterConnection { writer ->
            writer.immediateTransaction {
                catalogDao.upsertGenres(genres.map { it.toEntity() })
            }
        }
    }

    override suspend fun replacePlaylists(
        playlistsWithTracks: List<Pair<ServerPlaylist, List<ServerPlaylistTrack>>>,
    ) {
        if (playlistsWithTracks.isEmpty()) return
        database.useWriterConnection { writer ->
            writer.immediateTransaction {
                catalogDao.upsertPlaylists(playlistsWithTracks.map { (playlist, _) -> playlist.toEntity() })
                playlistsWithTracks.forEach { (playlist, entries) ->
                    catalogDao.deletePlaylistTracks(playlist.id)
                    if (entries.isNotEmpty()) {
                        catalogDao.upsertPlaylistTracks(entries.map { it.toEntity() })
                    }
                }
            }
        }
    }

    override suspend fun applyStarred(starred: StarredIds) {
        database.useWriterConnection { writer ->
            writer.immediateTransaction {
                catalogDao.clearAllArtistStars()
                starred.artistIds.chunked(SQLITE_IN_CHUNK_SIZE).forEach { chunk ->
                    catalogDao.markArtistsStarred(chunk)
                }

                catalogDao.clearAllAlbumStars()
                starred.albumIds.chunked(SQLITE_IN_CHUNK_SIZE).forEach { chunk ->
                    catalogDao.markAlbumsStarred(chunk)
                }

                catalogDao.clearAllTrackStars()
                starred.trackIds.chunked(SQLITE_IN_CHUNK_SIZE).forEach { chunk ->
                    catalogDao.markTracksStarred(chunk)
                }
            }
        }
    }

    override suspend fun pruneMissing(
        activeArtistIds: Set<String>,
        activeAlbumIds: Set<String>,
        activeTrackIds: Set<String>,
        activeGenreNames: Set<String>,
        activePlaylistIds: Set<String>,
    ) {
        database.useWriterConnection { writer ->
            writer.immediateTransaction {
                pruneIds(
                    existing = catalogDao.selectAllArtistIds(),
                    active = activeArtistIds,
                    deleteChunk = { catalogDao.deleteArtistsByIds(it) },
                )
                pruneIds(
                    existing = catalogDao.selectAllAlbumIds(),
                    active = activeAlbumIds,
                    deleteChunk = { catalogDao.deleteAlbumsByIds(it) },
                )
                pruneIds(
                    existing = catalogDao.selectAllTrackIds(),
                    active = activeTrackIds,
                    deleteChunk = { catalogDao.deleteTracksByIds(it) },
                )
                pruneIds(
                    existing = catalogDao.selectAllGenreNames(),
                    active = activeGenreNames,
                    deleteChunk = { catalogDao.deleteGenresByNames(it) },
                )
                pruneIds(
                    existing = catalogDao.selectAllPlaylistIds(),
                    active = activePlaylistIds,
                    deleteChunk = { catalogDao.deletePlaylistsByIds(it) },
                )
            }
        }
    }

    override suspend fun pruneGenresAndPlaylists(
        activeGenreNames: Set<String>,
        activePlaylistIds: Set<String>,
    ) {
        database.useWriterConnection { writer ->
            writer.immediateTransaction {
                pruneIds(
                    existing = catalogDao.selectAllGenreNames(),
                    active = activeGenreNames,
                    deleteChunk = { catalogDao.deleteGenresByNames(it) },
                )
                pruneIds(
                    existing = catalogDao.selectAllPlaylistIds(),
                    active = activePlaylistIds,
                    deleteChunk = { catalogDao.deletePlaylistsByIds(it) },
                )
            }
        }
    }

    override suspend fun readCounts(): CatalogCounts =
        CatalogCounts(
            artistCount = catalogDao.countArtists(),
            albumCount = catalogDao.countAlbums(),
            trackCount = catalogDao.countTracks(),
            playlistCount = catalogDao.countPlaylists(),
            genreCount = catalogDao.countGenres(),
        )

    private suspend inline fun pruneIds(
        existing: List<String>,
        active: Set<String>,
        deleteChunk: (List<String>) -> Unit,
    ) {
        val toDelete = existing.filter { it !in active }
        toDelete.chunked(SQLITE_IN_CHUNK_SIZE).forEach { chunk ->
            deleteChunk(chunk)
        }
    }
}
