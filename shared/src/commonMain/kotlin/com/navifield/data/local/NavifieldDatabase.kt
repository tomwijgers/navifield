package com.navifield.data.local

import androidx.room.ConstructedBy
import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.RoomDatabaseConstructor
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL
import com.navifield.data.local.dao.CatalogDao
import com.navifield.data.local.dao.CatalogDetailDao
import com.navifield.data.local.dao.CatalogQueryDao
import com.navifield.data.local.dao.OfflineSyncQueueDao
import com.navifield.data.local.dao.QueuePersistenceDao
import com.navifield.data.local.dao.SchemaMetaDao
import com.navifield.data.local.dao.TelemetryDao
import com.navifield.data.local.entity.AlbumEntity
import com.navifield.data.local.entity.ArtistEntity
import com.navifield.data.local.entity.ContainerRecencyEntity
import com.navifield.data.local.entity.GenreEntity
import com.navifield.data.local.entity.PendingScrobbleEntity
import com.navifield.data.local.entity.PendingStarMutationEntity
import com.navifield.data.local.entity.PersistedQueueItemEntity
import com.navifield.data.local.entity.PersistedQueueStateEntity
import com.navifield.data.local.entity.SchemaMetaEntity
import com.navifield.data.local.entity.ServerPlaylistEntity
import com.navifield.data.local.entity.ServerPlaylistTrackEntity
import com.navifield.data.local.entity.SyncStateEntity
import com.navifield.data.local.entity.TrackEntity
import com.navifield.data.local.entity.TrackTelemetryEntity

/**
 * Local Room KMP database for Navifield metadata, sync state, and offline records.
 */
@Database(
    entities = [
        SchemaMetaEntity::class,
        ArtistEntity::class,
        AlbumEntity::class,
        TrackEntity::class,
        GenreEntity::class,
        ServerPlaylistEntity::class,
        ServerPlaylistTrackEntity::class,
        SyncStateEntity::class,
        PersistedQueueItemEntity::class,
        PersistedQueueStateEntity::class,
        TrackTelemetryEntity::class,
        ContainerRecencyEntity::class,
        PendingScrobbleEntity::class,
        PendingStarMutationEntity::class,
    ],
    version = NavifieldDatabase.CURRENT_VERSION,
    exportSchema = true,
)
@TypeConverters(InstantConverters::class)
@ConstructedBy(NavifieldDatabaseConstructor::class)
abstract class NavifieldDatabase : RoomDatabase() {
    abstract fun schemaMetaDao(): SchemaMetaDao

    abstract fun catalogDao(): CatalogDao

    abstract fun catalogQueryDao(): CatalogQueryDao

    abstract fun catalogDetailDao(): CatalogDetailDao

    abstract fun queuePersistenceDao(): QueuePersistenceDao

    abstract fun telemetryDao(): TelemetryDao

    abstract fun offlineSyncQueueDao(): OfflineSyncQueueDao

    companion object {
        const val DATABASE_NAME = "navifield.db"
        const val CURRENT_VERSION = 6
    }
}

/**
 * Schema migration upgrading [NavifieldDatabase] from v1 (`schema_meta` only) to v2 (full catalog tables).
 */
