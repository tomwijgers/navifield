package com.navifield.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.mutablePreferencesOf
import com.navifield.data.auth.DefaultSubsonicAuthSigner
import com.navifield.data.local.dao.OfflineSyncQueueDao
import com.navifield.data.local.entity.PendingScrobbleEntity
import com.navifield.data.local.entity.PendingStarMutationEntity
import com.navifield.data.network.HttpClientFactory
import com.navifield.data.network.NavidromeFeedbackApi
import com.navifield.domain.auth.SaltGenerator
import com.navifield.domain.model.AppResult
import com.navifield.domain.model.DomainError
import com.navifield.domain.model.NetworkTransport
import com.navifield.domain.model.ServerConfig
import com.navifield.domain.model.ThemeMode
import com.navifield.domain.repository.AppPreferencesRepository
import com.navifield.domain.repository.ConnectivityObserver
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
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.Instant
import kotlinx.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class DefaultScrobbleRepositoryTest {
    private val config = ServerConfig("https://music.example.com", "alex")

    @Test
    fun offlineCompletionQueuesOneRowWhileNowPlayingQueuesZero() =
        runTest {
            val dao = FakeOfflineSyncQueueDao()
            val connectivity = FakeConnectivity(online = false)
            var networkCalls = 0
            val engine =
                MockEngine {
                    networkCalls++
                    respond(loadFixture("scrobble_ok.json"), HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
                }
            val repo = createRepo(dao, connectivity, engine)

            assertTrue(repo.observeScrobblingEnabled().first())

            repo.submitNowPlaying("tr-1")
            assertEquals(0, dao.observePendingScrobbleCount().first())

            val ts = Instant.fromEpochMilliseconds(1_700_000_000_000L)
            repo.submitCompletedScrobble("tr-1", ts)
            assertEquals(1, dao.observePendingScrobbleCount().first())
            assertEquals(0, networkCalls)
        }

    @Test
    fun flushSendsChronologicallyDropsCode70PoisonRowAndStopsOnTransientError() =
        runTest {
            val dao = FakeOfflineSyncQueueDao()
            dao.insertScrobble(PendingScrobbleEntity(trackId = "tr-3", playedAtMs = 3000L))
            dao.insertScrobble(PendingScrobbleEntity(trackId = "tr-1", playedAtMs = 1000L))
            dao.insertScrobble(PendingScrobbleEntity(trackId = "tr-poison", playedAtMs = 2000L))

            val connectivity = FakeConnectivity(online = true)
            val sentIds = mutableListOf<String>()
            val engine =
                MockEngine { request ->
                    val id = request.url.parameters["id"].orEmpty()
                    sentIds += id
                    when (id) {
                        "tr-poison" ->
                            respond(
                                """{"subsonic-response":{"status":"failed","error":{"code":70,"message":"Data not found"}}}""",
                                HttpStatusCode.OK,
                                headersOf(HttpHeaders.ContentType, "application/json"),
                            )
                        "tr-3" -> throw IOException("Socket closed mid-flush")
                        else ->
                            respond(
                                loadFixture("scrobble_ok.json"),
                                HttpStatusCode.OK,
                                headersOf(HttpHeaders.ContentType, "application/json"),
                            )
                    }
                }
            val repo = createRepo(dao, connectivity, engine)

            val firstFlush = repo.flushPendingScrobbles()
            val failure = assertIs<AppResult.Failure>(firstFlush)
            assertEquals(DomainError.NetworkUnavailable, failure.error)
            // Sent chronologically: tr-1 -> tr-poison (deleted) -> tr-3 (failed, retained)
            assertEquals(listOf("tr-1", "tr-poison", "tr-3"), sentIds)
            assertEquals(listOf("tr-3"), dao.getPendingScrobblesChronological().map { it.trackId })
        }

    @Test
    fun disablingScrobblingToggleSkipsApiCallsAndRoomQueueing() =
        runTest {
            val dao = FakeOfflineSyncQueueDao()
            val connectivity = FakeConnectivity(online = true)
            var networkCalls = 0
            val engine =
                MockEngine {
                    networkCalls++
                    respond(loadFixture("scrobble_ok.json"), HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
                }
            val repo = createRepo(dao, connectivity, engine)

            repo.setScrobblingEnabled(false)
            repo.submitNowPlaying("tr-1")
            repo.submitCompletedScrobble("tr-1", Instant.fromEpochMilliseconds(5000L))

            assertEquals(0, networkCalls)
            assertEquals(0, dao.observePendingScrobbleCount().first())
        }

    @Test
    fun liveSubmitDrainsOlderPendingScrobblesFirstToPreserveChronologicalOrder() =
        runTest {
            val dao = FakeOfflineSyncQueueDao()
            dao.insertScrobble(PendingScrobbleEntity(trackId = "tr-old", playedAtMs = 1000L))
            val connectivity = FakeConnectivity(online = true)
            val sentIds = mutableListOf<String>()
            val engine =
                MockEngine { request ->
                    sentIds += request.url.parameters["id"].orEmpty()
                    respond(
                        loadFixture("scrobble_ok.json"),
                        HttpStatusCode.OK,
                        headersOf(HttpHeaders.ContentType, "application/json"),
                    )
                }
            val repo = createRepo(dao, connectivity, engine)

            repo.submitCompletedScrobble("tr-new", Instant.fromEpochMilliseconds(2000L))

            assertEquals(listOf("tr-old", "tr-new"), sentIds)
            assertEquals(0, dao.observePendingScrobbleCount().first())
        }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun disconnectCleanerCancelsInFlightSubmitWithoutGhostRowAndClearsPendingQueue() =
        runTest {
            val dao = FakeOfflineSyncQueueDao()
            dao.insertScrobble(PendingScrobbleEntity(trackId = "tr-queued", playedAtMs = 1000L))
            val connectivity = FakeConnectivity(online = true)
            val requestStarted = CompletableDeferred<Unit>()
            val requestGate = CompletableDeferred<Unit>()
            val engine =
                MockEngine {
                    requestStarted.complete(Unit)
                    requestGate.await()
                    respond(
                        loadFixture("scrobble_ok.json"),
                        HttpStatusCode.OK,
                        headersOf(HttpHeaders.ContentType, "application/json"),
                    )
                }
            val repo = createRepo(dao, connectivity, engine)

            val scope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(testScheduler))
            val submitJob =
                scope.launch {
                    repo.submitCompletedScrobble("tr-live", Instant.fromEpochMilliseconds(2000L))
                }
            val hookScope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(testScheduler))
            val hook = com.navifield.data.telemetry.ScrobbleTelemetryHook(repo, hookScope)
            val hookCallFinished =
                async {
                    hook.onPlayStarted(
                        track =
                            com.navifield.domain.model.Track(
                                id = "tr-hook",
                                albumId = "al-1",
                                artistId = "ar-1",
                                title = "Track",
                                artistName = "Artist",
                                albumTitle = "Album",
                                durationSec = 180,
                                trackNumber = 1,
                                discNumber = 1,
                                genre = null,
                                year = null,
                                bitRateKbps = null,
                                suffix = null,
                                sizeBytes = 0L,
                                coverArtId = null,
                                createdAt = null,
                                isStarred = false,
                            ),
                        timestamp = Instant.fromEpochMilliseconds(3000L),
                    )
                    true
                }

            runCurrent()
            assertTrue(hookCallFinished.await())
            assertTrue(requestStarted.isCompleted)

            repo.clearLocalData()
            runCurrent()
            assertTrue(submitJob.isCompleted)
            assertEquals(0, dao.observePendingScrobbleCount().first())

            requestGate.cancel()
            hookScope.cancel()
            scope.cancel()
        }

    @Test
    fun flushDropsBadRowAfterFiveRetriesAndContinuesToSubsequentScrobbles() =
        runTest {
            val dao = FakeOfflineSyncQueueDao()
            dao.insertScrobble(PendingScrobbleEntity(trackId = "tr-bad", playedAtMs = 1_000L))
            dao.insertScrobble(PendingScrobbleEntity(trackId = "tr-good", playedAtMs = 2_000L))
            val connectivity = FakeConnectivity(online = true)
            val sentIds = mutableListOf<String>()
            val engine =
                MockEngine { request ->
                    val id = request.url.parameters["id"].orEmpty()
                    sentIds += id
                    if (id == "tr-bad") {
                        respond(
                            """{"subsonic-response":{"status":"failed","error":{"code":10,"message":"Required parameter is missing"}}}""",
                            HttpStatusCode.OK,
                            headersOf(HttpHeaders.ContentType, "application/json"),
                        )
                    } else {
                        respond(
                            loadFixture("scrobble_ok.json"),
                            HttpStatusCode.OK,
                            headersOf(HttpHeaders.ContentType, "application/json"),
                        )
                    }
                }
            val repo = createRepo(dao, connectivity, engine)

            repeat(4) { attempt ->
                val result = repo.flushPendingScrobbles()
                assertIs<AppResult.Failure>(result)
                assertEquals(attempt + 1, dao.getPendingScrobblesChronological().first { it.trackId == "tr-bad" }.retryCount)
            }

            // 5th failure hits MAX_SCROBBLE_RETRIES = 5 -> drops tr-bad and flushes tr-good
            val finalResult = repo.flushPendingScrobbles()
            assertEquals(AppResult.Success(1), finalResult)
            assertEquals(0, dao.observePendingScrobbleCount().first())
            assertEquals(listOf("tr-bad", "tr-bad", "tr-bad", "tr-bad", "tr-bad", "tr-good"), sentIds)
        }

    @Test
    fun transientNullPasswordWhileServerConfigExistsQueuesCompletedScrobbleInRoom() =
        runTest {
            val dao = FakeOfflineSyncQueueDao()
            val connectivity = FakeConnectivity(online = true)
            var apiCalls = 0
            val engine =
                MockEngine {
                    apiCalls++
                    respond(loadFixture("scrobble_ok.json"), HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
                }
            val repo = createRepo(dao, connectivity, engine, password = null)

            repo.submitCompletedScrobble("tr-transient-auth", Instant.fromEpochMilliseconds(9_000L))

            assertEquals(0, apiCalls)
            assertEquals(listOf("tr-transient-auth"), dao.getPendingScrobblesChronological().map { it.trackId })
        }

    private fun createRepo(
        dao: FakeOfflineSyncQueueDao,
        connectivity: FakeConnectivity,
        engine: MockEngine,
        password: String? = "secret",
    ): DefaultScrobbleRepository {
        val api = NavidromeFeedbackApi(HttpClientFactory.create(engine), DefaultSubsonicAuthSigner(SaltGenerator { "salt" }))
        return DefaultScrobbleRepository(
            feedbackApi = api,
            offlineSyncQueueDao = dao,
            preferencesDataStore = FakePreferencesDataStore(),
            preferencesRepository = FakePrefsRepo(config),
            secretStore = FakeSecretStore(password),
            connectivityObserver = connectivity,
        )
    }

    private class FakePreferencesDataStore : DataStore<Preferences> {
        private val mutex = Mutex()
        private val flow = MutableStateFlow<Preferences>(mutablePreferencesOf())
        override val data: Flow<Preferences> = flow

        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
            mutex.withLock {
                val updated = transform(flow.value)
                flow.value = updated
                updated
            }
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
        private var nextId = 1L
        private val scrobbles = mutableListOf<PendingScrobbleEntity>()
        private val countFlow = MutableStateFlow(0)

        override suspend fun insertScrobble(entity: PendingScrobbleEntity): Long {
            val id = nextId++
            scrobbles += entity.copy(id = id)
            countFlow.value = scrobbles.size
            return id
        }

        override fun observePendingScrobbleCount(): Flow<Int> = countFlow

        override suspend fun getPendingScrobblesChronological(): List<PendingScrobbleEntity> =
            scrobbles.sortedWith(compareBy<PendingScrobbleEntity> { it.playedAtMs }.thenBy { it.id })

        override suspend fun deleteScrobbleById(id: Long) {
            scrobbles.removeAll { it.id == id }
            countFlow.value = scrobbles.size
        }

        override suspend fun incrementScrobbleRetryCount(id: Long) {
            val idx = scrobbles.indexOfFirst { it.id == id }
            if (idx >= 0) {
                scrobbles[idx] = scrobbles[idx].copy(retryCount = scrobbles[idx].retryCount + 1)
            }
        }

        override suspend fun upsertStarMutation(entity: PendingStarMutationEntity) = Unit
        override suspend fun getPendingStarMutationsChronological(): List<PendingStarMutationEntity> = emptyList()
        override suspend fun deleteMutationIfTimestampMatches(itemType: String, itemId: String, expectedUpdatedAtMs: Long): Int = 0
        override suspend fun clearScrobbles() {
            scrobbles.clear()
            countFlow.value = 0
        }
        override suspend fun clearStarMutations() = Unit
    }
}
