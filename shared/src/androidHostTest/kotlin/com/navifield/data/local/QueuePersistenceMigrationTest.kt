package com.navifield.data.local

import android.content.Context
import androidx.room.Room
import androidx.room.useReaderConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import androidx.test.core.app.ApplicationProvider
import com.navifield.data.local.entity.PersistedQueueItemEntity
import com.navifield.data.local.entity.PersistedQueueStateEntity
import com.navifield.data.local.entity.TrackEntity
import com.navifield.domain.model.QueueItemSource
import com.navifield.domain.model.RepeatMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.Instant
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class QueuePersistenceMigrationTest {
    private var openDb: NavifieldDatabase? = null

    @After
    fun tearDown() {
        openDb?.close()
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getDatabasePath("migration_2_3_test.db").delete()
    }

    @Test
    fun migration2To3PreservesCatalogAndPersistsQueueRoundTrip() =
        runTest {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val dbFile = context.getDatabasePath("migration_2_3_test.db")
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
                conn.execSQL("INSERT INTO `tracks` (`id`, `album_id`, `artist_id`, `title`, `artist_name`, `album_title`, `duration_sec`, `track_number`, `disc_number`, `genre`, `year`, `bit_rate_kbps`, `suffix`, `size_bytes`, `cover_art_id`, `created_at_ms`, `is_starred`) VALUES ('tr-1', 'al-1', 'ar-1', 'Track One', 'Artist', 'Album', 210, 1, 1, 'Rock', 2024, 320, 'mp3', 1000, NULL, NULL, 0)")
                conn.execSQL("PRAGMA user_version = 2")
            } finally {
                conn.close()
            }

            val migratedDb =
                Room.databaseBuilder<NavifieldDatabase>(
                    context = context,
                    name = dbFile.absolutePath,
                )
                    .setDriver(driver)
                    .addMigrations(*ALL_NAVIFIELD_MIGRATIONS)
                    .setQueryCoroutineContext(Dispatchers.IO)
                    .build()
            openDb = migratedDb

            val userVersion =
                migratedDb.useReaderConnection { c ->
                    c.usePrepared("PRAGMA user_version") { stmt ->
                        assertTrue(stmt.step())
                        stmt.getInt(0)
                    }
                }
            assertEquals(NavifieldDatabase.CURRENT_VERSION, userVersion)

            val queueDao = migratedDb.queuePersistenceDao()
            val items =
                listOf(
                    PersistedQueueItemEntity("qe-2", "tr-2", position = 0, linearPosition = 1, source = QueueItemSource.MANUAL.name),
                    PersistedQueueItemEntity("qe-1", "tr-1", position = 1, linearPosition = 0, source = QueueItemSource.AUTO_INFINITE.name),
                )
            val state =
                PersistedQueueStateEntity(
                    id = PersistedQueueStateEntity.SINGLETON_ID,
                    currentIndex = 1,
                    shuffleEnabled = true,
                    repeatMode = RepeatMode.ALL.name,
                    positionMs = 45_000L,
                    updatedAt = Instant.parse("2026-12-03T01:00:00Z"),
                )
            queueDao.replaceQueueAndState(items, state)

            val loadedItems = queueDao.selectQueueItemsOrdered()
            val loadedState = queueDao.getQueueState()
            assertEquals(listOf("qe-2", "qe-1"), loadedItems.map { it.queueEntryId })
            assertEquals(listOf(1, 0), loadedItems.map { it.linearPosition })
            assertNotNull(loadedState)
            assertEquals(1, loadedState?.currentIndex)
            assertEquals(true, loadedState?.shuffleEnabled)
            assertEquals(RepeatMode.ALL.name, loadedState?.repeatMode)
            assertEquals(45_000L, loadedState?.positionMs)

            queueDao.updatePosition(92_000L, Instant.parse("2026-12-03T01:01:00Z"))
            assertEquals(92_000L, queueDao.getQueueState()?.positionMs)
            assertEquals(listOf("tr-1"), queueDao.selectTracksByIds(listOf("tr-1")).map { it.id })
        }

    @Test
    fun chunkedTrackLookupHandlesOverOneThousandIdsCleanly() =
        runTest {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val db =
                Room.inMemoryDatabaseBuilder<NavifieldDatabase>(context = context)
                    .setDriver(BundledSQLiteDriver())
                    .setQueryCoroutineContext(Dispatchers.IO)
                    .build()
            openDb = db

            val tracks =
                (1..1050).map { i ->
                    TrackEntity(
                        id = "tr-$i",
                        albumId = "al-1",
                        artistId = "ar-1",
                        title = "Track $i",
                        artistName = "Artist",
                        albumTitle = "Album",
                        durationSec = 180,
                        trackNumber = i,
                        discNumber = 1,
                        genre = "Electronic",
                        year = 2024,
                        bitRateKbps = 320,
                        suffix = "mp3",
                        sizeBytes = 1000L,
                        coverArtId = null,
                        createdAt = null,
                        isStarred = false,
                    )
                }
            db.catalogDao().upsertTracks(tracks)

            val queried = db.queuePersistenceDao().selectTracksByIdsChunked((1..1050).map { "tr-$it" })
            assertEquals(1050, queried.size)
        }
}
