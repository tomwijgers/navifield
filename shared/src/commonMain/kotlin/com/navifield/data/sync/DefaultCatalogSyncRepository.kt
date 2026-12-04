package com.navifield.data.sync

import com.navifield.data.network.NavidromeCatalogApi
import com.navifield.data.network.mapper.PlaylistWithTracks
import com.navifield.domain.model.Album
import com.navifield.domain.model.AppResult
import com.navifield.domain.model.DomainError
import com.navifield.domain.model.ServerConfig
import com.navifield.domain.model.ServerPlaylist
import com.navifield.domain.model.ServerPlaylistTrack
import com.navifield.domain.model.SyncState
import com.navifield.domain.model.SyncStatus
import com.navifield.domain.model.SyncSummary
import com.navifield.domain.repository.AppPreferencesRepository
import com.navifield.domain.repository.CatalogSyncRepository
import com.navifield.domain.repository.ConnectivityObserver
import com.navifield.domain.repository.DisconnectCleaner
import com.navifield.domain.repository.SecretStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import kotlin.concurrent.Volatile

/**
 * Default [CatalogSyncRepository] implementing scan-status fast path, diffed album sync,
 * per-page transactions, and offline/mid-sync failure preservation.
 */
class DefaultCatalogSyncRepository(
    private val catalogApi: NavidromeCatalogApi,
    private val localStore: CatalogLocalStore,
    private val preferencesRepository: AppPreferencesRepository,
    private val secretStore: SecretStore,
    private val connectivityObserver: ConnectivityObserver,
    private val preSyncFavoritesHook: PreSyncFavoritesHook = NoOpPreSyncFavoritesHook(),
    private val postSyncDownloadReconciler: PostSyncDownloadReconciler = NoOpPostSyncDownloadReconciler(),
    private val nowProvider: () -> Instant = { Clock.System.now() },
    private val albumPageSize: Int = NavidromeCatalogApi.DEFAULT_ALBUM_PAGE_SIZE,
) : CatalogSyncRepository, DisconnectCleaner {
    private val syncMutex = Mutex()
    private val _syncStatus = MutableStateFlow<SyncStatus>(SyncStatus.Idle)

    @Volatile
    private var activeSyncJob: Job? = null

    @Volatile
    private var clearGeneration: Long = 0L

    override val priority: Int
        get() = DisconnectCleaner.PRIORITY_CANCEL_WORK

    override fun observeSyncStatus(): Flow<SyncStatus> =
        combine(_syncStatus, connectivityObserver.observeIsOnline()) { status, isOnline ->
            if (status is SyncStatus.Offline && isOnline) {
                _syncStatus.compareAndSet(SyncStatus.Offline, SyncStatus.Idle)
                SyncStatus.Idle
            } else {
                status
            }
        }.distinctUntilChanged()

    override suspend fun clearLocalData() {
        clearGeneration += 1L
        while (true) {
            val running = activeSyncJob
            if (running != null && running != currentCoroutineContext()[Job]) {
                running.cancelAndJoin()
            } else {
                break
            }
        }
        syncMutex.withLock {
            clearGeneration += 1L
            _syncStatus.value = SyncStatus.Idle
        }
    }

    override suspend fun syncCatalog(forceFull: Boolean): AppResult<SyncSummary> {
        val startGeneration = clearGeneration
        return syncMutex.withLock {
            if (clearGeneration != startGeneration) {
                return@withLock AppResult.Failure(DomainError.Unauthorized)
            }
            activeSyncJob = currentCoroutineContext()[Job]
            return@withLock try {
                if (!connectivityObserver.isCurrentlyOnline()) {
                    _syncStatus.value = SyncStatus.Offline
                    AppResult.Failure(DomainError.NetworkUnavailable)
                } else {
                    val config = preferencesRepository.observeServerConfig().firstOrNull()
                    val password = secretStore.getNavidromePassword()
                    if (clearGeneration != startGeneration || config == null || password.isNullOrEmpty()) {
                        if (clearGeneration == startGeneration) {
                            _syncStatus.value = SyncStatus.Error(DomainError.Unauthorized)
                        }
                        AppResult.Failure(DomainError.Unauthorized)
                    } else {
                        executeSyncLocked(config = config, password = password, forceFull = forceFull)
                    }
                }
            } catch (cancelled: CancellationException) {
                if (_syncStatus.value is SyncStatus.Syncing) {
                    _syncStatus.value = SyncStatus.Idle
                }
                throw cancelled
            } catch (_: Exception) {
                val error = DomainError.ServerError(code = -1, message = "Failed to save synced catalog locally")
                _syncStatus.value = SyncStatus.Error(error)
                AppResult.Failure(error)
            } finally {
                activeSyncJob = null
            }
        }
    }

    private suspend fun executeSyncLocked(
        config: ServerConfig,
        password: String,
        forceFull: Boolean,
    ): AppResult<SyncSummary> {
        _syncStatus.value = SyncStatus.Syncing(completedAlbums = 0, totalAlbums = null)

        preSyncFavoritesHook.flushBeforeSync()

        val existingSyncState = localStore.getSyncState()
        val scanStatus =
            when (val scanResult = catalogApi.getScanStatus(config, password)) {
                is AppResult.Success -> scanResult.value
                is AppResult.Failure -> return failWith(scanResult.error)
            }

        val scanUnchanged =
            !forceFull &&
                !scanStatus.scanning &&
                existingSyncState != null &&
                scanStatus.lastScan != null &&
                scanStatus.lastScan == existingSyncState.lastScan &&
                scanStatus.count == existingSyncState.scanCount

        if (scanUnchanged) {
            val lightweightError = refreshLightweightMetadata(config, password)
            if (lightweightError != null) return failWith(lightweightError)

            val syncedAt = nowProvider()
            localStore.saveSyncState(
                SyncState(
                    lastScan = scanStatus.lastScan,
                    scanCount = scanStatus.count,
                    lastSyncedAt = syncedAt,
                ),
            )
            val counts = localStore.readCounts()
            val summary =
                SyncSummary(
                    artistCount = counts.artistCount,
                    albumCount = counts.albumCount,
                    trackCount = counts.trackCount,
                    playlistCount = counts.playlistCount,
                    genreCount = counts.genreCount,
                    wasIncremental = true,
                    syncedAt = syncedAt,
                )
            _syncStatus.value = SyncStatus.Success(summary)
            return AppResult.Success(summary)
        }

        // Snapshot local (songCount, createdAt) BEFORE upserting incoming album summaries.
        val localAlbumSnapshots = localStore.getAlbumSnapshots()

        val artists =
            when (val artistResult = catalogApi.getArtists(config, password)) {
                is AppResult.Success -> artistResult.value
                is AppResult.Failure -> return failWith(artistResult.error)
            }
        localStore.upsertArtists(artists)

        val allServerAlbumsById = linkedMapOf<String, Album>()
        var offset = 0
        while (true) {
            val page =
                when (
                    val pageResult =
                        catalogApi.getAlbumList2(
                            config = config,
                            password = password,
                            type = "alphabeticalByName",
                            size = albumPageSize,
                            offset = offset,
                        )
                ) {
                    is AppResult.Success -> pageResult.value
                    is AppResult.Failure -> return failWith(pageResult.error)
                }
            page.forEach { album -> allServerAlbumsById[album.id] = album }
            if (page.size < albumPageSize) break
            offset += page.size
        }

        val allServerAlbums = allServerAlbumsById.values.toList()
        val albumsToFetch = mutableListOf<Album>()
        val unchangedAlbums = mutableListOf<Album>()
        allServerAlbums.forEach { incoming ->
            val snapshot = localAlbumSnapshots[incoming.id]
            val needsFetch =
                forceFull ||
                    snapshot == null ||
                    snapshot.songCount != incoming.songCount ||
                    snapshot.createdAt != incoming.createdAt ||
                    snapshot.actualTrackCount != incoming.songCount
            if (needsFetch) {
                albumsToFetch += incoming
            } else {
                unchangedAlbums += incoming
            }
        }
        // Only persist metadata-only updates for albums whose tracks are already locally complete.
        // Albums needing track detail fetch are committed atomically with their tracks in upsertAlbumWithTracks.
        if (unchangedAlbums.isNotEmpty()) {
            localStore.upsertAlbumsPage(unchangedAlbums)
        }

        _syncStatus.value = SyncStatus.Syncing(completedAlbums = 0, totalAlbums = albumsToFetch.size)

        val updatedTrackIds = linkedSetOf<String>()
        albumsToFetch.forEachIndexed { index, summaryAlbum ->
            val albumWithTracks =
                when (val detailResult = catalogApi.getAlbum(config, password, summaryAlbum.id)) {
                    is AppResult.Success -> detailResult.value
                    is AppResult.Failure -> return failWith(detailResult.error)
                }
            localStore.upsertAlbumWithTracks(albumWithTracks.album, albumWithTracks.tracks)
            albumWithTracks.tracks.forEach { updatedTrackIds += it.id }
            _syncStatus.value =
                SyncStatus.Syncing(
                    completedAlbums = index + 1,
                    totalAlbums = albumsToFetch.size,
                )
        }

        val (activeGenreNames, activePlaylistIds, metadataError) = fetchGenresAndPlaylists(config, password)
        if (metadataError != null) return failWith(metadataError)

        val activeArtistIds = artists.mapTo(linkedSetOf()) { it.id }
        val activeAlbumIds = allServerAlbums.mapTo(linkedSetOf()) { it.id }
        val unchangedAlbumIds = activeAlbumIds - albumsToFetch.mapTo(linkedSetOf()) { it.id }
        val survivingUnchangedTrackIds =
            if (unchangedAlbumIds.isEmpty()) {
                emptySet()
            } else {
                localStore.getTrackIdsForAlbumIds(unchangedAlbumIds)
            }
        val activeTrackIds = survivingUnchangedTrackIds + updatedTrackIds

        localStore.pruneMissing(
            activeArtistIds = activeArtistIds,
            activeAlbumIds = activeAlbumIds,
            activeTrackIds = activeTrackIds,
            activeGenreNames = activeGenreNames,
            activePlaylistIds = activePlaylistIds,
        )

        val starredError = fetchAndApplyStarred(config, password)
        if (starredError != null) return failWith(starredError)

        val syncedAt = nowProvider()
        val persistedLastScan =
            if (scanStatus.scanning) {
                existingSyncState?.lastScan
            } else {
                scanStatus.lastScan
            }
        localStore.saveSyncState(
            SyncState(
                lastScan = persistedLastScan,
                scanCount = scanStatus.count,
                lastSyncedAt = syncedAt,
            ),
        )

        postSyncDownloadReconciler.onTracksUpdated(updatedTrackIds)

        val counts = localStore.readCounts()
        val summary =
            SyncSummary(
                artistCount = counts.artistCount,
                albumCount = counts.albumCount,
                trackCount = counts.trackCount,
                playlistCount = counts.playlistCount,
                genreCount = counts.genreCount,
                wasIncremental = false,
                syncedAt = syncedAt,
            )
        _syncStatus.value = SyncStatus.Success(summary)
        return AppResult.Success(summary)
    }

    private suspend fun refreshLightweightMetadata(
        config: ServerConfig,
        password: String,
    ): DomainError? {
        val (activeGenreNames, activePlaylistIds, metadataError) = fetchGenresAndPlaylists(config, password)
        if (metadataError != null) return metadataError

        localStore.pruneGenresAndPlaylists(
            activeGenreNames = activeGenreNames,
            activePlaylistIds = activePlaylistIds,
        )

        return fetchAndApplyStarred(config, password)
    }

    private suspend fun fetchAndApplyStarred(
        config: ServerConfig,
        password: String,
    ): DomainError? {
        repeat(MAX_STARRED_SYNC_ATTEMPTS) {
            val epochBefore = preSyncFavoritesHook.currentMutationEpoch()
            val starred =
                when (val starredResult = catalogApi.getStarred2(config, password)) {
                    is AppResult.Success -> starredResult.value
                    is AppResult.Failure -> return starredResult.error
                }
            val merged = preSyncFavoritesHook.applyPendingOverrides(starred)
            if (preSyncFavoritesHook.currentMutationEpoch() == epochBefore) {
                localStore.applyStarred(merged)
                return null
            }
            preSyncFavoritesHook.flushBeforeSync()
        }
        return null
    }

    private suspend fun fetchGenresAndPlaylists(
        config: ServerConfig,
        password: String,
    ): Triple<Set<String>, Set<String>, DomainError?> {
        val genres =
            when (val genreResult = catalogApi.getGenres(config, password)) {
                is AppResult.Success -> genreResult.value
                is AppResult.Failure -> return Triple(emptySet(), emptySet(), genreResult.error)
            }
        localStore.upsertGenres(genres)

        val playlists =
            when (val playlistsResult = catalogApi.getPlaylists(config, password)) {
                is AppResult.Success -> playlistsResult.value
                is AppResult.Failure -> return Triple(emptySet(), emptySet(), playlistsResult.error)
            }
        val playlistPairs = mutableListOf<Pair<ServerPlaylist, List<ServerPlaylistTrack>>>()
        for (playlist in playlists) {
            val detail: PlaylistWithTracks =
                when (val detailResult = catalogApi.getPlaylist(config, password, playlist.id)) {
                    is AppResult.Success -> detailResult.value
                    is AppResult.Failure -> return Triple(emptySet(), emptySet(), detailResult.error)
                }
            playlistPairs += detail.playlist to detail.tracks
        }
        localStore.replacePlaylists(playlistPairs)

        return Triple(
            genres.mapTo(linkedSetOf()) { it.name },
            playlists.mapTo(linkedSetOf()) { it.id },
            null,
        )
    }

    private fun failWith(error: DomainError): AppResult.Failure {
        _syncStatus.value = SyncStatus.Error(error)
        return AppResult.Failure(error)
    }

    private companion object {
        const val MAX_STARRED_SYNC_ATTEMPTS = 3
    }
}
