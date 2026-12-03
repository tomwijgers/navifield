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
import com.navifield.data.local.dao.SchemaMetaDao
import com.navifield.data.local.entity.AlbumEntity
import com.navifield.data.local.entity.ArtistEntity
import com.navifield.data.local.entity.GenreEntity
import com.navifield.data.local.entity.SchemaMetaEntity
import com.navifield.data.local.entity.ServerPlaylistEntity
import com.navifield.data.local.entity.ServerPlaylistTrackEntity
import com.navifield.data.local.entity.SyncStateEntity
import com.navifield.data.local.entity.TrackEntity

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

    companion object {
        const val DATABASE_NAME = "navifield.db"
        const val CURRENT_VERSION = 2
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
 * Room KMP constructor stub whose `actual` implementation is generated by KSP.
 */
@Suppress("KotlinNoActualForExpect")
expect object NavifieldDatabaseConstructor : RoomDatabaseConstructor<NavifieldDatabase> {
    override fun initialize(): NavifieldDatabase
}
