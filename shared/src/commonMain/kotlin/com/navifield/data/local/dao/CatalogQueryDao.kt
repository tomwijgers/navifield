package com.navifield.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import com.navifield.data.local.entity.AlbumEntity
import com.navifield.data.local.entity.ArtistEntity
import com.navifield.data.local.entity.ServerPlaylistEntity
import com.navifield.data.local.entity.TrackEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface CatalogQueryDao {
    @Query(
        """
        SELECT sp.* FROM server_playlists sp
        LEFT JOIN container_recency cr
          ON cr.container_type = 'SERVER_PLAYLIST' AND cr.container_id = sp.id
        ORDER BY (cr.last_played_at_ms IS NOT NULL) DESC, COALESCE(cr.last_played_at_ms, sp.changed_at_ms) DESC, sp.name COLLATE NOCASE ASC
        """,
    )
    fun observePlaylistsByRecents(): Flow<List<ServerPlaylistEntity>>

    @Query("SELECT * FROM server_playlists ORDER BY name COLLATE NOCASE ASC")
    fun observePlaylistsByAlpha(): Flow<List<ServerPlaylistEntity>>

    @Query("SELECT * FROM server_playlists ORDER BY changed_at_ms DESC, name COLLATE NOCASE ASC LIMIT :limit")
    fun observeRecentServerPlaylists(limit: Int): Flow<List<ServerPlaylistEntity>>

    @Query(
        """
        SELECT al.* FROM albums al
        LEFT JOIN container_recency cr
          ON cr.container_type = 'ALBUM' AND cr.container_id = al.id
        ORDER BY (cr.last_played_at_ms IS NOT NULL) DESC, COALESCE(cr.last_played_at_ms, al.created_at_ms) DESC, al.title COLLATE NOCASE ASC
        """,
    )
    fun observeAlbumsByRecents(): Flow<List<AlbumEntity>>

    @Query("SELECT * FROM albums ORDER BY title COLLATE NOCASE ASC")
    fun observeAlbumsByAlpha(): Flow<List<AlbumEntity>>

    @Query("SELECT * FROM albums ORDER BY created_at_ms DESC, title COLLATE NOCASE ASC LIMIT :limit")
    fun observeRecentlyAddedAlbums(limit: Int): Flow<List<AlbumEntity>>

    @Query(
        """
        SELECT ar.* FROM artists ar
        LEFT JOIN albums al ON al.artist_id = ar.id
        GROUP BY ar.id
        ORDER BY MAX(al.created_at_ms) DESC, ar.name COLLATE NOCASE ASC
        """,
    )
    fun observeArtistsByRecents(): Flow<List<ArtistEntity>>

    @Query("SELECT * FROM artists ORDER BY name COLLATE NOCASE ASC")
    fun observeArtistsByAlpha(): Flow<List<ArtistEntity>>

    @Query(
        "SELECT * FROM albums WHERE is_starred = 1 ORDER BY (starred_at_ms IS NOT NULL) DESC, starred_at_ms DESC, created_at_ms DESC, title COLLATE NOCASE ASC",
    )
    fun observeStarredAlbumsByRecents(): Flow<List<AlbumEntity>>

    @Query("SELECT * FROM albums WHERE is_starred = 1 ORDER BY title COLLATE NOCASE ASC")
    fun observeStarredAlbumsByAlpha(): Flow<List<AlbumEntity>>

    @Query(
        "SELECT * FROM tracks WHERE is_starred = 1 ORDER BY (starred_at_ms IS NOT NULL) DESC, starred_at_ms DESC, created_at_ms DESC, title COLLATE NOCASE ASC",
    )
    fun observeStarredTracksByRecents(): Flow<List<TrackEntity>>

    @Query("SELECT * FROM tracks WHERE is_starred = 1 ORDER BY title COLLATE NOCASE ASC")
    fun observeStarredTracksByAlpha(): Flow<List<TrackEntity>>

    @Query(
        "SELECT * FROM tracks WHERE is_starred = 1 ORDER BY (starred_at_ms IS NOT NULL) DESC, starred_at_ms DESC, created_at_ms DESC, title COLLATE NOCASE ASC LIMIT :limit",
    )
    fun observeFavoriteTracks(limit: Int): Flow<List<TrackEntity>>

    @Query(
        "SELECT * FROM albums WHERE is_starred = 1 ORDER BY (starred_at_ms IS NOT NULL) DESC, starred_at_ms DESC, created_at_ms DESC, title COLLATE NOCASE ASC LIMIT :limit",
    )
    fun observeFavoriteAlbums(limit: Int): Flow<List<AlbumEntity>>

    @Query("SELECT name FROM genres ORDER BY name COLLATE NOCASE ASC")
    fun observeGenreNames(): Flow<List<String>>

    @Query(
        """
        SELECT * FROM tracks
        WHERE (:genre IS NULL OR genre = :genre)
          AND (:pattern IS NULL OR title LIKE :pattern ESCAPE '\' OR artist_name LIKE :pattern ESCAPE '\' OR album_title LIKE :pattern ESCAPE '\')
        ORDER BY title COLLATE NOCASE ASC
        LIMIT 50
        """,
    )
    fun searchTracks(
        pattern: String?,
        genre: String?,
    ): Flow<List<TrackEntity>>

    @Query(
        """
        SELECT * FROM albums al
        WHERE (:genre IS NULL OR al.genre = :genre OR EXISTS (SELECT 1 FROM tracks t WHERE t.album_id = al.id AND t.genre = :genre))
          AND (:pattern IS NULL OR al.title LIKE :pattern ESCAPE '\' OR al.artist_name LIKE :pattern ESCAPE '\')
        ORDER BY al.title COLLATE NOCASE ASC
        LIMIT 50
        """,
    )
    fun searchAlbums(
        pattern: String?,
        genre: String?,
    ): Flow<List<AlbumEntity>>

    @Query(
        """
        SELECT * FROM artists ar
        WHERE (:genre IS NULL OR EXISTS (SELECT 1 FROM albums al WHERE al.artist_id = ar.id AND al.genre = :genre) OR EXISTS (SELECT 1 FROM tracks t WHERE t.artist_id = ar.id AND t.genre = :genre))
          AND (:pattern IS NULL OR ar.name LIKE :pattern ESCAPE '\')
        ORDER BY ar.name COLLATE NOCASE ASC
        LIMIT 50
        """,
    )
    fun searchArtists(
        pattern: String?,
        genre: String?,
    ): Flow<List<ArtistEntity>>

    @Query(
        """
        SELECT * FROM server_playlists sp
        WHERE (:genre IS NULL OR EXISTS (
            SELECT 1 FROM server_playlist_tracks spt
            INNER JOIN tracks t ON t.id = spt.track_id
            WHERE spt.playlist_id = sp.id AND t.genre = :genre
        ))
          AND (:pattern IS NULL OR sp.name LIKE :pattern ESCAPE '\')
        ORDER BY sp.name COLLATE NOCASE ASC
        LIMIT 50
        """,
    )
    fun searchPlaylists(
        pattern: String?,
        genre: String?,
    ): Flow<List<ServerPlaylistEntity>>
}
