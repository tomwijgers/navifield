package com.navifield.data.local.dao

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.navifield.data.local.entity.AlbumEntity
import com.navifield.data.local.entity.ArtistEntity
import com.navifield.data.local.entity.GenreEntity
import com.navifield.data.local.entity.ServerPlaylistEntity
import com.navifield.data.local.entity.ServerPlaylistTrackEntity
import com.navifield.data.local.entity.SyncStateEntity
import com.navifield.data.local.entity.TrackEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.datetime.Instant

data class AlbumSyncSnapshot(
    @ColumnInfo(name = "id")
    val id: String,
    @ColumnInfo(name = "song_count")
    val songCount: Int,
    @ColumnInfo(name = "created_at_ms")
    val createdAt: Instant?,
    @ColumnInfo(name = "actual_track_count")
    val actualTrackCount: Int = 0,
)

data class StarredTimestampRow(
    @ColumnInfo(name = "id")
    val id: String,
    @ColumnInfo(name = "starred_at_ms")
    val starredAtMs: Long?,
)

@Dao
interface CatalogDao {
    @Upsert
    suspend fun upsertArtists(artists: List<ArtistEntity>)

    @Upsert
    suspend fun upsertAlbums(albums: List<AlbumEntity>)

    @Upsert
    suspend fun upsertTracks(tracks: List<TrackEntity>)

    @Upsert
    suspend fun upsertGenres(genres: List<GenreEntity>)

    @Upsert
    suspend fun upsertPlaylists(playlists: List<ServerPlaylistEntity>)

    @Upsert
    suspend fun upsertPlaylistTracks(tracks: List<ServerPlaylistTrackEntity>)

    @Upsert
    suspend fun upsertSyncState(syncState: SyncStateEntity)

    @Query(
        """
        SELECT a.id, a.song_count, a.created_at_ms, COUNT(t.id) AS actual_track_count
        FROM albums a
        LEFT JOIN tracks t ON t.album_id = a.id
        GROUP BY a.id
        """,
    )
    suspend fun selectAlbumSyncSnapshots(): List<AlbumSyncSnapshot>

    @Query("SELECT id FROM artists")
    suspend fun selectAllArtistIds(): List<String>

    @Query("SELECT id FROM albums")
    suspend fun selectAllAlbumIds(): List<String>

    @Query("SELECT id FROM tracks")
    suspend fun selectAllTrackIds(): List<String>

    @Query("SELECT id FROM tracks WHERE album_id IN (:albumIds)")
    suspend fun selectTrackIdsByAlbumIds(albumIds: List<String>): List<String>

    @Query("SELECT id FROM tracks WHERE album_id = :albumId")
    suspend fun selectTrackIdsForAlbum(albumId: String): List<String>

    @Query("SELECT id FROM artists WHERE is_starred = 1")
    suspend fun selectStarredArtistIds(): List<String>

    @Query("SELECT id FROM albums WHERE is_starred = 1")
    suspend fun selectStarredAlbumIds(): List<String>

    @Query("SELECT id FROM tracks WHERE is_starred = 1")
    suspend fun selectStarredTrackIds(): List<String>

    @Query("SELECT id, starred_at_ms FROM artists WHERE is_starred = 1")
    suspend fun selectStarredArtistTimestamps(): List<StarredTimestampRow>

    @Query("SELECT id, starred_at_ms FROM albums WHERE is_starred = 1")
    suspend fun selectStarredAlbumTimestamps(): List<StarredTimestampRow>

    @Query("SELECT id, starred_at_ms FROM tracks WHERE is_starred = 1")
    suspend fun selectStarredTrackTimestamps(): List<StarredTimestampRow>

    @Query("SELECT name FROM genres")
    suspend fun selectAllGenreNames(): List<String>

    @Query("SELECT id FROM server_playlists")
    suspend fun selectAllPlaylistIds(): List<String>

    @Query("SELECT * FROM server_playlists WHERE id = :playlistId LIMIT 1")
    suspend fun getPlaylistById(playlistId: String): ServerPlaylistEntity?

    @Query("SELECT track_id FROM server_playlist_tracks WHERE playlist_id = :playlistId ORDER BY position ASC")
    suspend fun selectPlaylistTrackIds(playlistId: String): List<String>

    @Query("DELETE FROM artists WHERE id IN (:ids)")
    suspend fun deleteArtistsByIds(ids: List<String>)

    @Query("DELETE FROM albums WHERE id IN (:ids)")
    suspend fun deleteAlbumsByIds(ids: List<String>)

