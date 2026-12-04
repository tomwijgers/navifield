package com.navifield.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.navifield.domain.model.PlaybackContainerContext
import com.navifield.domain.model.QuickResumeType
import com.navifield.domain.model.ServerConfig
import com.navifield.domain.model.SyncStatus
import com.navifield.domain.model.ThemeMode
import com.navifield.domain.repository.AppPreferencesRepository
import com.navifield.domain.repository.CatalogSyncRepository
import com.navifield.domain.repository.ConnectivityObserver
import com.navifield.domain.repository.SecretStore
import com.navifield.ui.components.LoadingState
import com.navifield.ui.detail.AlbumDetailScreen
import com.navifield.ui.detail.AlbumDetailViewModel
import com.navifield.ui.detail.ArtistDetailScreen
import com.navifield.ui.detail.ArtistDetailViewModel
import com.navifield.ui.detail.PlaylistDetailScreen
import com.navifield.ui.detail.PlaylistDetailViewModel
import com.navifield.ui.home.HomeScreen
import com.navifield.ui.home.HomeViewModel
import com.navifield.ui.library.LibraryScreen
import com.navifield.ui.library.LibraryViewModel
import com.navifield.ui.onboarding.OnboardingScreen
import com.navifield.ui.onboarding.OnboardingViewModel
import com.navifield.ui.player.MiniPlayerBar
import com.navifield.ui.player.NowPlayingSheet
import com.navifield.ui.player.PlayerViewModel
import com.navifield.ui.player.QueueBottomSheet
import com.navifield.ui.player.QueueSheetViewModel
import com.navifield.ui.search.SearchScreen
import com.navifield.ui.search.SearchViewModel
import com.navifield.ui.settings.SettingsScreen
import com.navifield.ui.settings.SettingsViewModel
import com.navifield.ui.theme.NavifieldTheme
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

private data class RootAppState(
    val serverConfig: ServerConfig?,
    val hasStoredPassword: Boolean,
    val themeMode: ThemeMode,
    val isOffline: Boolean,
    val isSyncing: Boolean,
    val syncProgress: Float?,
)

/**
 * Koin-wired root entry composable bridging preferences, connectivity, catalog sync,
 * auth onboarding, settings, and Milestone 1 browsing screens into [NavifieldApp].
 */
