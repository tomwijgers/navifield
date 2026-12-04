package com.navifield.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.navifield.data.local.entity.ContainerRecencyEntity
import com.navifield.data.local.entity.TrackEntity
import com.navifield.data.local.entity.TrackTelemetryEntity
import kotlinx.coroutines.flow.Flow

data class QuickResumeProjection(
    val id: String,
    val type: String,
    val title: String,
    val coverArtId: String?,
    val lastPlayedAtMs: Long,
)

@Dao
interface TelemetryDao {
    @Query(
        """
        INSERT INTO track_telemetry (track_id, play_count, completed_play_count, skip_count, last_played_at_ms)
        VALUES (:trackId, 1, 0, 0, :timestampMs)
        ON CONFLICT(track_id) DO UPDATE SET
            play_count = play_count + 1,
            last_played_at_ms = :timestampMs
        """,
    )
    suspend fun incrementPlayStarted(
        trackId: String,
        timestampMs: Long,
    )

    @Query(
        """
        INSERT INTO track_telemetry (track_id, play_count, completed_play_count, skip_count, last_played_at_ms)
        VALUES (:trackId, 0, 1, 0, :timestampMs)
        ON CONFLICT(track_id) DO UPDATE SET
            completed_play_count = completed_play_count + 1,
            last_played_at_ms = COALESCE(MAX(last_played_at_ms, :timestampMs), :timestampMs)
        """,
    )
    suspend fun incrementTrackCompleted(
        trackId: String,
        timestampMs: Long,
    )

    @Query(
        """
        INSERT INTO track_telemetry (track_id, play_count, completed_play_count, skip_count, last_played_at_ms)
        VALUES (:trackId, 0, 0, 1, NULL)
        ON CONFLICT(track_id) DO UPDATE SET
            skip_count = skip_count + 1
        """,
    )
    suspend fun incrementEarlySkip(trackId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertContainerRecency(entity: ContainerRecencyEntity)

    @Query("SELECT * FROM track_telemetry")
    suspend fun getAllTelemetry(): List<TrackTelemetryEntity>

    @Query(
        """
        SELECT t.* FROM tracks t
        INNER JOIN track_telemetry tt ON t.id = tt.track_id
        WHERE tt.play_count > 0
        ORDER BY tt.play_count DESC, tt.last_played_at_ms DESC, t.title COLLATE NOCASE ASC
        LIMIT :limit
        """,
    )
    fun observeMostPlayed(limit: Int): Flow<List<TrackEntity>>

    @Query(
        """
        SELECT t.* FROM tracks t
        INNER JOIN track_telemetry tt ON t.id = tt.track_id
        WHERE tt.last_played_at_ms IS NOT NULL
        ORDER BY tt.last_played_at_ms DESC, t.title COLLATE NOCASE ASC
        LIMIT :limit
        """,
    )
    fun observeRecentlyPlayed(limit: Int): Flow<List<TrackEntity>>

    @Query(
        """
        SELECT cr.container_id AS id,
               cr.container_type AS type,
               COALESCE(al.title, sp.name) AS title,
               COALESCE(al.cover_art_id, sp.cover_art_id) AS coverArtId,
               cr.last_played_at_ms AS lastPlayedAtMs
        FROM container_recency cr
        LEFT JOIN albums al ON cr.container_type = 'ALBUM' AND cr.container_id = al.id
        LEFT JOIN server_playlists sp ON cr.container_type = 'SERVER_PLAYLIST' AND cr.container_id = sp.id
        WHERE (cr.container_type = 'ALBUM' AND al.id IS NOT NULL)
           OR (cr.container_type = 'SERVER_PLAYLIST' AND sp.id IS NOT NULL)
        ORDER BY cr.last_played_at_ms DESC
        LIMIT :limit
        """,
    )
    fun observeQuickResume(limit: Int): Flow<List<QuickResumeProjection>>

    @Query("DELETE FROM track_telemetry")
    suspend fun clearTrackTelemetry()

    @Query("DELETE FROM container_recency")
    suspend fun clearContainerRecency()

    @Transaction
    suspend fun clearAll() {
        clearTrackTelemetry()
        clearContainerRecency()
    }
}
