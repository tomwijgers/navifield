package com.navifield.ui.detail

import com.navifield.domain.dispatchers.AppDispatchers
import com.navifield.domain.model.Album
import com.navifield.domain.model.AlbumDetail
import com.navifield.domain.model.Artist
import com.navifield.domain.model.ArtistDetail
import com.navifield.domain.model.NetworkTransport
import com.navifield.domain.model.PlaylistDetail
import com.navifield.domain.model.PlaylistOrigin
import com.navifield.domain.model.Track
import com.navifield.domain.repository.CatalogDetailRepository
import com.navifield.domain.repository.ConnectivityObserver
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class DetailViewModelsTest {
    private val testDispatcher = StandardTestDispatcher()
    private val dispatchers =
        object : AppDispatchers {
            override val io: CoroutineDispatcher = testDispatcher
            override val default: CoroutineDispatcher = testDispatcher
            override val main: CoroutineDispatcher = testDispatcher
        }

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun detailViewModelsObserveLiveUpdatesOfflineStateAndNullAsNotFound() =
        runTest(testDispatcher) {
            val artist = Artist("ar-1", "Boards of Canada", 1, null, false)
            val album = Album("al-1", "ar-1", "Boards of Canada", "Geogaddi", 2002, "Electronic", 1, 321, "cov-1", null, false)
            val track = Track("tr-1", "al-1", "ar-1", "Music Is Math", "Boards of Canada", "Geogaddi", 321, 1, 1, "Electronic", 2002, 945, "flac", 10L, "cov-1", null, false)

            val repo =
                FakeDetailRepo(
                    album = AlbumDetail(album, listOf(track), 321),
                    artist = ArtistDetail(artist, listOf(album), listOf(track)),
                    playlist = PlaylistDetail("pl-1", "Mix", null, listOf("cov-1"), PlaylistOrigin.SERVER, listOf(track), 321),
                )
            val connectivity = FakeConnectivity(online = true)

            val albumVm = AlbumDetailViewModel("al-1", repo, connectivity, dispatchers)
            val artistVm = ArtistDetailViewModel("ar-1", repo, connectivity, dispatchers)
            val playlistVm = PlaylistDetailViewModel("pl-1", repo, connectivity, dispatchers)
            advanceUntilIdle()

            assertEquals("Geogaddi", assertIs<AlbumDetailUiState.Content>(albumVm.uiState.value).detail.album.title)
            assertEquals("Boards of Canada", assertIs<ArtistDetailUiState.Content>(artistVm.uiState.value).detail.artist.name)
            assertEquals("Mix", assertIs<PlaylistDetailUiState.Content>(playlistVm.uiState.value).detail.name)

            connectivity.online.value = false
            advanceUntilIdle()
            assertTrue(assertIs<AlbumDetailUiState.Content>(albumVm.uiState.value).isOffline)
            assertTrue(assertIs<ArtistDetailUiState.Content>(artistVm.uiState.value).isOffline)
            assertTrue(assertIs<PlaylistDetailUiState.Content>(playlistVm.uiState.value).isOffline)

            // Deleting items transitions all three screens cleanly to NotFound
            repo.albumFlow.value = null
            repo.artistFlow.value = null
            repo.playlistFlow.value = null
            advanceUntilIdle()

            assertIs<AlbumDetailUiState.NotFound>(albumVm.uiState.value)
            assertIs<ArtistDetailUiState.NotFound>(artistVm.uiState.value)
            assertIs<PlaylistDetailUiState.NotFound>(playlistVm.uiState.value)
        }

    private class FakeDetailRepo(
        album: AlbumDetail?,
        artist: ArtistDetail?,
        playlist: PlaylistDetail?,
    ) : CatalogDetailRepository {
        val albumFlow = MutableStateFlow(album)
        val artistFlow = MutableStateFlow(artist)
        val playlistFlow = MutableStateFlow(playlist)

        override fun observeAlbumDetail(albumId: String): Flow<AlbumDetail?> = albumFlow

        override fun observeArtistDetail(artistId: String): Flow<ArtistDetail?> = artistFlow

        override fun observePlaylistDetail(playlistId: String): Flow<PlaylistDetail?> = playlistFlow
    }

    private class FakeConnectivity(online: Boolean) : ConnectivityObserver {
        val online = MutableStateFlow(online)

        override fun observeIsOnline(): Flow<Boolean> = online

        override suspend fun isCurrentlyOnline(): Boolean = online.value

        override fun observeTransport(): Flow<NetworkTransport> = flowOf(NetworkTransport.WIFI)

        override suspend fun currentTransport(): NetworkTransport = NetworkTransport.WIFI
    }
}