@Composable
fun NavifieldRoot(
    preferencesRepository: AppPreferencesRepository = koinInject(),
    secretStore: SecretStore = koinInject(),
    connectivityObserver: ConnectivityObserver = koinInject(),
    catalogSyncRepository: CatalogSyncRepository = koinInject(),
    onDarkThemeChanged: (Boolean) -> Unit = {},
) {
    var authRefreshToken by remember { mutableIntStateOf(0) }
    val initialState by produceState<RootAppState?>(
        initialValue = null,
        preferencesRepository,
        secretStore,
        connectivityObserver,
        catalogSyncRepository,
        authRefreshToken,
    ) {
        val authStateFlow =
            preferencesRepository.observeServerConfig()
                .distinctUntilChanged()
                .map { config ->
                    val hasPassword = config != null && !secretStore.getNavidromePassword().isNullOrEmpty()
                    config to hasPassword
                }
        combine(
            authStateFlow,
            preferencesRepository.observeThemeMode(),
            connectivityObserver.observeIsOnline(),
            catalogSyncRepository.observeSyncStatus(),
        ) { (config, hasPassword), theme, isOnline, syncStatus ->
            val progress =
                (syncStatus as? SyncStatus.Syncing)?.let { syncing ->
                    val total = syncing.totalAlbums
                    if (total != null && total > 0) {
                        (syncing.completedAlbums.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                    } else {
                        null
                    }
                }
            RootAppState(
                serverConfig = config,
                hasStoredPassword = hasPassword,
                themeMode = theme,
                isOffline = !isOnline,
                isSyncing = syncStatus is SyncStatus.Syncing,
                syncProgress = progress,
            )
        }.collect { value = it }
    }

    val state = initialState
    val systemDark = isSystemInDarkTheme()
    val resolvedDarkTheme =
        when (state?.themeMode ?: ThemeMode.DARK) {
            ThemeMode.DARK -> true
            ThemeMode.LIGHT -> false
            ThemeMode.SYSTEM -> systemDark
        }
    LaunchedEffect(resolvedDarkTheme) {
        onDarkThemeChanged(resolvedDarkTheme)
    }

    if (state == null) {
        NavifieldTheme(themeMode = ThemeMode.DARK) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = NavifieldTheme.colors.surfacePrimary,
            ) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    LoadingState()
                }
            }
        }
        return
    }

    val isConfigured = state.serverConfig != null && state.hasStoredPassword
    val playerViewModel: PlayerViewModel = koinViewModel()
    val hasActiveTrack by playerViewModel.hasActiveTrack.collectAsStateWithLifecycle()
    val queueSheetViewModel: QueueSheetViewModel = koinViewModel()
    var isNowPlayingExpanded by remember { mutableStateOf(false) }
    var isQueueSheetOpen by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(isConfigured) {
        if (isConfigured) {
            playerViewModel.restoreQueueIfNeeded()
        }
    }

    LaunchedEffect(hasActiveTrack) {
        if (!hasActiveTrack) {
            isNowPlayingExpanded = false
            isQueueSheetOpen = false
        }
    }

    LaunchedEffect(playerViewModel) {
        playerViewModel.notices.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    val activeSnackbarHost: @Composable () -> Unit = {
        SnackbarHost(hostState = snackbarHostState) { data ->
            Snackbar(
                snackbarData = data,
                containerColor = NavifieldTheme.colors.surfaceElevated,
                contentColor = NavifieldTheme.colors.textPrimary,
            )
        }
    }

    NavifieldApp(
        isServerConfigured = isConfigured,
        themeMode = state.themeMode,
        isOffline = state.isOffline,
        isSyncing = state.isSyncing,
        syncProgress = state.syncProgress,
        snackbarHost = {
            if (!isNowPlayingExpanded && !isQueueSheetOpen) {
                activeSnackbarHost()
            }
        },
        miniPlayerSlot =
            if (hasActiveTrack) {
                {
                    val miniPlayerState by playerViewModel.uiState.collectAsStateWithLifecycle()
                    MiniPlayerBar(
                        state = miniPlayerState,
                        onExpand = { isNowPlayingExpanded = true },
                        onTogglePlayPause = playerViewModel::togglePlayPause,
                        onToggleFavorite = playerViewModel::toggleCurrentTrackFavorite,
                    )
                }
            } else {
                null
            },
        onboardingContent = { isEditMode, onConnected, onNavigateBack ->
            val onboardingViewModel: OnboardingViewModel =
                koinViewModel(key = "onboarding_$isEditMode") {
                    parametersOf(isEditMode)
                }
            OnboardingScreen(
                viewModel = onboardingViewModel,
                onConnected = {
                    authRefreshToken++
                    onConnected()
                },
                onNavigateBack = onNavigateBack,
            )
        },
        homeContent = { onOpenSettings, onOpenAlbum, onOpenPlaylist ->
            val homeViewModel: HomeViewModel = koinViewModel()
            val highlight by playerViewModel.activeHighlight.collectAsStateWithLifecycle()
            HomeScreen(
                viewModel = homeViewModel,
                onOpenSettings = onOpenSettings,
                onOpenAlbum = onOpenAlbum,
                onOpenPlaylist = onOpenPlaylist,
                activeTrackId = highlight.trackId,
                onPlayTrack = { track -> playerViewModel.playTracks(listOf(track), startIndex = 0) },
                onPlayNext = playerViewModel::playNext,
                onAddToQueue = playerViewModel::addToQueue,
            )
        },
        searchContent = { onOpenAlbum, onOpenArtist, onOpenPlaylist ->
            val searchViewModel: SearchViewModel = koinViewModel()
            val highlight by playerViewModel.activeHighlight.collectAsStateWithLifecycle()
            SearchScreen(
                viewModel = searchViewModel,
                onOpenAlbum = onOpenAlbum,
                onOpenArtist = onOpenArtist,
                onOpenPlaylist = onOpenPlaylist,
                activeTrackId = highlight.trackId,
                isOffline = state.isOffline,
                onPlayTrack = { track -> playerViewModel.playTracks(listOf(track), startIndex = 0) },
                onPlayNext = playerViewModel::playNext,
                onAddToQueue = playerViewModel::addToQueue,
            )
        },
        libraryContent = { onOpenAlbum, onOpenArtist, onOpenPlaylist ->
            val libraryViewModel: LibraryViewModel = koinViewModel()
            LibraryScreen(
                viewModel = libraryViewModel,
                onOpenAlbum = onOpenAlbum,
                onOpenArtist = onOpenArtist,
                onOpenPlaylist = onOpenPlaylist,
                onSyncNow = libraryViewModel::onSyncNow,
            )
        },
        settingsContent = { onNavigateBack, onEditServer, onDisconnected ->
            val settingsViewModel: SettingsViewModel = koinViewModel()
            SettingsScreen(
                viewModel = settingsViewModel,
                onNavigateBack = onNavigateBack,
                onEditServer = onEditServer,
                onDisconnected = onDisconnected,
            )
        },
        albumDetailContent = { albumId, onNavigateBack, onOpenArtist ->
            val viewModel: AlbumDetailViewModel =
                koinViewModel(key = "album_$albumId") { parametersOf(albumId) }
            val highlight by playerViewModel.activeHighlight.collectAsStateWithLifecycle()
            val sourceKey = "album:$albumId"
            AlbumDetailScreen(
                viewModel = viewModel,
                onNavigateBack = onNavigateBack,
                onOpenArtist = onOpenArtist,
                activeTrackId = highlight.activeTrackIdFor(sourceKey),
                activeTrackIndex = highlight.activeTrackIndexFor(sourceKey),
                onPlayTracks = { tracks, startIndex, shuffle ->
                    playerViewModel.playTracks(
                        tracks = tracks,
                        startIndex = startIndex,
                        shuffle = shuffle,
                        sourceKey = sourceKey,
                        containerContext = PlaybackContainerContext(albumId, QuickResumeType.ALBUM),
                    )
                },
                onToggleAlbumFavorite = playerViewModel::toggleAlbumFavorite,
                onToggleTrackFavorite = { track -> playerViewModel.toggleTrackFavorite(track.id) },
                onPlayNext = playerViewModel::playNext,
                onAddToQueue = playerViewModel::addToQueue,
            )
        },
        artistDetailContent = { artistId, onNavigateBack, onOpenAlbum ->
            val viewModel: ArtistDetailViewModel =
                koinViewModel(key = "artist_$artistId") { parametersOf(artistId) }
            val highlight by playerViewModel.activeHighlight.collectAsStateWithLifecycle()
            val sourceKey = "artist:$artistId"
            ArtistDetailScreen(
                viewModel = viewModel,
                onNavigateBack = onNavigateBack,
                onOpenAlbum = onOpenAlbum,
                activeTrackId = highlight.activeTrackIdFor(sourceKey),
                activeTrackIndex = highlight.activeTrackIndexFor(sourceKey),
                onPlayTracks = { tracks, startIndex, shuffle ->
                    playerViewModel.playTracks(tracks, startIndex, shuffle, sourceKey = sourceKey)
                },
                onToggleTrackFavorite = { track -> playerViewModel.toggleTrackFavorite(track.id) },
                onPlayNext = playerViewModel::playNext,
                onAddToQueue = playerViewModel::addToQueue,
            )
        },
        playlistDetailContent = { playlistId, onNavigateBack ->
            val viewModel: PlaylistDetailViewModel =
                koinViewModel(key = "playlist_$playlistId") { parametersOf(playlistId) }
            val highlight by playerViewModel.activeHighlight.collectAsStateWithLifecycle()
            val sourceKey = "playlist:$playlistId"
            PlaylistDetailScreen(
                viewModel = viewModel,
                onNavigateBack = onNavigateBack,
                activeTrackId = highlight.activeTrackIdFor(sourceKey),
                activeTrackIndex = highlight.activeTrackIndexFor(sourceKey),
                onPlayTracks = { tracks, startIndex, shuffle ->
                    playerViewModel.playTracks(
                        tracks = tracks,
                        startIndex = startIndex,
                        shuffle = shuffle,
                        sourceKey = sourceKey,
                        containerContext = PlaybackContainerContext(playlistId, QuickResumeType.SERVER_PLAYLIST),
                    )
                },
                onToggleTrackFavorite = { track -> playerViewModel.toggleTrackFavorite(track.id) },
                onPlayNext = playerViewModel::playNext,
                onAddToQueue = playerViewModel::addToQueue,
            )
        },
    )

    if (isNowPlayingExpanded && hasActiveTrack) {
        val sheetPlayerState by playerViewModel.uiState.collectAsStateWithLifecycle()
        NavifieldTheme(themeMode = state.themeMode) {
            NowPlayingSheet(
                state = sheetPlayerState,
                onDismiss = { isNowPlayingExpanded = false },
                onTogglePlayPause = playerViewModel::togglePlayPause,
                onToggleShuffle = playerViewModel::toggleShuffle,
                onCycleRepeat = playerViewModel::cycleRepeat,
                onSkipPrevious = playerViewModel::skipPrevious,
                onSkipNext = playerViewModel::skipNext,
                onScrubStart = playerViewModel::onScrubStart,
                onScrubChange = playerViewModel::onScrubChange,
                onScrubFinish = playerViewModel::onScrubFinish,
                onScrubCancel = playerViewModel::onScrubCancel,
                onToggleFavorite = playerViewModel::toggleCurrentTrackFavorite,
                onOpenQueue = { isQueueSheetOpen = true },
                snackbarHost = {
                    if (!isQueueSheetOpen) {
                        activeSnackbarHost()
                    }
                },
            )
        }
    }

    if (isQueueSheetOpen && hasActiveTrack) {
        val queueState by queueSheetViewModel.uiState.collectAsStateWithLifecycle()
        val activeNowPlaying = queueState.nowPlaying
        if (activeNowPlaying == null) {
            LaunchedEffect(Unit) {
                isQueueSheetOpen = false
            }
        } else {
            NavifieldTheme(themeMode = state.themeMode) {
                QueueBottomSheet(
                    state = queueState,
                    onDismiss = { isQueueSheetOpen = false },
                    onMoveUpcomingItem = queueSheetViewModel::moveUpcomingItem,
                    onRemoveItem = queueSheetViewModel::removeItem,
                    onSkipToUpcomingItem = queueSheetViewModel::skipToUpcomingItem,
                    snackbarHost = activeSnackbarHost,
                )
            }
        }
    }
}