    @Query("DELETE FROM tracks WHERE id IN (:ids)")
    suspend fun deleteTracksByIds(ids: List<String>)

    @Query("DELETE FROM genres WHERE name IN (:names)")
    suspend fun deleteGenresByNames(names: List<String>)

    @Query("DELETE FROM server_playlists WHERE id IN (:ids)")
    suspend fun deletePlaylistsByIds(ids: List<String>)

    @Query("DELETE FROM server_playlist_tracks WHERE playlist_id = :playlistId")
    suspend fun deletePlaylistTracks(playlistId: String)

    @Query("UPDATE artists SET is_starred = 0")
    suspend fun clearAllArtistStars()

    @Query("UPDATE artists SET is_starred = 1 WHERE id IN (:ids)")
    suspend fun markArtistsStarred(ids: List<String>)

    @Query("UPDATE artists SET is_starred = 1, starred_at_ms = COALESCE(starred_at_ms, :starredAtMs) WHERE id IN (:ids)")
    suspend fun markArtistsStarredWithTimestamp(
        ids: List<String>,
        starredAtMs: Long,
    )

    @Query("UPDATE artists SET starred_at_ms = NULL WHERE is_starred = 0 AND starred_at_ms IS NOT NULL")
    suspend fun clearUnstarredArtistTimestamps()

    @Query("UPDATE albums SET is_starred = 0")
    suspend fun clearAllAlbumStars()

    @Query("UPDATE albums SET is_starred = 1 WHERE id IN (:ids)")
    suspend fun markAlbumsStarred(ids: List<String>)

    @Query("UPDATE albums SET is_starred = 1, starred_at_ms = COALESCE(starred_at_ms, :starredAtMs) WHERE id IN (:ids)")
    suspend fun markAlbumsStarredWithTimestamp(
        ids: List<String>,
        starredAtMs: Long,
    )

    @Query("UPDATE albums SET starred_at_ms = NULL WHERE is_starred = 0 AND starred_at_ms IS NOT NULL")
    suspend fun clearUnstarredAlbumTimestamps()

    @Query("UPDATE tracks SET is_starred = 0")
    suspend fun clearAllTrackStars()

    @Query("UPDATE tracks SET is_starred = 1 WHERE id IN (:ids)")
    suspend fun markTracksStarred(ids: List<String>)

    @Query("UPDATE tracks SET is_starred = 1, starred_at_ms = COALESCE(starred_at_ms, :starredAtMs) WHERE id IN (:ids)")
    suspend fun markTracksStarredWithTimestamp(
        ids: List<String>,
        starredAtMs: Long,
    )

    @Query("UPDATE tracks SET starred_at_ms = NULL WHERE is_starred = 0 AND starred_at_ms IS NOT NULL")
    suspend fun clearUnstarredTrackTimestamps()

    @Query("SELECT * FROM sync_state WHERE id = :id LIMIT 1")
    suspend fun getSyncState(id: Int = SyncStateEntity.SINGLETON_ID): SyncStateEntity?

    @Query("SELECT COUNT(*) FROM artists")
    suspend fun countArtists(): Int

    @Query("SELECT COUNT(*) FROM albums")
    suspend fun countAlbums(): Int

    @Query("SELECT COUNT(*) FROM tracks")
    suspend fun countTracks(): Int

    @Query("SELECT COUNT(*) FROM server_playlists")
    suspend fun countPlaylists(): Int

    @Query("SELECT COUNT(*) FROM genres")
    suspend fun countGenres(): Int

    @Query("SELECT is_starred FROM tracks WHERE id = :trackId LIMIT 1")
    suspend fun isTrackStarred(trackId: String): Boolean?

    @Query("UPDATE tracks SET is_starred = :isStarred, starred_at_ms = :starredAtMs WHERE id = :trackId")
    suspend fun setTrackStarred(
        trackId: String,
        isStarred: Boolean,
        starredAtMs: Long? = null,
    )

    @Query("SELECT is_starred FROM albums WHERE id = :albumId LIMIT 1")
    suspend fun isAlbumStarred(albumId: String): Boolean?

    @Query("UPDATE albums SET is_starred = :isStarred, starred_at_ms = :starredAtMs WHERE id = :albumId")
    suspend fun setAlbumStarred(
        albumId: String,
        isStarred: Boolean,
        starredAtMs: Long? = null,
    )

    @Query("SELECT id FROM tracks WHERE is_starred = 1")
    fun observeStarredTrackIds(): Flow<List<String>>
}
