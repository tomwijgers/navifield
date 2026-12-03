package com.navifield.data.repository

import android.content.Context
import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.test.core.app.ApplicationProvider
import com.navifield.data.local.NavifieldDatabase
import com.navifield.data.local.entity.AlbumEntity
import com.navifield.data.local.entity.ArtistEntity
import com.navifield.data.local.entity.ServerPlaylistEntity
import com.navifield.data.local.entity.ServerPlaylistTrackEntity
import com.navifield.data.local.entity.TrackEntity
import com.navifield.domain.model.PlaylistOrigin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.Instant
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RoomCatalogDetailRepositoryTest {
    private lateinit var database: NavifieldDatabase
    private lateinit var repository: RoomCatalogDetailRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database =
            Room.inMemoryDatabaseBuilder<NavifieldDatabase>(context = context)
                .setDriver(BundledSQLiteDriver())
                .setQueryCoroutineContext(Dispatchers.IO)
                .build()
        repository = RoomCatalogDetailRepository(database.catalogDetailDao())
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun observeAlbumArtistAndPlaylistDetailsSortComputeTotalsDeriveCollageAndEmitNullWhenDeleted() =
        runTest {
            seedCatalog()

            val albumDetail = repository.observeAlbumDetail("al-1").first()
            assertNotNull(albumDetail)
            assertEquals("Geogaddi", albumDetail!!.album.title)
            assertEquals(listOf("tr-d1-t1", "tr-d1-t2", "tr-d2-t1"), albumDetail.tracks.map { it.id })
            assertEquals(100 + 200 + 150, albumDetail.totalDurationSec)

            val artistDetail = repository.observeArtistDetail("ar-1").first()
            assertNotNull(artistDetail)
            assertEquals("Boards of Canada", artistDetail!!.artist.name)
            assertEquals(listOf("al-2", "al-1"), artistDetail.albums.map { it.id }) // 2005 before 2002
            assertEquals(6, artistDetail.tracks.size)

            val playlistDetail = repository.observePlaylistDetail("pl-1").first()
            assertNotNull(playlistDetail)
            assertEquals(PlaylistOrigin.SERVER, playlistDetail!!.origin)
            // Strict playlist position order preserved + duplicates kept
            assertEquals(listOf("tr-d2-t1", "tr-d1-t1", "tr-a2-t1", "tr-a2-t2", "tr-a2-t3", "tr-d1-t1"), playlistDetail.tracks.map { it.id })
            assertEquals(listOf("cov-d2", "cov-d1", "cov-a2-1", "cov-a2-2"), playlistDetail.collageCoverArtIds)
            assertEquals(150 + 100 + 120 + 130 + 140 + 100, playlistDetail.totalDurationSec)

            // Deleting album/artist/playlist emits null cleanly instead of crashing
            val catalogDao = database.catalogDao()
            catalogDao.deleteAlbumsByIds(listOf("al-1"))
            catalogDao.deleteArtistsByIds(listOf("ar-1"))
            catalogDao.deletePlaylistsByIds(listOf("pl-1"))

            assertNull(repository.observeAlbumDetail("al-1").first())
            assertNull(repository.observeArtistDetail("ar-1").first())
            assertNull(repository.observePlaylistDetail("pl-1").first())
        }

    private suspend fun seedCatalog() {
        val dao = database.catalogDao()
        dao.upsertArtists(listOf(ArtistEntity("ar-1", "Boards of Canada", 2, "cov-ar1", true)))
        dao.upsertAlbums(
            listOf(
                AlbumEntity("al-1", "ar-1", "Boards of Canada", "Geogaddi", 2002, "Electronic", 3, 450, "cov-d1", Instant.parse("2025-01-01T00:00:00Z"), false),
                AlbumEntity("al-2", "ar-1", "Boards of Canada", "The Campfire Headphase", 2005, "Electronic", 3, 390, "cov-a2-1", Instant.parse("2025-02-01T00:00:00Z"), true),
            ),
        )
        dao.upsertTracks(
            listOf(
                TrackEntity("tr-d2-t1", "al-1", "ar-1", "Disc 2 Track 1", "Boards of Canada", "Geogaddi", 150, 1, 2, "Electronic", 2002, 320, "flac", 10L, "cov-d2", null, false),
                TrackEntity("tr-d1-t2", "al-1", "ar-1", "Disc 1 Track 2", "Boards of Canada", "Geogaddi", 200, 2, 1, "Electronic", 2002, 320, "flac", 10L, "cov-d1", null, false),
                TrackEntity("tr-d1-t1", "al-1", "ar-1", "Disc 1 Track 1", "Boards of Canada", "Geogaddi", 100, 1, 1, "Electronic", 2002, 320, "flac", 10L, "cov-d1", null, true),
                TrackEntity("tr-a2-t1", "al-2", "ar-1", "Chromakey Dreamcoat", "Boards of Canada", "The Campfire Headphase", 120, 1, 1, "Electronic", 2005, 320, "flac", 10L, "cov-a2-1", null, false),
                TrackEntity("tr-a2-t2", "al-2", "ar-1", "Satellite Anthem Icarus", "Boards of Canada", "The Campfire Headphase", 130, 2, 1, "Electronic", 2005, 320, "flac", 10L, "cov-a2-2", null, false),
                TrackEntity("tr-a2-t3", "al-2", "ar-1", "Peacock Tail", "Boards of Canada", "The Campfire Headphase", 140, 3, 1, "Electronic", 2005, 320, "flac", 10L, "cov-a2-3", null, false),
            ),
        )
        dao.upsertPlaylists(
            listOf(
                ServerPlaylistEntity("pl-1", "Server Mix", 5, 640, null, Instant.parse("2026-01-01T00:00:00Z"), PlaylistOrigin.SERVER.name),
            ),
        )
        dao.upsertPlaylistTracks(
            listOf(
                ServerPlaylistTrackEntity("pl-1", 0, "tr-d2-t1"),
                ServerPlaylistTrackEntity("pl-1", 1, "tr-d1-t1"),
                ServerPlaylistTrackEntity("pl-1", 2, "tr-a2-t1"),
                ServerPlaylistTrackEntity("pl-1", 3, "tr-a2-t2"),
                ServerPlaylistTrackEntity("pl-1", 4, "tr-a2-t3"),
                ServerPlaylistTrackEntity("pl-1", 5, "tr-d1-t1"),
            ),
        )
    }
}