val MIGRATION_1_2: Migration =
    object : Migration(1, 2) {
        override fun migrate(connection: SQLiteConnection) {
            connection.execSQL(
                "CREATE TABLE IF NOT EXISTS `artists` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `album_count` INTEGER NOT NULL, `cover_art_id` TEXT, `is_starred` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            )
            connection.execSQL(
                "CREATE TABLE IF NOT EXISTS `albums` (`id` TEXT NOT NULL, `artist_id` TEXT NOT NULL, `artist_name` TEXT NOT NULL, `title` TEXT NOT NULL, `year` INTEGER, `genre` TEXT, `song_count` INTEGER NOT NULL, `duration_sec` INTEGER NOT NULL, `cover_art_id` TEXT, `created_at_ms` INTEGER, `is_starred` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            )
            connection.execSQL("CREATE INDEX IF NOT EXISTS `index_albums_artist_id` ON `albums` (`artist_id`)")
            connection.execSQL("CREATE INDEX IF NOT EXISTS `index_albums_created_at_ms` ON `albums` (`created_at_ms`)")
            connection.execSQL("CREATE INDEX IF NOT EXISTS `index_albums_is_starred` ON `albums` (`is_starred`)")
            connection.execSQL(
                "CREATE TABLE IF NOT EXISTS `tracks` (`id` TEXT NOT NULL, `album_id` TEXT NOT NULL, `artist_id` TEXT NOT NULL, `title` TEXT NOT NULL, `artist_name` TEXT NOT NULL, `album_title` TEXT NOT NULL, `duration_sec` INTEGER NOT NULL, `track_number` INTEGER NOT NULL, `disc_number` INTEGER NOT NULL, `genre` TEXT, `year` INTEGER, `bit_rate_kbps` INTEGER, `suffix` TEXT, `size_bytes` INTEGER NOT NULL, `cover_art_id` TEXT, `created_at_ms` INTEGER, `is_starred` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            )
            connection.execSQL("CREATE INDEX IF NOT EXISTS `index_tracks_album_id` ON `tracks` (`album_id`)")
            connection.execSQL("CREATE INDEX IF NOT EXISTS `index_tracks_artist_id` ON `tracks` (`artist_id`)")
            connection.execSQL("CREATE INDEX IF NOT EXISTS `index_tracks_genre` ON `tracks` (`genre`)")
            connection.execSQL("CREATE INDEX IF NOT EXISTS `index_tracks_created_at_ms` ON `tracks` (`created_at_ms`)")
            connection.execSQL("CREATE INDEX IF NOT EXISTS `index_tracks_is_starred` ON `tracks` (`is_starred`)")
            connection.execSQL(
                "CREATE TABLE IF NOT EXISTS `genres` (`name` TEXT NOT NULL, `song_count` INTEGER NOT NULL, `album_count` INTEGER NOT NULL, PRIMARY KEY(`name`))",
            )
            connection.execSQL(
                "CREATE TABLE IF NOT EXISTS `server_playlists` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `song_count` INTEGER NOT NULL, `duration_sec` INTEGER NOT NULL, `cover_art_id` TEXT, `changed_at_ms` INTEGER, `origin` TEXT NOT NULL, PRIMARY KEY(`id`))",
            )
            connection.execSQL(
                "CREATE TABLE IF NOT EXISTS `server_playlist_tracks` (`playlist_id` TEXT NOT NULL, `position` INTEGER NOT NULL, `track_id` TEXT NOT NULL, PRIMARY KEY(`playlist_id`, `position`), FOREIGN KEY(`playlist_id`) REFERENCES `server_playlists`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
            )
            connection.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_server_playlist_tracks_track_id` ON `server_playlist_tracks` (`track_id`)",
            )
            connection.execSQL(
                "CREATE TABLE IF NOT EXISTS `sync_state` (`id` INTEGER NOT NULL, `last_scan` TEXT, `scan_count` INTEGER, `last_synced_at_ms` INTEGER, PRIMARY KEY(`id`))",
            )
        }
    }

/**
 * Schema migration upgrading [NavifieldDatabase] from v2 to v3 (persisted playback queue tables).
 */
val MIGRATION_2_3: Migration =
    object : Migration(2, 3) {
        override fun migrate(connection: SQLiteConnection) {
            connection.execSQL(
                "CREATE TABLE IF NOT EXISTS `persisted_queue_items` (`queue_entry_id` TEXT NOT NULL, `track_id` TEXT NOT NULL, `position` INTEGER NOT NULL, `linear_position` INTEGER NOT NULL, `source` TEXT NOT NULL, PRIMARY KEY(`queue_entry_id`))",
            )
            connection.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_persisted_queue_items_position` ON `persisted_queue_items` (`position`)",
            )
            connection.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_persisted_queue_items_track_id` ON `persisted_queue_items` (`track_id`)",
            )
            connection.execSQL(
                "CREATE TABLE IF NOT EXISTS `persisted_queue_state` (`id` INTEGER NOT NULL, `current_index` INTEGER NOT NULL, `shuffle_enabled` INTEGER NOT NULL, `repeat_mode` TEXT NOT NULL, `position_ms` INTEGER NOT NULL, `updated_at_ms` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            )
        }
    }

/**
 * Schema migration upgrading [NavifieldDatabase] from v3 to v4 (listening telemetry & container recency tables).
 */
val MIGRATION_3_4: Migration =
    object : Migration(3, 4) {
        override fun migrate(connection: SQLiteConnection) {
            connection.execSQL(
                "CREATE TABLE IF NOT EXISTS `track_telemetry` (`track_id` TEXT NOT NULL, `play_count` INTEGER NOT NULL, `completed_play_count` INTEGER NOT NULL, `skip_count` INTEGER NOT NULL, `last_played_at_ms` INTEGER, PRIMARY KEY(`track_id`))",
            )
            connection.execSQL(
                "CREATE TABLE IF NOT EXISTS `container_recency` (`container_id` TEXT NOT NULL, `container_type` TEXT NOT NULL, `last_played_at_ms` INTEGER NOT NULL, PRIMARY KEY(`container_id`, `container_type`))",
            )
            connection.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_container_recency_last_played_at_ms` ON `container_recency` (`last_played_at_ms`)",
            )
            connection.execSQL(
                "ALTER TABLE `persisted_queue_state` ADD COLUMN `container_id` TEXT DEFAULT NULL",
            )
            connection.execSQL(
                "ALTER TABLE `persisted_queue_state` ADD COLUMN `container_type` TEXT DEFAULT NULL",
            )
        }
    }

/**
 * Schema migration upgrading [NavifieldDatabase] from v4 to v5 (offline scrobble & star mutation queues).
 */
val MIGRATION_4_5: Migration =
    object : Migration(4, 5) {
        override fun migrate(connection: SQLiteConnection) {
            connection.execSQL(
                "CREATE TABLE IF NOT EXISTS `pending_scrobbles` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `track_id` TEXT NOT NULL, `played_at_ms` INTEGER NOT NULL, `retry_count` INTEGER NOT NULL DEFAULT 0)",
            )
            connection.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_pending_scrobbles_played_at_ms` ON `pending_scrobbles` (`played_at_ms`)",
            )
            connection.execSQL(
                "CREATE TABLE IF NOT EXISTS `pending_star_mutations` (`item_type` TEXT NOT NULL, `item_id` TEXT NOT NULL, `desired_starred` INTEGER NOT NULL, `updated_at_ms` INTEGER NOT NULL, PRIMARY KEY(`item_type`, `item_id`))",
            )
            connection.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_pending_star_mutations_updated_at_ms` ON `pending_star_mutations` (`updated_at_ms`)",
            )
        }
    }

/**
 * Schema migration upgrading [NavifieldDatabase] from v5 to v6 (`starred_at_ms` timestamps on favorites).
 */
val MIGRATION_5_6: Migration =
    object : Migration(5, 6) {
        override fun migrate(connection: SQLiteConnection) {
            connection.execSQL("ALTER TABLE `artists` ADD COLUMN `starred_at_ms` INTEGER DEFAULT NULL")
            connection.execSQL("ALTER TABLE `albums` ADD COLUMN `starred_at_ms` INTEGER DEFAULT NULL")
            connection.execSQL("ALTER TABLE `tracks` ADD COLUMN `starred_at_ms` INTEGER DEFAULT NULL")
        }
    }

val ALL_NAVIFIELD_MIGRATIONS: Array<Migration> = arrayOf(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6)

/**
 * Room KMP constructor stub whose `actual` implementation is generated by KSP.
 */
@Suppress("KotlinNoActualForExpect")
expect object NavifieldDatabaseConstructor : RoomDatabaseConstructor<NavifieldDatabase> {
    override fun initialize(): NavifieldDatabase
}
