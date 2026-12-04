package com.navifield.data.repository

import com.navifield.data.auth.DefaultSubsonicAuthSigner
import com.navifield.data.local.TransactionRunner
import com.navifield.data.local.dao.AlbumSyncSnapshot
import com.navifield.data.local.dao.CatalogDao
import com.navifield.data.local.dao.CatalogQueryDao
import com.navifield.data.local.dao.OfflineSyncQueueDao
import com.navifield.data.local.dao.StarredTimestampRow
import com.navifield.data.local.entity.AlbumEntity
import com.navifield.data.local.entity.ArtistEntity
import com.navifield.data.local.entity.GenreEntity
import com.navifield.data.local.entity.PendingScrobbleEntity
import com.navifield.data.local.entity.PendingStarMutationEntity
import com.navifield.data.local.entity.ServerPlaylistEntity
import com.navifield.data.local.entity.ServerPlaylistTrackEntity
import com.navifield.data.local.entity.SyncStateEntity
import com.navifield.data.local.entity.TrackEntity
import com.navifield.data.network.HttpClientFactory
import com.navifield.data.network.NavidromeFeedbackApi
import com.navifield.domain.auth.SaltGenerator
import com.navifield.domain.model.AppResult
import com.navifield.domain.model.DomainError
import com.navifield.domain.model.NetworkTransport
import com.navifield.domain.model.ServerConfig
import com.navifield.domain.model.StarItemType
import com.navifield.domain.model.ThemeMode
import com.navifield.domain.repository.AppPreferencesRepository
import com.navifield.domain.repository.ConnectivityObserver
import com.navifield.domain.repository.DisconnectCleaner
import com.navifield.domain.repository.SecretStore
import com.navifield.testing.loadFixture
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.Instant
import kotlinx.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class DefaultFavoritesRepositoryTest {
    private val config = ServerConfig("https://music.example.com", "alex")

    @Test
    fun offlineToggleUpdatesRoomOptimisticallyCoalescesMutationsAndFailsForMissingItem() =
        runTest {
            val catalogDao = FakeCatalogDao()
            val queryDao = FakeCatalogQueryDao(catalogDao)
            val queueDao = FakeOfflineSyncQueueDao()
            val connectivity = FakeConnectivity(online = false)
            catalogDao.upsertTracks(listOf(sampleTrackEntity("tr-1", isStarred = false)))
            catalogDao.upsertAlbums(listOf(sampleAlbumEntity("al-1", isStarred = false)))

            var networkCalls = 0
            val engine =
                MockEngine {
                    networkCalls++
                    respond(loadFixture("star_ok.json"), HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
                }
            var nowMs = 1_000L
            val repo = createRepo(catalogDao, queryDao, queueDao, connectivity, engine, clock = { Instant.fromEpochMilliseconds(nowMs) })

            val missingResult = repo.toggleTrackFavorite("tr-missing")
            assertIs<AppResult.Failure>(missingResult)
            assertTrue(queueDao.getPendingStarMutationsChronological().isEmpty())

            // Offline toggle track: star -> unstar -> star converges to a single desiredStarred=true row (`BR-2.8-01`)
            assertEquals(AppResult.Success(true), repo.toggleTrackFavorite("tr-1"))
            assertEquals(setOf("tr-1"), repo.observeFavoriteTrackIds().first())
            assertEquals(listOf("tr-1"), repo.observeFavoriteTracks(20).first().map { it.id })

            nowMs += 5L
            assertEquals(AppResult.Success(false), repo.toggleTrackFavorite("tr-1"))
            assertEquals(emptySet(), repo.observeFavoriteTrackIds().first())

            // Same millisecond second tap also produces strictly monotonic timestamp
            assertEquals(AppResult.Success(true), repo.toggleTrackFavorite("tr-1"))
            assertEquals(setOf("tr-1"), repo.observeFavoriteTrackIds().first())

            // Offline toggle album
            assertEquals(AppResult.Success(true), repo.toggleAlbumFavorite("al-1"))
            assertEquals(listOf("al-1"), repo.observeFavoriteAlbums(20).first().map { it.id })

            assertEquals(0, networkCalls)
            val mutations = queueDao.getPendingStarMutationsChronological()
            assertEquals(2, mutations.size)
            val trackMutation = mutations.first { it.itemType == StarItemType.TRACK.name && it.itemId == "tr-1" }
            assertTrue(trackMutation.desiredStarred)
            val albumMutation = mutations.first { it.itemType == StarItemType.ALBUM.name && it.itemId == "al-1" }
            assertTrue(albumMutation.desiredStarred)
        }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun compareAndDeletePreservesNewerConcurrentMutationWrittenWhileNetworkCallInFlight() =
        runTest {
            val catalogDao = FakeCatalogDao()
            val queryDao = FakeCatalogQueryDao(catalogDao)
            val queueDao = FakeOfflineSyncQueueDao()
            val connectivity = FakeConnectivity(online = true)
            catalogDao.upsertTracks(listOf(sampleTrackEntity("tr-1", isStarred = false)))

            val firstCallStarted = CompletableDeferred<Unit>()
            val releaseFirstCall = CompletableDeferred<Unit>()
            var callCount = 0
            val engine =
                MockEngine { request ->
                    callCount++
                    if (callCount == 1) {
                        firstCallStarted.complete(Unit)
                        releaseFirstCall.await()
                    }
                    respond(loadFixture("star_ok.json"), HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
                }
            // Fixed clock simulates rapid double-tap within the exact same wall-clock millisecond.
            val fixedClock = { Instant.fromEpochMilliseconds(5_000L) }
            val repo = createRepo(catalogDao, queryDao, queueDao, connectivity, engine, clock = fixedClock)

            val scope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(testScheduler))
            val firstTap = scope.async { repo.toggleTrackFavorite("tr-1") }
            runCurrent()
            firstCallStarted.await()

            // User taps a second time (unstar) while first /rest/star call is still in flight; switch offline so #2 stays queued.
            connectivity.onlineFlow.value = false
            val secondTapResult = repo.toggleTrackFavorite("tr-1")
            assertEquals(AppResult.Success(false), secondTapResult)

            // Complete first network call: compare-and-delete MUST NOT erase the second tap's pending mutation (`BR-2.8-01`).
            releaseFirstCall.complete(Unit)
            assertEquals(AppResult.Success(true), firstTap.await())
            runCurrent()

            val pending = queueDao.getPendingStarMutationsChronological()
            assertEquals(1, pending.size)
            assertFalse(pending.single().desiredStarred)
            assertEquals(false, catalogDao.isTrackStarred("tr-1"))

            scope.cancel()
        }

    @Test
    fun flushPendingFavoritesSendsStarAndUnstarDropsCode70AndStopsOnTransientError() =
        runTest {
            val catalogDao = FakeCatalogDao()
            val queryDao = FakeCatalogQueryDao(catalogDao)
            val queueDao = FakeOfflineSyncQueueDao()
            queueDao.upsertStarMutation(PendingStarMutationEntity(StarItemType.TRACK.name, "tr-star", true, 1_000L))
            queueDao.upsertStarMutation(PendingStarMutationEntity(StarItemType.ALBUM.name, "al-unstar", false, 2_000L))
            queueDao.upsertStarMutation(PendingStarMutationEntity(StarItemType.TRACK.name, "tr-poison", true, 3_000L))
            queueDao.upsertStarMutation(PendingStarMutationEntity(StarItemType.TRACK.name, "tr-fail", false, 4_000L))

            val connectivity = FakeConnectivity(online = true)
            val requests = mutableListOf<String>()
            val engine =
                MockEngine { request ->
                    val endpoint = request.url.encodedPath.substringAfterLast('/')
                    val id = request.url.parameters["id"]
                    val albumId = request.url.parameters["albumId"]
                    requests += "$endpoint:${id ?: albumId}:${if (albumId != null) "albumId" else "id"}"
                    when (id ?: albumId) {
                        "tr-poison" ->
                            respond(
                                """{"subsonic-response":{"status":"failed","error":{"code":70,"message":"Data not found"}}}""",
                                HttpStatusCode.OK,
                                headersOf(HttpHeaders.ContentType, "application/json"),
                            )
                        "tr-fail" -> throw IOException("Network dropped mid-flush")
                        else ->
                            respond(
                                loadFixture("star_ok.json"),
                                HttpStatusCode.OK,
                                headersOf(HttpHeaders.ContentType, "application/json"),
                            )
                    }
                }
            val repo = createRepo(catalogDao, queryDao, queueDao, connectivity, engine)

            val result = repo.flushPendingFavorites()
            val failure = assertIs<AppResult.Failure>(result)
            assertEquals(DomainError.NetworkUnavailable, failure.error)
            assertEquals(
                listOf(
                    "star:tr-star:id",
                    "unstar:al-unstar:albumId",
                    "star:tr-poison:id",
                    "unstar:tr-fail:id",
                ),
                requests,
            )
            assertEquals(listOf("tr-fail"), queueDao.getPendingStarMutationsChronological().map { it.itemId })
        }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun disconnectCleanerCancelsInFlightFavoriteSyncAndClearsPendingMutations() =
        runTest {
            val catalogDao = FakeCatalogDao()
            val queryDao = FakeCatalogQueryDao(catalogDao)
            val queueDao = FakeOfflineSyncQueueDao()
            catalogDao.upsertTracks(listOf(sampleTrackEntity("tr-1", isStarred = false)))
            val connectivity = FakeConnectivity(online = true)
            val started = CompletableDeferred<Unit>()
            val gate = CompletableDeferred<Unit>()
            val engine =
                MockEngine {
                    started.complete(Unit)
                    gate.await()
                    respond(loadFixture("star_ok.json"), HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
                }
            val repo = createRepo(catalogDao, queryDao, queueDao, connectivity, engine)
            assertTrue(repo.priority < DisconnectCleaner.PRIORITY_STORAGE)

            val scope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(testScheduler))
            val job = scope.launch { repo.toggleTrackFavorite("tr-1") }
            runCurrent()
            started.await()

            repo.clearLocalData()
            runCurrent()
            assertTrue(job.isCompleted)
            assertTrue(queueDao.getPendingStarMutationsChronological().isEmpty())

            gate.cancel()
            scope.cancel()
        }

    @Test
    fun secretStoreExceptionsKeepOptimisticToggleQueuedAndMapFlushFailureToServerError() =
        runTest {
            val catalogDao = FakeCatalogDao()
            val queryDao = FakeCatalogQueryDao(catalogDao)
            val queueDao = FakeOfflineSyncQueueDao()
            val connectivity = FakeConnectivity(online = true)
            catalogDao.upsertTracks(listOf(sampleTrackEntity("tr-1", isStarred = false)))

            val ioSecretStore =
                object : SecretStore {
                    override suspend fun saveNavidromePassword(password: String) = Unit
                    override suspend fun getNavidromePassword(): String? = throw IOException("Keystore unavailable")
                    override suspend fun clearNavidromePassword() = Unit
                    override suspend fun saveGeminiApiKey(apiKey: String) = Unit
                    override suspend fun getGeminiApiKey(): String? = null
                    override suspend fun clearGeminiApiKey() = Unit
                    override suspend fun clearAll() = Unit
                }
            val api =
                NavidromeFeedbackApi(
                    HttpClientFactory.create(MockEngine { error("No HTTP expected") }),
                    DefaultSubsonicAuthSigner(SaltGenerator { "salt" }),
                )
            val repo =
                DefaultFavoritesRepository(
                    feedbackApi = api,
                    catalogDao = catalogDao,
                    catalogQueryDao = queryDao,
                    offlineSyncQueueDao = queueDao,
                    transactionRunner = FakeTransactionRunner(),
                    preferencesRepository = FakePrefsRepo(config),
                    secretStore = ioSecretStore,
                    connectivityObserver = connectivity,
                )

            // Empty queue short-circuits cleanly without hitting SecretStore
            assertEquals(AppResult.Success(0), repo.flushPendingFavorites())

            // Toggle succeeds optimistically even if SecretStore throws, preserving pending mutation
            assertEquals(AppResult.Success(true), repo.toggleTrackFavorite("tr-1"))
            assertEquals(1, queueDao.getPendingStarMutationsChronological().size)

            // Non-empty flush surfaces SecretStore failure as typed DomainError.ServerError
            val flushFailure = assertIs<AppResult.Failure>(repo.flushPendingFavorites())
            assertIs<DomainError.ServerError>(flushFailure.error)
        }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun rapidOnlineTogglesSerializeThroughFlushPendingFavoritesAndTrackStarredAtMsAndEpoch() =
        runTest {
            val catalogDao = FakeCatalogDao()
            val queryDao = FakeCatalogQueryDao(catalogDao)
            val queueDao = FakeOfflineSyncQueueDao()
            val connectivity = FakeConnectivity(online = true)
            catalogDao.upsertTracks(listOf(sampleTrackEntity("tr-1", isStarred = false)))

            val starStarted = CompletableDeferred<Unit>()
            val releaseStar = CompletableDeferred<Unit>()
            var starFinished = false
            val recordedRequests = mutableListOf<String>()
            val engine =
                MockEngine { request ->
                    val endpoint = request.url.encodedPath.substringAfterLast('/')
                    val id = request.url.parameters["id"]
                    recordedRequests += "$endpoint:$id"
                    if (recordedRequests.size == 1) {
                        starStarted.complete(Unit)
                        releaseStar.await()
                        starFinished = true
                    } else {
                        assertTrue(starFinished, "Second online toggle HTTP call must wait for flushMutex")
                    }
                    respond(loadFixture("star_ok.json"), HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
                }
            var nowMs = 5_000L
            val repo = createRepo(catalogDao, queryDao, queueDao, connectivity, engine, clock = { Instant.fromEpochMilliseconds(nowMs) })
            assertEquals(0L, repo.currentMutationEpoch())

            val scope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(testScheduler))
            val firstTap = scope.async { repo.toggleTrackFavorite("tr-1") }
            runCurrent()
            starStarted.await()

            assertEquals(1L, repo.currentMutationEpoch())
            assertEquals(5_000L, catalogDao.tracks.value["tr-1"]?.starredAtMs)

            // Tap 2 while online & Tap 1's /rest/star is still in flight: optimistic Room unstar commits
            // immediately, epoch increments, and /rest/unstar waits behind flushMutex.
            nowMs = 6_000L
            val secondTap = scope.async { repo.toggleTrackFavorite("tr-1") }
            runCurrent()

            assertEquals(2L, repo.currentMutationEpoch())
            assertEquals(false, catalogDao.isTrackStarred("tr-1"))
            assertEquals(null, catalogDao.tracks.value["tr-1"]?.starredAtMs)
            assertEquals(listOf("star:tr-1"), recordedRequests)

            releaseStar.complete(Unit)
            assertEquals(AppResult.Success(true), firstTap.await())
            assertEquals(AppResult.Success(false), secondTap.await())
            runCurrent()

            assertEquals(listOf("star:tr-1", "unstar:tr-1"), recordedRequests)
            assertTrue(queueDao.getPendingStarMutationsChronological().isEmpty())
            assertEquals(false, catalogDao.isTrackStarred("tr-1"))

            scope.cancel()
        }

    private fun createRepo(
        catalogDao: FakeCatalogDao,
        queryDao: FakeCatalogQueryDao,
        queueDao: FakeOfflineSyncQueueDao,
        connectivity: FakeConnectivity,
        engine: MockEngine,
        clock: () -> Instant = { Instant.fromEpochMilliseconds(10_000L) },
    ): DefaultFavoritesRepository {
        val api = NavidromeFeedbackApi(HttpClientFactory.create(engine), DefaultSubsonicAuthSigner(SaltGenerator { "salt" }))
        return DefaultFavoritesRepository(
            feedbackApi = api,
            catalogDao = catalogDao,
            catalogQueryDao = queryDao,
            offlineSyncQueueDao = queueDao,
            transactionRunner = FakeTransactionRunner(),
            preferencesRepository = FakePrefsRepo(config),
            secretStore = FakeSecretStore("secret"),
            connectivityObserver = connectivity,
            clock = clock,
        )
    }

    private class FakeTransactionRunner : TransactionRunner {
        override suspend fun <T> runImmediate(block: suspend () -> T): T = block()
    }

    private class FakePrefsRepo(config: ServerConfig?) : AppPreferencesRepository {
        private val configFlow = MutableStateFlow(config)
        override fun observeServerConfig(): Flow<ServerConfig?> = configFlow
        override suspend fun saveServerConfig(config: ServerConfig) = Unit
        override suspend fun clearServerConfig() = Unit
        override fun observeThemeMode(): Flow<ThemeMode> = flowOf(ThemeMode.DARK)
        override suspend fun setThemeMode(mode: ThemeMode) = Unit
    }

    private class FakeSecretStore(private val password: String?) : SecretStore {
        override suspend fun saveNavidromePassword(password: String) = Unit
        override suspend fun getNavidromePassword(): String? = password
        override suspend fun clearNavidromePassword() = Unit
        override suspend fun saveGeminiApiKey(apiKey: String) = Unit
        override suspend fun getGeminiApiKey(): String? = null
        override suspend fun clearGeminiApiKey() = Unit
        override suspend fun clearAll() = Unit
    }

    private class FakeConnectivity(online: Boolean) : ConnectivityObserver {
        val onlineFlow = MutableStateFlow(online)
        override fun observeIsOnline(): Flow<Boolean> = onlineFlow
        override suspend fun isCurrentlyOnline(): Boolean = onlineFlow.value
        override fun observeTransport(): Flow<NetworkTransport> = flowOf(NetworkTransport.WIFI)
        override suspend fun currentTransport(): NetworkTransport = NetworkTransport.WIFI
    }

    private class FakeOfflineSyncQueueDao : OfflineSyncQueueDao {
        private val mutations = linkedMapOf<Pair<String, String>, PendingStarMutationEntity>()
        override suspend fun insertScrobble(entity: PendingScrobbleEntity): Long = 1L
        override fun observePendingScrobbleCount(): Flow<Int> = flowOf(0)
        override suspend fun getPendingScrobblesChronological(): List<PendingScrobbleEntity> = emptyList()
        override suspend fun incrementScrobbleRetryCount(id: Long) = Unit
        override suspend fun deleteScrobbleById(id: Long) = Unit

        override suspend fun upsertStarMutation(entity: PendingStarMutationEntity) {
            mutations[entity.itemType to entity.itemId] = entity
        }

        override suspend fun getPendingStarMutationsChronological(): List<PendingStarMutationEntity> =
            mutations.values.sortedBy { it.updatedAtMs }

        override suspend fun deleteMutationIfTimestampMatches(
            itemType: String,
            itemId: String,
            expectedUpdatedAtMs: Long,
        ): Int {
            val key = itemType to itemId
            val existing = mutations[key] ?: return 0
            if (existing.updatedAtMs == expectedUpdatedAtMs) {
                mutations.remove(key)
                return 1
            }
            return 0
        }

        override suspend fun clearScrobbles() = Unit

        override suspend fun clearStarMutations() {
            mutations.clear()
        }
    }

    private class FakeCatalogDao : CatalogDao {
        val tracks = MutableStateFlow<Map<String, TrackEntity>>(emptyMap())
        val albums = MutableStateFlow<Map<String, AlbumEntity>>(emptyMap())

        override suspend fun upsertArtists(artists: List<ArtistEntity>) = Unit

        override suspend fun upsertAlbums(albums: List<AlbumEntity>) {
            this.albums.value = this.albums.value + albums.associateBy { it.id }
        }

        override suspend fun upsertTracks(tracks: List<TrackEntity>) {
            this.tracks.value = this.tracks.value + tracks.associateBy { it.id }
        }

        override suspend fun upsertGenres(genres: List<GenreEntity>) = Unit
        override suspend fun upsertPlaylists(playlists: List<ServerPlaylistEntity>) = Unit
        override suspend fun upsertPlaylistTracks(tracks: List<ServerPlaylistTrackEntity>) = Unit
        override suspend fun upsertSyncState(syncState: SyncStateEntity) = Unit
        override suspend fun selectAlbumSyncSnapshots(): List<AlbumSyncSnapshot> = emptyList()
        override suspend fun selectAllArtistIds(): List<String> = emptyList()
        override suspend fun selectAllAlbumIds(): List<String> = albums.value.keys.toList()
        override suspend fun selectAllTrackIds(): List<String> = tracks.value.keys.toList()
        override suspend fun selectTrackIdsByAlbumIds(albumIds: List<String>): List<String> = emptyList()
        override suspend fun selectTrackIdsForAlbum(albumId: String): List<String> = emptyList()
        override suspend fun selectStarredArtistIds(): List<String> = emptyList()
        override suspend fun selectStarredAlbumIds(): List<String> = albums.value.values.filter { it.isStarred }.map { it.id }
        override suspend fun selectStarredTrackIds(): List<String> = tracks.value.values.filter { it.isStarred }.map { it.id }
        override suspend fun selectStarredArtistTimestamps(): List<StarredTimestampRow> = emptyList()
        override suspend fun selectStarredAlbumTimestamps(): List<StarredTimestampRow> =
            albums.value.values.filter { it.isStarred }.map { StarredTimestampRow(it.id, it.starredAtMs) }
        override suspend fun selectStarredTrackTimestamps(): List<StarredTimestampRow> =
            tracks.value.values.filter { it.isStarred }.map { StarredTimestampRow(it.id, it.starredAtMs) }
        override suspend fun selectAllGenreNames(): List<String> = emptyList()
        override suspend fun selectAllPlaylistIds(): List<String> = emptyList()
        override suspend fun getPlaylistById(playlistId: String): ServerPlaylistEntity? = null
        override suspend fun selectPlaylistTrackIds(playlistId: String): List<String> = emptyList()
        override suspend fun deleteArtistsByIds(ids: List<String>) = Unit
        override suspend fun deleteAlbumsByIds(ids: List<String>) = Unit
        override suspend fun deleteTracksByIds(ids: List<String>) = Unit
        override suspend fun deleteGenresByNames(names: List<String>) = Unit
        override suspend fun deletePlaylistsByIds(ids: List<String>) = Unit
        override suspend fun deletePlaylistTracks(playlistId: String) = Unit
        override suspend fun clearAllArtistStars() = Unit
        override suspend fun markArtistsStarred(ids: List<String>) = Unit
        override suspend fun markArtistsStarredWithTimestamp(ids: List<String>, starredAtMs: Long) = Unit
        override suspend fun clearUnstarredArtistTimestamps() = Unit
        override suspend fun clearAllAlbumStars() = Unit
        override suspend fun markAlbumsStarred(ids: List<String>) = Unit
        override suspend fun markAlbumsStarredWithTimestamp(ids: List<String>, starredAtMs: Long) = Unit
        override suspend fun clearUnstarredAlbumTimestamps() = Unit
        override suspend fun clearAllTrackStars() = Unit
        override suspend fun markTracksStarred(ids: List<String>) = Unit
        override suspend fun markTracksStarredWithTimestamp(ids: List<String>, starredAtMs: Long) = Unit
        override suspend fun clearUnstarredTrackTimestamps() = Unit
        override suspend fun getSyncState(id: Int): SyncStateEntity? = null
        override suspend fun countArtists(): Int = 0
        override suspend fun countAlbums(): Int = albums.value.size
        override suspend fun countTracks(): Int = tracks.value.size
        override suspend fun countPlaylists(): Int = 0
        override suspend fun countGenres(): Int = 0

        override suspend fun isTrackStarred(trackId: String): Boolean? = tracks.value[trackId]?.isStarred

        override suspend fun setTrackStarred(
            trackId: String,
            isStarred: Boolean,
            starredAtMs: Long?,
        ) {
            val current = tracks.value[trackId] ?: return
            tracks.value = tracks.value + (trackId to current.copy(isStarred = isStarred, starredAtMs = starredAtMs))
        }

        override suspend fun isAlbumStarred(albumId: String): Boolean? = albums.value[albumId]?.isStarred

        override suspend fun setAlbumStarred(
            albumId: String,
            isStarred: Boolean,
            starredAtMs: Long?,
        ) {
            val current = albums.value[albumId] ?: return
            albums.value = albums.value + (albumId to current.copy(isStarred = isStarred, starredAtMs = starredAtMs))
        }

        override fun observeStarredTrackIds(): Flow<List<String>> =
            tracks.map { map -> map.values.filter { it.isStarred }.map { it.id } }
    }

    private class FakeCatalogQueryDao(
        private val catalogDao: FakeCatalogDao,
    ) : CatalogQueryDao {
        override fun observePlaylistsByRecents(): Flow<List<ServerPlaylistEntity>> = flowOf(emptyList())
        override fun observePlaylistsByAlpha(): Flow<List<ServerPlaylistEntity>> = flowOf(emptyList())
        override fun observeRecentServerPlaylists(limit: Int): Flow<List<ServerPlaylistEntity>> = flowOf(emptyList())
        override fun observeAlbumsByRecents(): Flow<List<AlbumEntity>> = flowOf(emptyList())
        override fun observeAlbumsByAlpha(): Flow<List<AlbumEntity>> = flowOf(emptyList())
        override fun observeRecentlyAddedAlbums(limit: Int): Flow<List<AlbumEntity>> = flowOf(emptyList())
        override fun observeArtistsByRecents(): Flow<List<ArtistEntity>> = flowOf(emptyList())
        override fun observeArtistsByAlpha(): Flow<List<ArtistEntity>> = flowOf(emptyList())
        override fun observeStarredAlbumsByRecents(): Flow<List<AlbumEntity>> = flowOf(emptyList())
        override fun observeStarredAlbumsByAlpha(): Flow<List<AlbumEntity>> = flowOf(emptyList())
        override fun observeStarredTracksByRecents(): Flow<List<TrackEntity>> = flowOf(emptyList())
        override fun observeStarredTracksByAlpha(): Flow<List<TrackEntity>> = flowOf(emptyList())

        override fun observeFavoriteTracks(limit: Int): Flow<List<TrackEntity>> =
            catalogDao.tracks.map { map -> map.values.filter { it.isStarred }.take(limit) }

        override fun observeFavoriteAlbums(limit: Int): Flow<List<AlbumEntity>> =
            catalogDao.albums.map { map -> map.values.filter { it.isStarred }.take(limit) }

        override fun observeGenreNames(): Flow<List<String>> = flowOf(emptyList())
        override fun searchTracks(pattern: String?, genre: String?): Flow<List<TrackEntity>> = flowOf(emptyList())
        override fun searchAlbums(pattern: String?, genre: String?): Flow<List<AlbumEntity>> = flowOf(emptyList())
        override fun searchArtists(pattern: String?, genre: String?): Flow<List<ArtistEntity>> = flowOf(emptyList())
        override fun searchPlaylists(pattern: String?, genre: String?): Flow<List<ServerPlaylistEntity>> = flowOf(emptyList())
    }

    private fun sampleTrackEntity(
        id: String,
        isStarred: Boolean,
    ): TrackEntity =
        TrackEntity(
            id = id,
            albumId = "al-1",
            artistId = "ar-1",
            title = "Track $id",
            artistName = "Artist",
            albumTitle = "Album",
            durationSec = 180,
            trackNumber = 1,
            discNumber = 1,
            genre = "Ambient",
            year = 2024,
            bitRateKbps = 320,
            suffix = "flac",
            sizeBytes = 1024L,
            coverArtId = "cov-1",
            createdAt = Instant.fromEpochMilliseconds(1000L),
            isStarred = isStarred,
        )

    private fun sampleAlbumEntity(
        id: String,
        isStarred: Boolean,
    ): AlbumEntity =
        AlbumEntity(
            id = id,
            artistId = "ar-1",
            artistName = "Artist",
            title = "Album $id",
            year = 2024,
            genre = "Ambient",
            songCount = 1,
            durationSec = 180,
            coverArtId = "cov-1",
            createdAt = Instant.fromEpochMilliseconds(1000L),
            isStarred = isStarred,
        )
}
