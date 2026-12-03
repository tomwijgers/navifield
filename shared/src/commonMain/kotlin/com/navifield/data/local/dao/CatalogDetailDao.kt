package com.navifield.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import com.navifield.data.local.entity.AlbumEntity
import com.navifield.data.local.entity.ArtistEntity
import com.navifield.data.local.entity.ServerPlaylistEntity
import com.navifield.data.local.entity.TrackEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface CatalogDetailDao {
    @Query("SELECT * FROM albums WHERE id = :albumId LIMIT 1")
    fun observeAlbumById(albumId: String): Flow<AlbumEntity?>

    @Query("SELECT * FROM tracks WHERE album_id = :albumId ORDER BY disc_number ASC, track_number ASC, title COLLATE NOCASE ASC")
    fun observeTracksByAlbum(albumId: String): Flow<List<TrackEntity>>

    @Query("SELECT * FROM artists WHERE id = :artistId LIMIT 1")
    fun observeArtistById(artistId: String): Flow<ArtistEntity?>

    @Query("SELECT * FROM albums WHERE artist_id = :artistId ORDER BY year DESC, title COLLATE NOCASE ASC")
    fun observeAlbumsByArtist(artistId: String): Flow<List<AlbumEntity>>

    @Query("SELECT * FROM tracks WHERE artist_id = :artistId ORDER BY album_title COLLATE NOCASE ASC, disc_number ASC, track_number ASC, title COLLATE NOCASE ASC")
    fun observeTracksByArtist(artistId: String): Flow<List<TrackEntity>>

    @Query("SELECT * FROM server_playlists WHERE id = :playlistId LIMIT 1")
    fun observePlaylistById(playlistId: String): Flow<ServerPlaylistEntity?>

    @Query(
        """
        SELECT t.* FROM tracks t
        INNER JOIN server_playlist_tracks spt ON spt.track_id = t.id
        WHERE spt.playlist_id = :playlistId
        ORDER BY spt.position ASC
        """,
    )
    fun observeTracksForPlaylist(playlistId: String): Flow<List<TrackEntity>>
}
