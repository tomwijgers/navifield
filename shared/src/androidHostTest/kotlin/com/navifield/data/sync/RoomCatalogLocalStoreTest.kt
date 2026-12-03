package com.navifield.data.sync

import android.content.Context
import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.test.core.app.ApplicationProvider
import com.navifield.data.local.NavifieldDatabase
import com.navifield.data.network.mapper.StarredIds
import com.navifield.domain.model.Album
import com.navifield.domain.model.Artist
import com.navifield.domain.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.Instant
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RoomCatalogLocalStoreTest {
    private lateinit var database: NavifieldDatabase
    private lateinit var store: RoomCatalogLocalStore

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database =
            Room.inMemoryDatabaseBuilder<NavifieldDatabase>(context = context)
                .setDriver(BundledSQLiteDriver())
                .setQueryCoroutineContext(Dispatchers.IO)
                .build()
        store = RoomCatalogLocalStore(database = database, catalogDao = database.catalogDao())
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun upsertsPreserveExistingStarsAndRemoveDroppedAlbumTracks() =
        runTest {
            val created = Instant.parse("2025-10-01T00:00:00Z")
            val artist = Artist("ar-1", "Artist One", 1, null, isStarred = false)
            val album = Album("al-1", "ar-1", "Artist One", "Album One", 2025, "Ambient", 2, 200, null, created, isStarred = false)
            val track1 = Track("tr-1", "al-1", "ar-1", "Track 1", "Artist One", "Album One", 100, 1, 1, "Ambient", 2025, 320, "flac", 10L, null, created, isStarred = false)
            val track2 = Track("tr-2", "al-1", "ar-1", "Track 2", "Artist One", "Album One", 100, 2, 1, "Ambient", 2025, 320, "flac", 10L, null, created, isStarred = false)

            store.upsertArtists(listOf(artist))
            store.upsertAlbumWithTracks(album, listOf(track1, track2))
            store.applyStarred(StarredIds(artistIds = setOf("ar-1"), albumIds = setOf("al-1"), trackIds = setOf("tr-1")))

            // Re-upserting incoming DTOs (where isStarred = false) must preserve existing local stars mid-sync
            store.upsertArtists(listOf(artist.copy(albumCount = 2, isStarred = false)))
            store.upsertAlbumsPage(listOf(album.copy(isStarred = false)))
            store.upsertAlbumWithTracks(album.copy(songCount = 1, isStarred = false), listOf(track1.copy(isStarred = false)))

            val dao = database.catalogDao()
            assertEquals(listOf("ar-1"), dao.selectStarredArtistIds())
            assertEquals(listOf("al-1"), dao.selectStarredAlbumIds())
            assertEquals(listOf("tr-1"), dao.selectStarredTrackIds())

            // Track removed when album shrunk MUST be deleted by upsertAlbumWithTracks
            val remainingTrackIds = dao.selectTrackIdsForAlbum("al-1")
            assertTrue("tr-1" in remainingTrackIds)
            assertFalse("tr-2" in remainingTrackIds)
        }
}
