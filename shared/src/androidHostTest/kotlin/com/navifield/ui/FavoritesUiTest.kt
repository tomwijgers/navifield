package com.navifield.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
import com.navifield.domain.model.Album
import com.navifield.domain.model.AlbumDetail
import com.navifield.domain.model.PlaybackStatus
import com.navifield.domain.model.ThemeMode
import com.navifield.domain.model.Track
import com.navifield.ui.components.TrackRow
import com.navifield.ui.detail.AlbumDetailScreenContent
import com.navifield.ui.detail.AlbumDetailUiState
import com.navifield.ui.home.HomeScreenContent
import com.navifield.ui.home.HomeUiState
import com.navifield.ui.player.MiniPlayerBar
import com.navifield.ui.player.NowPlayingSheetContent
import com.navifield.ui.player.PlayerUiState
import com.navifield.ui.theme.NavifieldTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FavoritesUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun miniPlayerHeartButtonEnforcesAccessibleBoundsAndLabel() {
        var miniClicks = 0
        val track = sampleTrack("tr-1", isStarred = false)

        composeRule.setContent {
            NavifieldTheme(themeMode = ThemeMode.DARK) {
                MiniPlayerBar(
                    state = PlayerUiState(currentTrack = track, status = PlaybackStatus.Playing, isFavorite = false),
                    onExpand = {},
                    onTogglePlayPause = {},
                    onToggleFavorite = { miniClicks++ },
                )
            }
        }
        composeRule.onNodeWithContentDescription("Add to favorites")
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        assertEquals(1, miniClicks)
    }

    @Test
    fun nowPlayingHeartButtonEnforcesAccessibleBoundsAndLabel() {
        var nowPlayingClicks = 0
        val starredTrack = sampleTrack("tr-2", isStarred = true)

        composeRule.setContent {
            NavifieldTheme(themeMode = ThemeMode.DARK) {
                NowPlayingSheetContent(
                    state = PlayerUiState(currentTrack = starredTrack, status = PlaybackStatus.Playing, isFavorite = true),
                    onDismiss = {},
                    onTogglePlayPause = {},
                    onSkipPrevious = {},
                    onSkipNext = {},
                    onToggleShuffle = {},
                    onCycleRepeat = {},
                    onScrubStart = {},
                    onScrubChange = {},
                    onScrubFinish = {},
                    onToggleFavorite = { nowPlayingClicks++ },
                )
            }
        }
        composeRule.onNodeWithContentDescription("Remove from favorites")
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        assertEquals(1, nowPlayingClicks)
    }

    @Test
    fun trackRowHeartButtonEnforcesAccessibleBoundsAndLabel() {
        var trackRowClicks = 0
        val starredTrack = sampleTrack("tr-2", isStarred = true)

        composeRule.setContent {
            NavifieldTheme(themeMode = ThemeMode.DARK) {
                TrackRow(
                    track = starredTrack,
                    onToggleFavorite = { trackRowClicks++ },
                )
            }
        }
        composeRule.onNodeWithContentDescription("Remove from favorites")
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        assertEquals(1, trackRowClicks)
    }

    @Test
    fun albumDetailHeaderHeartButtonEnforcesAccessibleBoundsAndLabel() {
        var albumClicks = 0
        val starredTrack = sampleTrack("tr-2", isStarred = true)
        val album = sampleAlbum("al-1", isStarred = false)

        composeRule.setContent {
            NavifieldTheme(themeMode = ThemeMode.DARK) {
                AlbumDetailScreenContent(
                    state = AlbumDetailUiState.Content(AlbumDetail(album, listOf(starredTrack), 180), isOffline = false),
                    onNavigateBack = {},
                    onOpenArtist = {},
                    onToggleAlbumFavorite = { albumClicks++ },
                )
            }
        }
        composeRule.onNodeWithTag("album_detail_list").performScrollToNode(hasText("Play"))
        composeRule.onNodeWithContentDescription("Add to favorites")
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        assertEquals(1, albumClicks)
    }

    @Test
    fun albumDetailActionRowWrapsCleanlyAt200PercentFontScaleWithoutSqueezingHeart() {
        val starredTrack = sampleTrack("tr-2", isStarred = true)
        val album = sampleAlbum("al-1", isStarred = true)

        composeRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density = baseDensity.density, fontScale = 2.0f),
            ) {
                NavifieldTheme(themeMode = ThemeMode.DARK) {
                    AlbumDetailScreenContent(
                        state = AlbumDetailUiState.Content(AlbumDetail(album, listOf(starredTrack), 180), isOffline = false),
                        onNavigateBack = {},
                        onOpenArtist = {},
                        onPlay = {},
                        onShuffle = {},
                        onDownloadOffline = {},
                        onToggleAlbumFavorite = {},
                    )
                }
            }
        }

        composeRule.onNodeWithTag("album_detail_list").performScrollToNode(hasText("Play"))
        composeRule.onNodeWithText("Play").assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithText("Shuffle").assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithContentDescription("Remove from favorites")
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
            .assertIsDisplayed()
    }

    @Test
    fun homeFavoritesCarouselRendersAlbumsAndTracksAndDispatchesClicks() {
        var openedAlbumId: String? = null
        var playedTrackId: String? = null
        val favAlbum = sampleAlbum("al-fav", isStarred = true)
        val favTrack = sampleTrack("tr-fav", isStarred = true)

        composeRule.setContent {
            NavifieldTheme(themeMode = ThemeMode.DARK) {
                HomeScreenContent(
                    state =
                        HomeUiState(
                            favoriteAlbums = listOf(favAlbum),
                            favoriteTracks = listOf(favTrack),
                            isOffline = false,
                            isLoading = false,
                        ),
                    onSyncNow = {},
                    onOpenSettings = {},
                    onOpenAlbum = { openedAlbumId = it },
                    onOpenPlaylist = {},
                    onPlayTrack = { playedTrackId = it.id },
                )
            }
        }

        composeRule.onNodeWithText("Favorites").assertIsDisplayed()
        composeRule.onNodeWithText("Album al-fav")
            .assertWidthIsAtLeast(48.dp)
            .performClick()
        assertEquals("al-fav", openedAlbumId)

        composeRule.onNodeWithTag("track_card_tr-fav")
            .assertWidthIsAtLeast(48.dp)
            .performClick()
        assertEquals("tr-fav", playedTrackId)
    }

    @Test
    fun homeFavoritesCarouselHidesWhenEmpty() {
        composeRule.setContent {
            NavifieldTheme(themeMode = ThemeMode.DARK) {
                HomeScreenContent(
                    state =
                        HomeUiState(
                            recentlyAddedAlbums = listOf(sampleAlbum("al-1", isStarred = false)),
                            favoriteAlbums = emptyList(),
                            favoriteTracks = emptyList(),
                            isOffline = false,
                            isLoading = false,
                        ),
                    onSyncNow = {},
                    onOpenSettings = {},
                    onOpenAlbum = {},
                    onOpenPlaylist = {},
                )
            }
        }

        val hasFavoritesHeader =
            composeRule.onAllNodes(hasText("Favorites"))
                .fetchSemanticsNodes()
                .isNotEmpty()
        assertFalse(hasFavoritesHeader)
    }

    @Test
    fun homeFavoritesTracksDimAndDisableWhenOffline() {
        val favTrack = sampleTrack("tr-fav", isStarred = true)

        composeRule.setContent {
            NavifieldTheme(themeMode = ThemeMode.DARK) {
                HomeScreenContent(
                    state =
                        HomeUiState(
                            favoriteTracks = listOf(favTrack),
                            isOffline = true,
                            isLoading = false,
                        ),
                    onSyncNow = {},
                    onOpenSettings = {},
                    onOpenAlbum = {},
                    onOpenPlaylist = {},
                    onPlayTrack = {},
                )
            }
        }

        composeRule.onNodeWithTag("track_card_tr-fav").assertIsNotEnabled()
        val offlineDesc =
            composeRule.onNodeWithTag("track_card_tr-fav")
                .fetchSemanticsNode()
                .config[SemanticsProperties.StateDescription]
        assertEquals("Unavailable offline", offlineDesc)
    }

    @Test
    fun homeFavoritesTrackCardsHighlightActiveTrackAndExposeOverflowActions() {
        val favTrack = sampleTrack("tr-fav-1", isStarred = true)
        var playedTrack: Track? = null
        var playNextTrack: Track? = null
        var addToQueueTrack: Track? = null
        var expectedAccent = Color.Unspecified

        composeRule.setContent {
            NavifieldTheme(themeMode = ThemeMode.DARK) {
                expectedAccent = NavifieldTheme.colors.accentPrimary
                HomeScreenContent(
                    state =
                        HomeUiState(
                            favoriteTracks = listOf(favTrack),
                            isOffline = false,
                            isLoading = false,
                        ),
                    onSyncNow = {},
                    onOpenSettings = {},
                    onOpenAlbum = {},
                    onOpenPlaylist = {},
                    activeTrackId = "tr-fav-1",
                    onPlayTrack = { playedTrack = it },
                    onPlayNext = { playNextTrack = it },
                    onAddToQueue = { addToQueueTrack = it },
                )
            }
        }

        val layouts = mutableListOf<TextLayoutResult>()
        composeRule.onNodeWithTag("track_card_title_tr-fav-1", useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        assertEquals(expectedAccent, layouts.single().layoutInput.style.color)

        composeRule.onNodeWithTag("track_card_tr-fav-1").performClick()
        assertEquals(favTrack, playedTrack)

        composeRule.onNodeWithTag("track_card_overflow_tr-fav-1")
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Add to Queue").performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeBy(1_000L)
        composeRule.waitForIdle()
        assertEquals(favTrack, addToQueueTrack)
        assertEquals(null, playNextTrack)
    }

    private fun sampleAlbum(
        id: String,
        isStarred: Boolean,
    ): Album =
        Album(
            id = id,
            artistId = "ar-1",
            artistName = "Boards of Canada",
            title = "Album $id",
            year = 2002,
            genre = "Electronic",
            songCount = 1,
            durationSec = 180,
            coverArtId = "cov-1",
            createdAt = null,
            isStarred = isStarred,
        )

    private fun sampleTrack(
        id: String,
        isStarred: Boolean,
    ): Track =
        Track(
            id = id,
            albumId = "al-1",
            artistId = "ar-1",
            title = "Track $id",
            artistName = "Boards of Canada",
            albumTitle = "Album al-1",
            durationSec = 180,
            trackNumber = 1,
            discNumber = 1,
            genre = "Electronic",
            year = 2002,
            bitRateKbps = 320,
            suffix = "flac",
            sizeBytes = 100L,
            coverArtId = "cov-1",
            createdAt = null,
            isStarred = isStarred,
        )
}
