package com.navifield.data.local

import android.content.Context
import androidx.room.Room
import androidx.room.useReaderConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import androidx.test.core.app.ApplicationProvider
import com.navifield.data.local.entity.PendingScrobbleEntity
import com.navifield.data.local.entity.PendingStarMutationEntity
import com.navifield.domain.model.StarItemType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class OfflineSyncQueueMigrationTest {
    private var openDb: NavifieldDatabase? = null

    @After
    fun tearDown() {
        openDb?.close()
        openDb = null
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getDatabasePath("migration_4_5_test.db").delete()
    }

    @Test
    fun migration4To5CreatesQueueTablesPreservesExistingDataAndEnforcesCompareAndDelete() =
        runTest {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val dbFile = context.getDatabasePath("migration_4_5_test.db")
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
                conn.execSQL("INSERT INTO `track_telemetry` (`track_id`, `play_count`, `completed_play_count`, `skip_count`, `last_played_at_ms`) VALUES ('tr-v4', 3, 2, 0, 50000)")
                conn.execSQL("PRAGMA user_version = 4")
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
            assertEquals(NavifieldDatabase.CURRENT_VERSION, version)
            assertEquals(3, db.telemetryDao().getAllTelemetry().single().playCount)

            val queueDao = db.offlineSyncQueueDao()
            queueDao.insertScrobble(PendingScrobbleEntity(trackId = "tr-b", playedAtMs = 2_000L))
            queueDao.insertScrobble(PendingScrobbleEntity(trackId = "tr-a", playedAtMs = 1_000L))
            assertEquals(2, queueDao.observePendingScrobbleCount().first())
            val chronological = queueDao.getPendingScrobblesChronological()
            assertEquals(listOf("tr-a", "tr-b"), chronological.map { it.trackId })
            assertEquals(0, chronological.first().retryCount)
            queueDao.incrementScrobbleRetryCount(chronological.first().id)
            assertEquals(1, queueDao.getPendingScrobblesChronological().first().retryCount)
            queueDao.deleteScrobbleById(chronological.first().id)
            assertEquals(1, queueDao.observePendingScrobbleCount().first())

            // Star mutations coalesce on (item_type, item_id) and obey compare-and-delete
            queueDao.upsertStarMutation(PendingStarMutationEntity(StarItemType.TRACK.name, "tr-1", true, 10_000L))
            queueDao.upsertStarMutation(PendingStarMutationEntity(StarItemType.TRACK.name, "tr-1", false, 20_000L))
            val coalesced = queueDao.getPendingStarMutationsChronological()
            assertEquals(1, coalesced.size)
            assertEquals(false, coalesced.single().desiredStarred)

            // Stale timestamp must NOT delete the newer mutation
            assertEquals(0, queueDao.deleteMutationIfTimestampMatches(StarItemType.TRACK.name, "tr-1", 10_000L))
            assertEquals(1, queueDao.getPendingStarMutationsChronological().size)

            // Matching timestamp deletes cleanly
            assertEquals(1, queueDao.deleteMutationIfTimestampMatches(StarItemType.TRACK.name, "tr-1", 20_000L))
            assertTrue(queueDao.getPendingStarMutationsChronological().isEmpty())

            queueDao.clearAll()
            assertEquals(0, queueDao.observePendingScrobbleCount().first())
        }
}
