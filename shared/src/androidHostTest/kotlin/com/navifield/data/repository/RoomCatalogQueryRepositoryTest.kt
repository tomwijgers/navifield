package com.navifield.data.repository

import android.content.Context
import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.test.core.app.ApplicationProvider
import com.navifield.data.local.NavifieldDatabase
import com.navifield.data.local.entity.AlbumEntity
import com.navifield.data.local.entity.ArtistEntity
import com.navifield.data.local.entity.GenreEntity
import com.navifield.data.local.entity.ServerPlaylistEntity
import com.navifield.data.local.entity.ServerPlaylistTrackEntity
import com.navifield.data.local.entity.TrackEntity
import com.navifield.domain.model.LibraryFilter
import com.navifield.domain.model.LibraryItems
import com.navifield.domain.model.LibrarySort
import com.navifield.domain.model.PlaylistOrigin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.Instant
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RoomCatalogQueryRepositoryTest {
    private lateinit var database: NavifieldDatabase
    private lateinit var repository: RoomCatalogQueryRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database =
            Room.inMemoryDatabaseBuilder<NavifieldDatabase>(context = context)
                .setDriver(BundledSQLiteDriver())
                .setQueryCoroutineContext(Dispatchers.IO)
                .build()
        repository = RoomCatalogQueryRepository(database.catalogQueryDao())
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun observeLibrarySupportsAllFiveFiltersBothSortsAndOfflineOnlyGracefully() =
        runTest {
            seedSampleCatalog()

            val albumsRecent = repository.observeLibrary(LibraryFilter.ALBUMS, LibrarySort.RECENTS, offlineOnly = false).first()
            assertEquals(listOf("al-new", "al-old"), (albumsRecent as LibraryItems.Albums).items.map { it.id })

            val albumsAlpha = repository.observeLibrary(LibraryFilter.ALBUMS, LibrarySort.ALPHABETICAL, offlineOnly = false).first()
            assertEquals(listOf("al-old", "al-new"), (albumsAlpha as LibraryItems.Albums).items.map { it.id }) // "Alpha Album" before "Zeta Album"

            val artistsRecent = repository.observeLibrary(LibraryFilter.ARTISTS, LibrarySort.RECENTS, offlineOnly = false).first()
            assertEquals(listOf("ar-b", "ar-a"), (artistsRecent as LibraryItems.Artists).items.map { it.id })

            val artistsAlpha = repository.observeLibrary(LibraryFilter.ARTISTS, LibrarySort.ALPHABETICAL, offlineOnly = false).first()
            assertEquals(listOf("ar-a", "ar-b"), (artistsAlpha as LibraryItems.Artists).items.map { it.id })

            val playlistsRecent = repository.observeLibrary(LibraryFilter.PLAYLISTS, LibrarySort.RECENTS, offlineOnly = false).first()
            assertEquals(listOf("pl-2", "pl-1"), (playlistsRecent as LibraryItems.Playlists).items.map { it.id })

            val playlistsAlpha = repository.observeLibrary(LibraryFilter.PLAYLISTS, LibrarySort.ALPHABETICAL, offlineOnly = false).first()
            assertEquals(listOf("pl-1", "pl-2"), (playlistsAlpha as LibraryItems.Playlists).items.map { it.id })

            val favorites = repository.observeLibrary(LibraryFilter.FAVORITES, LibrarySort.RECENTS, offlineOnly = false).first()
            val favItems = favorites as LibraryItems.Favorites
            assertEquals(listOf("al-new"), favItems.albums.map { it.id })
            assertEquals(listOf("tr-2"), favItems.tracks.map { it.id })

            val downloaded = repository.observeLibrary(LibraryFilter.DOWNLOADED, LibrarySort.RECENTS, offlineOnly = false).first()
            assertTrue((downloaded as LibraryItems.Downloaded).tracks.isEmpty())

            val offlineAlbums = repository.observeLibrary(LibraryFilter.ALBUMS, LibrarySort.RECENTS, offlineOnly = true).first()
            assertTrue((offlineAlbums as LibraryItems.Albums).items.isEmpty())

            val offlineFavs = repository.observeLibrary(LibraryFilter.FAVORITES, LibrarySort.RECENTS, offlineOnly = true).first()
            val offlineFavItems = offlineFavs as LibraryItems.Favorites
            assertTrue(offlineFavItems.albums.isEmpty())
            assertTrue(offlineFavItems.tracks.isEmpty())
        }

    @Test
    fun searchCatalogEscapesWildcardsFiltersByGenreAndHomeQueriesReturnSyncedShelves() =
        runTest {
            seedSampleCatalog()

            val emptyResult = repository.searchCatalog(query = "   ", genre = null).first()
            assertTrue(emptyResult.tracks.isEmpty())
            assertTrue(emptyResult.albums.isEmpty())
            assertTrue(emptyResult.artists.isEmpty())
            assertTrue(emptyResult.playlists.isEmpty())

            // SQL LIKE wildcard escaping: "50%" must match "50% Club" and NOT "500 Miles"
            val percentSearch = repository.searchCatalog(query = "50%", genre = null).first()
            assertEquals(listOf("tr-1"), percentSearch.tracks.map { it.id })

            // Underscore wildcard escaping: "mix_one" matches literally
            val underscoreSearch = repository.searchCatalog(query = "mix_one", genre = null).first()
            assertEquals(listOf("pl-1"), underscoreSearch.playlists.map { it.id })

            // Genre-only filter returns items matching Electronic
            val genreOnly = repository.searchCatalog(query = "", genre = "Electronic").first()
            assertEquals(listOf("tr-2"), genreOnly.tracks.map { it.id })
            assertEquals(listOf("al-new"), genreOnly.albums.map { it.id })

            // Home & genre discovery streams
            assertEquals(listOf("Ambient", "Electronic"), repository.observeGenres().first())
            assertEquals(listOf("al-new"), repository.observeRecentlyAddedAlbums(limit = 1).first().map { it.id })
            assertEquals(listOf("pl-2"), repository.observeServerPlaylists(limit = 1).first().map { it.id })
        }

    private suspend fun seedSampleCatalog() {
        val dao = database.catalogDao()
        dao.upsertArtists(
            listOf(
                ArtistEntity("ar-a", "Aaron Artist", 1, null, isStarred = false),
                ArtistEntity("ar-b", "Boreal", 1, "cov-b", isStarred = true),
            ),
        )
        dao.upsertAlbums(
            listOf(
                AlbumEntity("al-old", "ar-a", "Aaron Artist", "Alpha Album", 2020, "Ambient", 2, 200, null, Instant.parse("2025-01-01T00:00:00Z"), isStarred = false),
                AlbumEntity("al-new", "ar-b", "Boreal", "Zeta Album", 2024, "Electronic", 1, 180, "cov-new", Instant.parse("2026-01-15T00:00:00Z"), isStarred = true),
            ),
        )
        dao.upsertTracks(
            listOf(
                TrackEntity("tr-1", "al-old", "ar-a", "50% Club", "Aaron Artist", "Alpha Album", 100, 1, 1, "Ambient", 2020, 320, "mp3", 1000L, null, Instant.parse("2025-01-01T00:00:00Z"), isStarred = false),
                TrackEntity("tr-3", "al-old", "ar-a", "500 Miles", "Aaron Artist", "Alpha Album", 100, 2, 1, "Ambient", 2020, 320, "mp3", 1000L, null, Instant.parse("2025-01-01T00:00:00Z"), isStarred = false),
                TrackEntity("tr-2", "al-new", "ar-b", "Neon Drift", "Boreal", "Zeta Album", 180, 1, 1, "Electronic", 2024, 900, "flac", 5000L, "cov-new", Instant.parse("2026-01-15T00:00:00Z"), isStarred = true),
            ),
        )
        dao.upsertGenres(
            listOf(
                GenreEntity("Electronic", 1, 1),
                GenreEntity("Ambient", 2, 1),
            ),
        )
        dao.upsertPlaylists(
            listOf(
                ServerPlaylistEntity("pl-1", "Alpha mix_one", 2, 200, null, Instant.parse("2025-06-01T00:00:00Z"), PlaylistOrigin.SERVER.name),
                ServerPlaylistEntity("pl-2", "Zebra mixtape", 1, 180, "cov-pl", Instant.parse("2026-02-01T00:00:00Z"), PlaylistOrigin.SERVER.name),
            ),
        )
        dao.upsertPlaylistTracks(
            listOf(
                ServerPlaylistTrackEntity("pl-1", 0, "tr-1"),
                ServerPlaylistTrackEntity("pl-1", 1, "tr-3"),
                ServerPlaylistTrackEntity("pl-2", 0, "tr-2"),
            ),
        )
    }
}
