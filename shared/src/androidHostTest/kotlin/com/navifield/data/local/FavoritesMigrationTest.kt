package com.navifield.data.local

import android.content.Context
import androidx.room.Room
import androidx.room.useReaderConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import androidx.test.core.app.ApplicationProvider
import com.navifield.data.network.mapper.StarredIds
import com.navifield.data.sync.RoomCatalogLocalStore
import com.navifield.domain.model.Album
import com.navifield.domain.model.Artist
import com.navifield.domain.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.Instant
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FavoritesMigrationTest {
    private var openDb: NavifieldDatabase? = null

    @After
    fun tearDown() {
        openDb?.close()
        openDb = null
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getDatabasePath("migration_5_6_test.db").delete()
    }

    @Test
    fun migration5To6AddsStarredAtMsPreservesRowsAndOrdersFavoritesByStarRecency() =
        runTest {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val dbFile = context.getDatabasePath("migration_5_6_test.db")
            dbFile.parentFile?.mkdirs()
            dbFile.delete()

            val driver = BundledSQLiteDriver()
            val conn = driver.open(dbFile.absolutePath)
            try {
                conn.execSQL("CREATE TABLE IF NOT EXISTS `schema_meta` (`key` TEXT NOT NULL, `value` TEXT NOT NULL, PRIMARY KEY(`key`))")
                conn.execSQL("CREATE TABLE IF NOT EXISTS `artists` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `album_count` INTEGER NOT NULL, `cover_art_id` TEXT, `is_starred` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                conn.execSQL("CREATE TABLE IF NOT EXISTS `albums` (`id` TEXT NOT NULL, `artist_id` TEXT NOT NULL, `artist_name` TEXT NOT NULL, `title` TEXT NOT NULL, `year` INTEGER, `genre` TEXT, `song_count` INTEGER NOT NULL, `duration_sec` INTEGER NOT NULL, `cover_art_id` TEXT, `created_at_ms` INTEGER, `is_starred` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                conn.execSQL("CREATE INDEX IF NOT EXISTS `index_albums_artist_id` ON `albums` (`artist_id`)")
                conn.execSQL("CREATE INDEX IF NOT EXISTS `index_albums_created_at_ms` ON `albums` (`created_at_ms`)")
                conn.execSQL("CREATE INDEX IF NOT EXISTS `index_albums_is_starred` ON `albums` (`is_starred`)")
                conn.execSQL("CREATE TABLE IF NOT EXISTS `tracks` (`id` TEXT NOT NULL, `album_id` TEXT NOT NULL, `artist_id` TEXT NOT NULL, `title` TEXT NOT NULL, `artist_name` TEXT NOT NULL, `album_title` TEXT NOT NULL, `duration_sec` INTEGER NOT NULL, `track_number` INTEGER NOT NULL, `disc_number` INTEGER NOT NULL, `genre` TEXT, `year` INTEGER, `bit_rate_kbps` INTEGER, `suffix` TEXT, `size_bytes` INTEGER NOT NULL, `cover_art_id` TEXT, `created_at_ms` INTEGER, `is_starred` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                conn.execSQL("CREATE INDEX IF NOT EXISTS `index_tracks_album_id` ON `tracks` (`album_id`)")
                conn.execSQL("CREATE INDEX IF NOT EXISTS `index_tracks_artist_id` ON `tracks` (`artist_id`)")
                conn.execSQL("CREATE INDEX IF NOT EXISTS `index_tracks_genre` ON `tracks` (`genre`)")
                conn.execSQL("CREATE INDEX IF NOT EXISTS `index_tracks_created_at_ms` ON `tracks` (`created_at_ms`)")
                conn.execSQL("CREATE INDEX IF NOT EXISTS `index_tracks_is_starred` ON `tracks` (`is_starred`)")
                conn.execSQL("CREATE TABLE IF NOT EXISTS `genres` (`name` TEXT NOT NULL, `song_count` INTEGER NOT NULL, `album_count` INTEGER NOT NULL, PRIMARY KEY(`name`))")
                conn.execSQL("CREATE TABLE IF NOT EXISTS `server_playlists` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `song_count` INTEGER NOT NULL, `duration_sec` INTEGER NOT NULL, `cover_art_id` TEXT, `changed_at_ms` INTEGER, `origin` TEXT NOT NULL, PRIMARY KEY(`id`))")
                conn.execSQL("CREATE TABLE IF NOT EXISTS `server_playlist_tracks` (`playlist_id` TEXT NOT NULL, `position` INTEGER NOT NULL, `track_id` TEXT NOT NULL, PRIMARY KEY(`playlist_id`, `position`), FOREIGN KEY(`playlist_id`) REFERENCES `server_playlists`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
                conn.execSQL("CREATE INDEX IF NOT EXISTS `index_server_playlist_tracks_track_id` ON `server_playlist_tracks` (`track_id`)")
                conn.execSQL("CREATE TABLE IF NOT EXISTS `sync_state` (`id` INTEGER NOT NULL, `last_scan` TEXT, `scan_count` INTEGER, `last_synced_at_ms` INTEGER, PRIMARY KEY(`id`))")
                conn.execSQL("CREATE TABLE IF NOT EXISTS `persisted_queue_items` (`queue_entry_id` TEXT NOT NULL, `track_id` TEXT NOT NULL, `position` INTEGER NOT NULL, `linear_position` INTEGER NOT NULL, `source` TEXT NOT NULL, PRIMARY KEY(`queue_entry_id`))")
                conn.execSQL("CREATE INDEX IF NOT EXISTS `index_persisted_queue_items_position` ON `persisted_queue_items` (`position`)")
                conn.execSQL("CREATE INDEX IF NOT EXISTS `index_persisted_queue_items_track_id` ON `persisted_queue_items` (`track_id`)")
                conn.execSQL("CREATE TABLE IF NOT EXISTS `persisted_queue_state` (`id` INTEGER NOT NULL, `current_index` INTEGER NOT NULL, `shuffle_enabled` INTEGER NOT NULL, `repeat_mode` TEXT NOT NULL, `position_ms` INTEGER NOT NULL, `updated_at_ms` INTEGER NOT NULL, `container_id` TEXT, `container_type` TEXT, PRIMARY KEY(`id`))")
                conn.execSQL("CREATE TABLE IF NOT EXISTS `track_telemetry` (`track_id` TEXT NOT NULL, `play_count` INTEGER NOT NULL, `completed_play_count` INTEGER NOT NULL, `skip_count` INTEGER NOT NULL, `last_played_at_ms` INTEGER, PRIMARY KEY(`track_id`))")
                conn.execSQL("CREATE TABLE IF NOT EXISTS `container_recency` (`container_id` TEXT NOT NULL, `container_type` TEXT NOT NULL, `last_played_at_ms` INTEGER NOT NULL, PRIMARY KEY(`container_id`, `container_type`))")
                conn.execSQL("CREATE INDEX IF NOT EXISTS `index_container_recency_last_played_at_ms` ON `container_recency` (`last_played_at_ms`)")
                conn.execSQL("CREATE TABLE IF NOT EXISTS `pending_scrobbles` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `track_id` TEXT NOT NULL, `played_at_ms` INTEGER NOT NULL, `retry_count` INTEGER NOT NULL DEFAULT 0)")
                conn.execSQL("CREATE INDEX IF NOT EXISTS `index_pending_scrobbles_played_at_ms` ON `pending_scrobbles` (`played_at_ms`)")
                conn.execSQL("CREATE TABLE IF NOT EXISTS `pending_star_mutations` (`item_type` TEXT NOT NULL, `item_id` TEXT NOT NULL, `desired_starred` INTEGER NOT NULL, `updated_at_ms` INTEGER NOT NULL, PRIMARY KEY(`item_type`, `item_id`))")
                conn.execSQL("CREATE INDEX IF NOT EXISTS `index_pending_star_mutations_updated_at_ms` ON `pending_star_mutations` (`updated_at_ms`)")

                // Seed v5 catalog + offline queue data
                conn.execSQL("INSERT INTO `artists` (`id`, `name`, `album_count`, `cover_art_id`, `is_starred`) VALUES ('ar-1', 'Artist 1', 2, NULL, 1)")
                conn.execSQL("INSERT INTO `albums` (`id`, `artist_id`, `artist_name`, `title`, `year`, `genre`, `song_count`, `duration_sec`, `cover_art_id`, `created_at_ms`, `is_starred`) VALUES ('al-legacy', 'ar-1', 'Artist 1', 'Legacy Star Album', 2020, 'Ambient', 1, 100, NULL, 5000, 1)")
                conn.execSQL("INSERT INTO `albums` (`id`, `artist_id`, `artist_name`, `title`, `year`, `genre`, `song_count`, `duration_sec`, `cover_art_id`, `created_at_ms`, `is_starred`) VALUES ('al-new', 'ar-1', 'Artist 1', 'Newly Starred Album', 2018, 'Ambient', 2, 200, NULL, 1000, 0)")
                conn.execSQL("INSERT INTO `tracks` (`id`, `album_id`, `artist_id`, `title`, `artist_name`, `album_title`, `duration_sec`, `track_number`, `disc_number`, `genre`, `year`, `bit_rate_kbps`, `suffix`, `size_bytes`, `cover_art_id`, `created_at_ms`, `is_starred`) VALUES ('tr-legacy', 'al-legacy', 'ar-1', 'Legacy Track', 'Artist 1', 'Legacy Star Album', 100, 1, 1, 'Ambient', 2020, 320, 'flac', 10, NULL, 5000, 1)")
                conn.execSQL("INSERT INTO `tracks` (`id`, `album_id`, `artist_id`, `title`, `artist_name`, `album_title`, `duration_sec`, `track_number`, `disc_number`, `genre`, `year`, `bit_rate_kbps`, `suffix`, `size_bytes`, `cover_art_id`, `created_at_ms`, `is_starred`) VALUES ('tr-older-star', 'al-new', 'ar-1', 'Older Starred', 'Artist 1', 'Newly Starred Album', 100, 1, 1, 'Ambient', 2018, 320, 'flac', 10, NULL, 1000, 0)")
                conn.execSQL("INSERT INTO `tracks` (`id`, `album_id`, `artist_id`, `title`, `artist_name`, `album_title`, `duration_sec`, `track_number`, `disc_number`, `genre`, `year`, `bit_rate_kbps`, `suffix`, `size_bytes`, `cover_art_id`, `created_at_ms`, `is_starred`) VALUES ('tr-newest-star', 'al-new', 'ar-1', 'Newest Starred', 'Artist 1', 'Newly Starred Album', 100, 2, 1, 'Ambient', 2018, 320, 'flac', 10, NULL, 2000, 0)")
                conn.execSQL("INSERT INTO `pending_scrobbles` (`track_id`, `played_at_ms`, `retry_count`) VALUES ('tr-legacy', 9999, 1)")
                conn.execSQL("PRAGMA user_version = 5")
            } finally {
                conn.close()
            }

            val db =
                Room.databaseBuilder<NavifieldDatabase>(
                    context = context,
                    name = dbFile.absolutePath,
                )
                    .setDriver(driver)
                    .addMigrations(*ALL_NAVIFIELD_MIGRATIONS)
                    .setQueryCoroutineContext(Dispatchers.IO)
                    .build()
            openDb = db

            val version =
                db.useReaderConnection { c ->
                    c.usePrepared("PRAGMA user_version") { stmt ->
                        assertTrue(stmt.step())
                        stmt.getInt(0)
                    }
                }
            assertEquals(6, version)
            assertEquals(NavifieldDatabase.CURRENT_VERSION, version)

            val queueDao = db.offlineSyncQueueDao()
            assertEquals(listOf("tr-legacy"), queueDao.getPendingScrobblesChronological().map { it.trackId })

            val catalogDao = db.catalogDao()
            val queryDao = db.catalogQueryDao()

            // Star older catalog items after migration: timestamped stars must sort BEFORE legacy NULL-timestamp stars
            catalogDao.setTrackStarred("tr-older-star", true, starredAtMs = 10_000L)
            catalogDao.setTrackStarred("tr-newest-star", true, starredAtMs = 20_000L)
            catalogDao.setAlbumStarred("al-new", true, starredAtMs = 15_000L)

            assertEquals(
                listOf("tr-newest-star", "tr-older-star", "tr-legacy"),
                queryDao.observeFavoriteTracks(20).first().map { it.id },
            )
            assertEquals(
                listOf("tr-newest-star", "tr-older-star", "tr-legacy"),
                queryDao.observeStarredTracksByRecents().first().map { it.id },
            )
            assertEquals(
                listOf("al-new", "al-legacy"),
                queryDao.observeFavoriteAlbums(20).first().map { it.id },
            )
            assertEquals(
                listOf("al-new", "al-legacy"),
                queryDao.observeStarredAlbumsByRecents().first().map { it.id },
            )

            // Sync upserts & applyStarred preserve explicit starred_at_ms, keep legacy NULLs untouched, and clear unstarred timestamps
            var storeNowMs = 50_000L
            val localStore =
                RoomCatalogLocalStore(
                    database = db,
                    catalogDao = catalogDao,
                    nowProvider = { Instant.fromEpochMilliseconds(storeNowMs) },
                )
            val createdOld = Instant.fromEpochMilliseconds(1000L)
            localStore.upsertArtists(listOf(Artist("ar-1", "Artist 1", 2, null, isStarred = false)))
            localStore.upsertAlbumsPage(listOf(Album("al-new", "ar-1", "Artist 1", "Newly Starred Album", 2018, "Ambient", 2, 200, null, createdOld, isStarred = false)))
            localStore.upsertAlbumWithTracks(
                Album("al-new", "ar-1", "Artist 1", "Newly Starred Album", 2018, "Ambient", 2, 200, null, createdOld, isStarred = false),
                listOf(
                    Track("tr-older-star", "al-new", "ar-1", "Older Starred", "Artist 1", "Newly Starred Album", 100, 1, 1, "Ambient", 2018, 320, "flac", 10L, null, createdOld, isStarred = false),
                    Track("tr-newest-star", "al-new", "ar-1", "Newest Starred", "Artist 1", "Newly Starred Album", 100, 2, 1, "Ambient", 2018, 320, "flac", 10L, null, Instant.fromEpochMilliseconds(2000L), isStarred = false),
                ),
            )
            assertEquals(
                mapOf("tr-legacy" to null, "tr-older-star" to 10_000L, "tr-newest-star" to 20_000L),
                catalogDao.selectStarredTrackTimestamps().associate { it.id to it.starredAtMs },
            )

            // applyStarred keeps tr-newest-star at 20_000, legacy NULL, stamps new star tr-older-star stays 10_000, unstars tr-legacy -> null
            storeNowMs = 99_000L
            localStore.applyStarred(
                StarredIds(
                    artistIds = setOf("ar-1"),
                    albumIds = setOf("al-new", "al-legacy"),
                    trackIds = setOf("tr-newest-star"),
                ),
            )
            val afterApply = catalogDao.selectStarredTrackTimestamps().associate { it.id to it.starredAtMs }
            assertEquals(mapOf("tr-newest-star" to 20_000L), afterApply)

            // Newly server-starred tr-older-star receives fallback timestamp 99_000L
            localStore.applyStarred(
                StarredIds(
                    artistIds = setOf("ar-1"),
                    albumIds = setOf("al-new", "al-legacy"),
                    trackIds = setOf("tr-newest-star", "tr-older-star"),
                ),
            )
            val afterRemoteStar = catalogDao.selectStarredTrackTimestamps().associate { it.id to it.starredAtMs }
            assertEquals(99_000L, afterRemoteStar["tr-older-star"])
            assertEquals(20_000L, afterRemoteStar["tr-newest-star"])
            assertNull(catalogDao.selectStarredAlbumTimestamps().associate { it.id to it.starredAtMs }["al-legacy"])
        }
}
