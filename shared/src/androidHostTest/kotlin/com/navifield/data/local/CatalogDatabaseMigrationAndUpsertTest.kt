package com.navifield.data.local

import android.content.Context
import androidx.room.Room
import androidx.room.useReaderConnection
import androidx.room.useWriterConnection
import androidx.room.immediateTransaction
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import androidx.test.core.app.ApplicationProvider
import com.navifield.data.local.entity.AlbumEntity
import com.navifield.data.local.entity.ArtistEntity
import com.navifield.data.local.entity.GenreEntity
import com.navifield.data.local.entity.ServerPlaylistEntity
import com.navifield.data.local.entity.ServerPlaylistTrackEntity
import com.navifield.data.local.entity.SyncStateEntity
import com.navifield.data.local.entity.TrackEntity
import com.navifield.domain.model.PlaylistOrigin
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
class CatalogDatabaseMigrationAndUpsertTest {
    private var openDb: NavifieldDatabase? = null

    @After
    fun tearDown() {
        openDb?.close()
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getDatabasePath("migration_1_2_test.db").delete()
    }

    @Test
    fun migration1To2PreservesSchemaMetaAndCreatesCatalogTables() =
        runTest {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val dbFile = context.getDatabasePath("migration_1_2_test.db")
            dbFile.parentFile?.mkdirs()
            dbFile.delete()

            val driver = BundledSQLiteDriver()
            val v1Conn = driver.open(dbFile.absolutePath)
            try {
                v1Conn.execSQL("CREATE TABLE IF NOT EXISTS `schema_meta` (`key` TEXT NOT NULL, `value` TEXT NOT NULL, PRIMARY KEY(`key`))")
                v1Conn.execSQL("INSERT INTO `schema_meta` (`key`, `value`) VALUES ('schema_version', '1')")
                v1Conn.execSQL("PRAGMA user_version = 1")
            } finally {
                v1Conn.close()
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

            assertEquals("1", migratedDb.schemaMetaDao().getByKey("schema_version")?.value)

            val dao = migratedDb.catalogDao()
            dao.upsertArtists(listOf(ArtistEntity("ar-1", "Artist One", 1, "cov-1", false)))
            dao.upsertAlbums(
                listOf(
                    AlbumEntity(
                        id = "al-1",
                        artistId = "ar-1",
                        artistName = "Artist One",
                        title = "Album One",
                        year = 2024,
                        genre = "Ambient",
                        songCount = 1,
                        durationSec = 240,
                        coverArtId = "cov-1",
                        createdAt = Instant.parse("2025-01-01T00:00:00Z"),
                        isStarred = true,
                    ),
                ),
            )
            dao.upsertTracks(
                listOf(
                    TrackEntity(
                        id = "tr-1",
                        albumId = "al-1",
                        artistId = "ar-1",
                        title = "Track One",
                        artistName = "Artist One",
                        albumTitle = "Album One",
                        durationSec = 240,
                        trackNumber = 1,
                        discNumber = 1,
                        genre = "Ambient",
                        year = 2024,
                        bitRateKbps = 320,
                        suffix = "flac",
                        sizeBytes = 1024L,
                        coverArtId = "cov-1",
                        createdAt = Instant.parse("2025-01-01T00:00:00Z"),
                        isStarred = true,
                    ),
                ),
            )
            dao.upsertGenres(listOf(GenreEntity("Ambient", songCount = 1, albumCount = 1)))
            dao.upsertPlaylists(
                listOf(
                    ServerPlaylistEntity(
                        id = "pl-1",
                        name = "Mix",
                        songCount = 1,
                        durationSec = 240,
                        coverArtId = null,
                        changedAt = Instant.parse("2025-01-02T00:00:00Z"),
                        origin = PlaylistOrigin.SERVER.name,
                    ),
                ),
            )
            dao.upsertPlaylistTracks(listOf(ServerPlaylistTrackEntity("pl-1", 0, "tr-1")))
            dao.upsertSyncState(
                SyncStateEntity(
                    id = SyncStateEntity.SINGLETON_ID,
                    lastScan = "2025-01-02T00:00:00Z",
                    scanCount = 1,
                    lastSyncedAt = Instant.parse("2025-01-02T00:05:00Z"),
                ),
            )

            val userVersion =
                migratedDb.useReaderConnection { conn ->
                    conn.usePrepared("PRAGMA user_version") { stmt ->
                        assertTrue(stmt.step())
                        stmt.getInt(0)
                    }
                }
            assertEquals(NavifieldDatabase.CURRENT_VERSION, userVersion)
            assertEquals(1, dao.selectAllArtistIds().size)
            assertEquals(1, dao.selectAllAlbumIds().size)
            assertEquals(1, dao.selectAllTrackIds().size)
            assertEquals(listOf("Ambient"), dao.selectAllGenreNames())
            assertEquals(listOf("pl-1"), dao.selectAllPlaylistIds())
            assertNotNull(dao.getSyncState())
        }

    @Test
    fun upsertUpdatesRowsInPlaceWithoutTriggeringForeignKeyCascadeAndChunkedPruningWorks() =
        runTest {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val db =
                Room.inMemoryDatabaseBuilder<NavifieldDatabase>(context = context)
                    .setDriver(BundledSQLiteDriver())
                    .setQueryCoroutineContext(Dispatchers.IO)
                    .build()
            openDb = db
            val dao = db.catalogDao()

            dao.upsertPlaylists(
                listOf(
                    ServerPlaylistEntity(
                        id = "pl-1",
                        name = "Initial Name",
                        songCount = 2,
                        durationSec = 300,
                        coverArtId = "cov-pl",
                        changedAt = null,
                        origin = PlaylistOrigin.SERVER.name,
                    ),
                ),
            )
            dao.upsertPlaylistTracks(
                listOf(
                    ServerPlaylistTrackEntity("pl-1", 0, "tr-1"),
                    ServerPlaylistTrackEntity("pl-1", 1, "tr-2"),
                ),
            )

            // Upserting parent playlist MUST NOT cascade-delete child playlist tracks.
            dao.upsertPlaylists(
                listOf(
                    ServerPlaylistEntity(
                        id = "pl-1",
                        name = "Updated Name",
                        songCount = 2,
                        durationSec = 305,
                        coverArtId = "cov-pl-2",
                        changedAt = Instant.parse("2026-01-01T00:00:00Z"),
                        origin = PlaylistOrigin.SERVER.name,
                    ),
                ),
            )
            assertEquals("Updated Name", dao.getPlaylistById("pl-1")?.name)
            assertEquals(listOf("tr-1", "tr-2"), dao.selectPlaylistTrackIds("pl-1"))

            // Chunked pruning handles > 1000 IDs cleanly inside a transaction without SQLite 999-param limit errors.
            val artists = (1..1050).map { idx -> ArtistEntity("ar-$idx", "Artist $idx", 1, null, false) }
            db.useWriterConnection { writer ->
                writer.immediateTransaction {
                    dao.upsertArtists(artists)
                    val toDelete = (1..1020).map { idx -> "ar-$idx" }
                    toDelete.chunked(500).forEach { chunk ->
                        dao.deleteArtistsByIds(chunk)
                    }
                }
            }
            assertEquals(30, dao.selectAllArtistIds().size)
        }
}
