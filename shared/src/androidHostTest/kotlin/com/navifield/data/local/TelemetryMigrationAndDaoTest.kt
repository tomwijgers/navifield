package com.navifield.data.local

import android.content.Context
import androidx.room.Room
import androidx.room.useReaderConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import androidx.test.core.app.ApplicationProvider
import app.cash.turbine.test
import com.navifield.data.local.entity.AlbumEntity
import com.navifield.data.local.entity.ServerPlaylistEntity
import com.navifield.data.local.entity.TrackEntity
import com.navifield.data.telemetry.PlaybackTelemetryHook
import com.navifield.data.telemetry.PlaybackTelemetryObserver
import com.navifield.data.telemetry.RoomTelemetryRepository
import com.navifield.domain.model.PlaybackContainerContext
import com.navifield.domain.model.PlaybackEvent
import com.navifield.domain.model.PlaybackSnapshot
import com.navifield.domain.model.PlaybackStatus
import com.navifield.domain.model.QuickResumeType
import com.navifield.domain.model.RepeatMode
import com.navifield.domain.model.Track
import com.navifield.domain.playback.PlaybackController
import com.navifield.domain.repository.DisconnectCleaner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.Instant
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TelemetryMigrationAndDaoTest {
    private var openDb: NavifieldDatabase? = null

    @After
    fun tearDown() {
        openDb?.close()
        openDb = null
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getDatabasePath("migration_3_4_test.db").delete()
    }

    @Test
    fun migration3To4PreservesDataAndSupportsTelemetryShelvesAndRecentsSort() =
        runTest {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val dbFile = context.getDatabasePath("migration_3_4_test.db")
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
                conn.execSQL("CREATE TABLE IF NOT EXISTS `persisted_queue_state` (`id` INTEGER NOT NULL, `current_index` INTEGER NOT NULL, `shuffle_enabled` INTEGER NOT NULL, `repeat_mode` TEXT NOT NULL, `position_ms` INTEGER NOT NULL, `updated_at_ms` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                conn.execSQL("PRAGMA user_version = 3")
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

            val catalogDao = db.catalogDao()
            catalogDao.upsertAlbums(
                listOf(
                    AlbumEntity("al-old", "ar-1", "Artist", "Old Album", 2000, "Rock", 5, 500, "c-old", Instant.fromEpochMilliseconds(1_000L), false),
                    AlbumEntity("al-new", "ar-1", "Artist", "New Album", 2024, "Rock", 5, 500, "c-new", Instant.fromEpochMilliseconds(5_000L), false),
                    AlbumEntity("al-brandnew", "ar-1", "Artist", "Brand New Unplayed", 2025, "Rock", 5, 500, "c-bn", Instant.fromEpochMilliseconds(100_000L), false),
                ),
            )
            catalogDao.upsertPlaylists(
                listOf(
                    ServerPlaylistEntity("pl-old", "Old Mix", 5, 500, "cp-old", Instant.fromEpochMilliseconds(1_000L), "SERVER"),
                    ServerPlaylistEntity("pl-new", "New Mix", 5, 500, "cp-new", Instant.fromEpochMilliseconds(5_000L), "SERVER"),
                    ServerPlaylistEntity("pl-brandnew", "Brand New Mix", 5, 500, "cp-bn", Instant.fromEpochMilliseconds(100_000L), "SERVER"),
                ),
            )
            catalogDao.upsertTracks(
                listOf(
                    TrackEntity("tr-1", "al-old", "ar-1", "First", "Artist", "Old Album", 200, 1, 1, "Rock", 2000, 320, "mp3", 10L, "c-old", Instant.fromEpochMilliseconds(1_000L), false),
                    TrackEntity("tr-2", "al-new", "ar-1", "Second", "Artist", "New Album", 200, 1, 1, "Rock", 2024, 320, "mp3", 10L, "c-new", Instant.fromEpochMilliseconds(5_000L), false),
                ),
            )

            val repo = RoomTelemetryRepository(db.telemetryDao())
            repo.recordPlayStarted("tr-1", Instant.fromEpochMilliseconds(10_000L))
            repo.recordPlayStarted("tr-1", Instant.fromEpochMilliseconds(20_000L))
            repo.recordTrackCompleted("tr-1", Instant.fromEpochMilliseconds(25_000L))
            repo.recordEarlySkip("tr-2", 3_000L)
            repo.recordPlayStarted("tr-2", Instant.fromEpochMilliseconds(30_000L))

            // Most Played puts tr-1 (count=2) before tr-2 (count=1); Recently Played puts tr-2 (30s) before tr-1 (25s)
            assertEquals(listOf("tr-1", "tr-2"), repo.observeMostPlayed(20).first().map { it.id })
            assertEquals(listOf("tr-2", "tr-1"), repo.observeRecentlyPlayed(20).first().map { it.id })

            // Record container recency: al-old played at 50_000L, deleted-album at 60_000L (must filter out!), pl-old at 40_000L
            repo.recordContainerPlayed("al-old", QuickResumeType.ALBUM, Instant.fromEpochMilliseconds(50_000L))
            repo.recordContainerPlayed("al-deleted", QuickResumeType.ALBUM, Instant.fromEpochMilliseconds(60_000L))
            repo.recordContainerPlayed("pl-old", QuickResumeType.SERVER_PLAYLIST, Instant.fromEpochMilliseconds(40_000L))

            val quickResume = repo.observeQuickResume(6).first()
            assertEquals(listOf("al-old", "pl-old"), quickResume.map { it.id })

            // RECENTS sort puts played al-old & pl-old before ALL unplayed server entries (even newer 100_000L ones)
            val queryDao = db.catalogQueryDao()
            assertEquals(listOf("al-old", "al-brandnew", "al-new"), queryDao.observeAlbumsByRecents().first().map { it.id })
            assertEquals(listOf("pl-old", "pl-brandnew", "pl-new"), queryDao.observePlaylistsByRecents().first().map { it.id })

            val allTelemetry = repo.getAllTelemetry().associateBy { it.trackId }
            assertEquals(2, allTelemetry.getValue("tr-1").playCount)
            assertEquals(1, allTelemetry.getValue("tr-1").completedPlayCount)
            assertEquals(1, allTelemetry.getValue("tr-2").skipCount)
        }

    @Test
    fun playbackTelemetryObserverTracksContainerContextHooksAndResetsOnDisconnect() =
        runTest {
            val testDispatcher = StandardTestDispatcher(testScheduler)
            val context = ApplicationProvider.getApplicationContext<Context>()
            val db =
                Room.inMemoryDatabaseBuilder<NavifieldDatabase>(context)
                    .setDriver(BundledSQLiteDriver())
                    .setQueryCoroutineContext(testDispatcher)
                    .build()
            openDb = db
            db.catalogDao().upsertAlbums(
                listOf(AlbumEntity("al-1", "ar-1", "Artist", "Album 1", 2024, "Ambient", 1, 180, "c-1", Instant.fromEpochMilliseconds(100L), false)),
            )
            db.catalogDao().upsertPlaylists(
                listOf(ServerPlaylistEntity("pl-9", "Mix 9", 1, 180, "cp-9", Instant.fromEpochMilliseconds(100L), "SERVER")),
            )

            val controller = FakePlaybackController()
            val repo = RoomTelemetryRepository(db.telemetryDao())
            val hookStarts = mutableListOf<String>()
            val hookCompletions = mutableListOf<String>()
            val hook =
                object : PlaybackTelemetryHook {
                    override suspend fun onPlayStarted(track: Track, timestamp: Instant) {
                        hookStarts += track.id
                    }

                    override suspend fun onTrackCompleted(track: Track, timestamp: Instant) {
                        hookCompletions += track.id
                    }
                }
            val observerScope = CoroutineScope(SupervisorJob() + testDispatcher)
            var nowMs = 100_000L
            val observer =
                PlaybackTelemetryObserver(
                    playbackController = controller,
                    telemetryRepository = repo,
                    hooks = listOf(hook),
                    observerScope = observerScope,
                    clock = { Instant.fromEpochMilliseconds(nowMs) },
                )
            assertTrue(observer.priority > DisconnectCleaner.PRIORITY_CANCEL_WORK)
            assertTrue(observer.priority < DisconnectCleaner.PRIORITY_STORAGE)
            observer.start()
            observer.start() // Idempotent check
            runCurrent()

            val track = Track("tr-1", "al-1", "ar-1", "Drift", "Artist", "Album 1", 180, 1, 1, null, 2024, 320, "mp3", 10L, "c-1", null, false)
            observer.setActiveContainer(PlaybackContainerContext("pl-9", QuickResumeType.SERVER_PLAYLIST))
            controller.stateFlow.value = PlaybackSnapshot(track, PlaybackStatus.Playing, 0L, 180_000L, null)
            runCurrent()
            nowMs = 105_500L
            controller.stateFlow.value = PlaybackSnapshot(track, PlaybackStatus.Playing, 5_500L, 180_000L, null)
            runCurrent()
            nowMs = 250_000L
            controller.stateFlow.value = PlaybackSnapshot(track, PlaybackStatus.Playing, 150_000L, 180_000L, null)
            runCurrent()
            controller.eventsFlow.emit(PlaybackEvent.EarlySkip("tr-1", 4_000L))
            runCurrent()

            assertEquals(listOf("tr-1"), hookStarts)
            assertEquals(listOf("tr-1"), hookCompletions)
            assertEquals(listOf("pl-9"), repo.observeQuickResume(6).first().map { it.id })
            assertEquals(1, repo.getAllTelemetry().single().skipCount)

            // Disconnect cleaner resets session/tables cleanly and stops container attribution leakage
            observer.clearLocalData()
            assertTrue(repo.getAllTelemetry().isEmpty())
            assertTrue(repo.observeQuickResume(6).first().isEmpty())

            observerScope.cancel()
        }

    private class FakePlaybackController : PlaybackController {
        val stateFlow = MutableStateFlow(PlaybackSnapshot(null, PlaybackStatus.Idle, 0L, 0L, null, null))
        override val state: StateFlow<PlaybackSnapshot> = stateFlow.asStateFlow()
        val eventsFlow = MutableSharedFlow<PlaybackEvent>(extraBufferCapacity = 8)
        override val events: SharedFlow<PlaybackEvent> = eventsFlow.asSharedFlow()

        override suspend fun playTracks(tracks: List<Track>, startIndex: Int) = Unit
        override suspend fun syncQueue(tracks: List<Track>, currentIndex: Int, startPositionMs: Long?, autoPlay: Boolean?) = Unit
        override fun setRepeatMode(repeatMode: RepeatMode) = Unit
        override fun togglePlayPause() = Unit
        override fun seekTo(positionMs: Long) = Unit
        override fun skipNext() = Unit
        override fun skipPrevious() = Unit
        override fun skipToIndex(index: Int) = Unit
        override suspend fun clearPlayback() = Unit
    }
}
