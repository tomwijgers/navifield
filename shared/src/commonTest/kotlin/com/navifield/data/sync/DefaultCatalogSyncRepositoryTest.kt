package com.navifield.data.sync

import app.cash.turbine.test
import com.navifield.data.auth.DefaultSubsonicAuthSigner
import com.navifield.data.local.dao.AlbumSyncSnapshot
import com.navifield.data.network.HttpClientFactory
import com.navifield.data.network.NavidromeCatalogApi
import com.navifield.data.network.mapper.StarredIds
import com.navifield.domain.auth.SaltGenerator
import com.navifield.domain.model.Album
import com.navifield.domain.model.AppResult
import com.navifield.domain.model.Artist
import com.navifield.domain.model.DomainError
import com.navifield.domain.model.Genre
import com.navifield.domain.model.NetworkTransport
import com.navifield.domain.model.ServerConfig
import com.navifield.domain.model.ServerPlaylist
import com.navifield.domain.model.ServerPlaylistTrack
import com.navifield.domain.model.SyncState
import com.navifield.domain.model.SyncStatus
import com.navifield.domain.model.ThemeMode
import com.navifield.domain.model.Track
import com.navifield.domain.repository.AppPreferencesRepository
import com.navifield.domain.repository.ConnectivityObserver
import com.navifield.domain.repository.SecretStore
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.Instant
import kotlinx.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class DefaultCatalogSyncRepositoryTest {
    private val fixedSigner = DefaultSubsonicAuthSigner(SaltGenerator { "salt0001" })
    private val fixedNow = Instant.parse("2026-02-01T12:00:00Z")
    private val serverConfig = ServerConfig(baseUrl = "https://music.example.com", username = "alex")

    @Test
    fun fullSyncPaginatesAlbumList2CommitsEntitiesRunsHooksAndReportsSuccess() =
        runTest {
            val localStore = InMemoryCatalogLocalStore()
            val calls = mutableListOf<String>()
            var hookFlushed = 0
            val reconciledTracks = mutableSetOf<String>()

            val engine =
                MockEngine { request ->
                    val path = request.url.encodedPath
                    val offset = request.url.parameters["offset"]?.toIntOrNull() ?: 0
                    val id = request.url.parameters["id"]
                    calls += "$path?offset=$offset&id=${id.orEmpty()}"
                    when (path) {
                        "/rest/getScanStatus" ->
                            jsonOk(scanStatusJson(scanning = false, count = 30, lastScan = "2026-02-01T10:00:00Z"))
                        "/rest/getArtists" ->
                            jsonOk(artistsJson(listOf("ar-1" to "Boards of Canada", "ar-2" to "Floating Points")))
                        "/rest/getAlbumList2" ->
                            when (offset) {
                                0 -> jsonOk(albumListJson(listOf(sampleAlbumJson("al-1", 1, "2025-10-01T00:00:00Z"), sampleAlbumJson("al-2", 1, "2025-10-02T00:00:00Z"))))
                                2 -> jsonOk(albumListJson(listOf(sampleAlbumJson("al-3", 1, "2025-10-03T00:00:00Z"))))
                                else -> jsonOk(albumListJson(emptyList()))
                            }
                        "/rest/getAlbum" ->
                            when (id) {
                                "al-1" -> jsonOk(albumDetailJson("al-1", "ar-1", listOf("tr-1")))
                                "al-2" -> jsonOk(albumDetailJson("al-2", "ar-2", listOf("tr-2")))
                                "al-3" -> jsonOk(albumDetailJson("al-3", "ar-1", listOf("tr-3")))
                                else -> error("Unexpected album id $id")
                            }
                        "/rest/getGenres" -> jsonOk(genresJson("Electronic", 3, 3))
                        "/rest/getPlaylists" -> jsonOk(playlistsJson("pl-1", "Mix"))
                        "/rest/getPlaylist" -> jsonOk(playlistDetailJson("pl-1", listOf("tr-1", "tr-3")))
                        "/rest/getStarred2" -> jsonOk(starredJson(listOf("ar-1"), listOf("al-2"), listOf("tr-3")))
                        else -> error("Unexpected endpoint $path")
                    }
                }

            val repo =
                DefaultCatalogSyncRepository(
                    catalogApi = NavidromeCatalogApi(HttpClientFactory.create(engine), fixedSigner),
                    localStore = localStore,
                    preferencesRepository = FakePrefsRepository(serverConfig),
                    secretStore = FakeSecretStore("pw"),
                    connectivityObserver = FakeConnectivityObserver(online = true),
                    preSyncFavoritesHook =
                        object : PreSyncFavoritesHook {
                            override suspend fun flushBeforeSync() {
                                hookFlushed++
                            }
                        },
                    postSyncDownloadReconciler = PostSyncDownloadReconciler { reconciledTracks += it },
                    nowProvider = { fixedNow },
                    albumPageSize = 2,
                )

            repo.observeSyncStatus().test {
                assertEquals(SyncStatus.Idle, awaitItem())
                val result = repo.syncCatalog()
                val ok = assertIs<AppResult.Success<*>>(result).value as com.navifield.domain.model.SyncSummary
                assertFalse(ok.wasIncremental)
                assertEquals(2, ok.artistCount)
                assertEquals(3, ok.albumCount)
                assertEquals(3, ok.trackCount)
                assertEquals(1, ok.playlistCount)
                assertEquals(1, ok.genreCount)

                val statuses = mutableListOf<SyncStatus>()
                while (true) {
                    val next = awaitItem()
                    statuses += next
                    if (next is SyncStatus.Success) break
                }
                assertTrue(statuses.any { it is SyncStatus.Syncing })
                assertEquals(SyncStatus.Success(ok), statuses.last())
                cancelAndIgnoreRemainingEvents()
            }

            assertEquals(1, hookFlushed)
            assertEquals(setOf("tr-1", "tr-2", "tr-3"), reconciledTracks)
            assertTrue(localStore.artists["ar-1"]?.isStarred == true)
            assertTrue(localStore.albums["al-2"]?.isStarred == true)
            assertTrue(localStore.tracks["tr-3"]?.isStarred == true)
            assertEquals("2026-02-01T10:00:00Z", localStore.syncState?.lastScan)
            assertEquals(30, localStore.syncState?.scanCount)
            assertEquals(listOf("tr-1", "tr-3"), localStore.playlistTracks["pl-1"]?.map { it.trackId })
            assertTrue(calls.any { it.startsWith("/rest/getAlbumList2?offset=2") })
        }

    @Test
    fun incrementalSyncSkipsAlbumFetchesWhenScanStatusMatches() =
        runTest {
            val localStore =
                InMemoryCatalogLocalStore().apply {
                    syncState =
                        SyncState(
                            lastScan = "2026-02-01T10:00:00Z",
                            scanCount = 30,
                            lastSyncedAt = Instant.parse("2026-02-01T10:05:00Z"),
                        )
                    artists["ar-1"] = Artist("ar-1", "Boards of Canada", 1, null, false)
                    albums["al-1"] = Album("al-1", "ar-1", "Boards of Canada", "Geogaddi", 2002, "Electronic", 1, 300, null, null, false)
                    tracks["tr-1"] = Track("tr-1", "al-1", "ar-1", "Music Is Math", "Boards of Canada", "Geogaddi", 300, 1, 1, "Electronic", 2002, null, "flac", 10L, null, null, false)
                }
            val paths = mutableListOf<String>()
            val engine =
                MockEngine { request ->
                    paths += request.url.encodedPath
                    when (request.url.encodedPath) {
                        "/rest/getScanStatus" -> jsonOk(scanStatusJson(scanning = false, count = 30, lastScan = "2026-02-01T10:00:00Z"))
                        "/rest/getGenres" -> jsonOk(genresJson("Ambient", 1, 1))
                        "/rest/getPlaylists" -> jsonOk(playlistsJson("pl-1", "Focus"))
                        "/rest/getPlaylist" -> jsonOk(playlistDetailJson("pl-1", listOf("tr-1")))
                        "/rest/getStarred2" -> jsonOk(starredJson(emptyList(), listOf("al-1"), listOf("tr-1")))
                        else -> error("Should not call ${request.url.encodedPath} on unchanged scan")
                    }
                }
            val repo = createRepo(engine, localStore)

            val result = repo.syncCatalog(forceFull = false)
            val summary = assertIs<AppResult.Success<*>>(result).value as com.navifield.domain.model.SyncSummary
            assertTrue(summary.wasIncremental)
            assertFalse(paths.contains("/rest/getArtists"))
            assertFalse(paths.contains("/rest/getAlbumList2"))
            assertFalse(paths.contains("/rest/getAlbum"))
            assertTrue(localStore.albums["al-1"]?.isStarred == true)
            assertTrue(localStore.tracks["tr-1"]?.isStarred == true)
        }

    @Test
    fun incrementalDiffSnapshotsLocalAlbumsBeforeUpsertSkipsUnchangedAndPrunesDeleted() =
        runTest {
            val unchangedCreated = Instant.parse("2025-10-01T00:00:00Z")
            val localStore =
                InMemoryCatalogLocalStore().apply {
                    syncState = SyncState(lastScan = "old-scan", scanCount = 2, lastSyncedAt = fixedNow)
                    artists["ar-1"] = Artist("ar-1", "Artist 1", 2, null, false)
                    artists["ar-deleted"] = Artist("ar-deleted", "Removed", 1, null, false)
                    albums["al-unchanged"] = Album("al-unchanged", "ar-1", "Artist 1", "Same", 2020, null, 2, 200, null, unchangedCreated, false)
                    albums["al-modified"] = Album("al-modified", "ar-1", "Artist 1", "Changed", 2021, null, 1, 100, null, unchangedCreated, false)
                    albums["al-deleted"] = Album("al-deleted", "ar-deleted", "Removed", "Gone", 2019, null, 1, 100, null, unchangedCreated, false)
                    tracks["tr-keep"] = Track("tr-keep", "al-unchanged", "ar-1", "Keep", "Artist 1", "Same", 100, 1, 1, null, 2020, null, null, 0L, null, unchangedCreated, false)
                    tracks["tr-keep-2"] = Track("tr-keep-2", "al-unchanged", "ar-1", "Keep 2", "Artist 1", "Same", 100, 2, 1, null, 2020, null, null, 0L, null, unchangedCreated, false)
                    tracks["tr-gone"] = Track("tr-gone", "al-deleted", "ar-deleted", "Gone", "Removed", "Gone", 100, 1, 1, null, 2019, null, null, 0L, null, unchangedCreated, false)
                }

            val fetchedAlbumIds = mutableListOf<String>()
            val engine =
                MockEngine { request ->
                    when (request.url.encodedPath) {
                        "/rest/getScanStatus" -> jsonOk(scanStatusJson(scanning = false, count = 4, lastScan = "new-scan"))
                        "/rest/getArtists" -> jsonOk(artistsJson(listOf("ar-1" to "Artist 1")))
                        "/rest/getAlbumList2" ->
                            jsonOk(
                                albumListJson(
                                    listOf(
                                        sampleAlbumJson("al-unchanged", 2, "2025-10-01T00:00:00Z"),
                                        sampleAlbumJson("al-modified", 2, "2025-10-01T00:00:00Z"),
                                        sampleAlbumJson("al-new", 1, "2026-01-01T00:00:00Z"),
                                    ),
                                ),
                            )
                        "/rest/getAlbum" -> {
                            val id = request.url.parameters["id"]!!
                            fetchedAlbumIds += id
                            when (id) {
                                "al-modified" -> jsonOk(albumDetailJson("al-modified", "ar-1", listOf("tr-mod-1", "tr-mod-2")))
                                "al-new" -> jsonOk(albumDetailJson("al-new", "ar-1", listOf("tr-new-1")))
                                else -> error("Unexpected getAlbum id=$id")
                            }
                        }
                        "/rest/getGenres" -> jsonOk(genresJson("Electronic", 3, 3))
                        "/rest/getPlaylists" -> jsonOk("""{"subsonic-response":{"status":"ok","playlists":{"playlist":[]}}}""")
                        "/rest/getStarred2" -> jsonOk(starredJson(emptyList(), emptyList(), emptyList()))
                        else -> error("Unexpected ${request.url.encodedPath}")
                    }
                }

            val repo = createRepo(engine, localStore)
            val result = repo.syncCatalog(forceFull = false)
            assertIs<AppResult.Success<*>>(result)
            assertEquals(listOf("al-modified", "al-new"), fetchedAlbumIds)
            assertFalse(localStore.artists.containsKey("ar-deleted"))
            assertFalse(localStore.albums.containsKey("al-deleted"))
            assertFalse(localStore.tracks.containsKey("tr-gone"))
            assertTrue(localStore.tracks.containsKey("tr-keep"))
            assertTrue(localStore.tracks.containsKey("tr-new-1"))
        }

    @Test
    fun scanningInProgressPreservesPreviousLastScanWhileRunningDiff() =
        runTest {
            val localStore =
                InMemoryCatalogLocalStore().apply {
                    syncState = SyncState(lastScan = "previous-completed-scan", scanCount = 1, lastSyncedAt = fixedNow)
                }
            val engine =
                MockEngine { request ->
                    when (request.url.encodedPath) {
                        "/rest/getScanStatus" -> jsonOk(scanStatusJson(scanning = true, count = 2, lastScan = "partial-scan"))
                        "/rest/getArtists" -> jsonOk(artistsJson(listOf("ar-1" to "Artist 1")))
                        "/rest/getAlbumList2" -> jsonOk(albumListJson(listOf(sampleAlbumJson("al-1", 1, "2025-10-01T00:00:00Z"))))
                        "/rest/getAlbum" -> jsonOk(albumDetailJson("al-1", "ar-1", listOf("tr-1")))
                        "/rest/getGenres" -> jsonOk(genresJson("Electronic", 1, 1))
                        "/rest/getPlaylists" -> jsonOk("""{"subsonic-response":{"status":"ok","playlists":{"playlist":[]}}}""")
                        "/rest/getStarred2" -> jsonOk(starredJson(emptyList(), emptyList(), emptyList()))
                        else -> error("Unexpected ${request.url.encodedPath}")
                    }
                }
            val repo = createRepo(engine, localStore)
            assertIs<AppResult.Success<*>>(repo.syncCatalog())
            assertEquals("previous-completed-scan", localStore.syncState?.lastScan)
        }

    @Test
    fun offlineSyncShortCircuitsWithoutModifyingLocalCatalog() =
        runTest {
            val localStore =
                InMemoryCatalogLocalStore().apply {
                    albums["al-existing"] = Album("al-existing", "ar-1", "A", "Album", null, null, 1, 10, null, null, false)
                }
            var httpCalls = 0
            val engine =
                MockEngine {
                    httpCalls++
                    error("Should not hit network while offline")
                }
            val repo = createRepo(engine, localStore, online = false)

            val result = repo.syncCatalog()
            val fail = assertIs<AppResult.Failure>(result)
            assertEquals(DomainError.NetworkUnavailable, fail.error)
            assertEquals(SyncStatus.Offline, repo.observeSyncStatus().first())
            assertEquals(0, httpCalls)
            assertTrue(localStore.albums.containsKey("al-existing"))
        }

    @Test
    fun midSyncNetworkFailurePreservesCommittedPagesAndDoesNotWipeCatalog() =
        runTest {
            val localStore =
                InMemoryCatalogLocalStore().apply {
                    albums["al-prior"] = Album("al-prior", "ar-prior", "Prior", "Old Album", null, null, 1, 10, null, null, false)
                    tracks["tr-prior"] = Track("tr-prior", "al-prior", "ar-prior", "Old Track", "Prior", "Old Album", 10, 1, 1, null, null, null, null, 0L, null, null, false)
                }
            val engine =
                MockEngine { request ->
                    when (request.url.encodedPath) {
                        "/rest/getScanStatus" -> jsonOk(scanStatusJson(scanning = false, count = 2, lastScan = "s2"))
                        "/rest/getArtists" -> jsonOk(artistsJson(listOf("ar-1" to "Artist 1")))
                        "/rest/getAlbumList2" ->
                            jsonOk(
                                albumListJson(
                                    listOf(
                                        sampleAlbumJson("al-1", 1, "2025-10-01T00:00:00Z"),
                                        sampleAlbumJson("al-2", 1, "2025-10-02T00:00:00Z"),
                                    ),
                                ),
                            )
                        "/rest/getAlbum" ->
                            when (request.url.parameters["id"]) {
                                "al-1" -> jsonOk(albumDetailJson("al-1", "ar-1", listOf("tr-1")))
                                else -> throw IOException("Connection reset mid-sync")
                            }
                        else -> error("Unexpected ${request.url.encodedPath}")
                    }
                }
            val repo = createRepo(engine, localStore)

            val result = repo.syncCatalog()
            val fail = assertIs<AppResult.Failure>(result)
            assertEquals(DomainError.NetworkUnavailable, fail.error)
            assertEquals(SyncStatus.Error(DomainError.NetworkUnavailable), repo.observeSyncStatus().first())
            assertTrue(localStore.albums.containsKey("al-1"))
            assertTrue(localStore.tracks.containsKey("tr-1"))
            assertTrue(localStore.albums.containsKey("al-prior"))
            assertTrue(localStore.tracks.containsKey("tr-prior"))

            repo.clearLocalData()
            assertEquals(SyncStatus.Idle, repo.observeSyncStatus().first())
        }

    @Test
    fun midSyncFailureDoesNotPreventNextIncrementalSyncFromFetchingRemainingAlbumTracks() =
        runTest {
            val localStore = InMemoryCatalogLocalStore()
            var failSecondAlbum = true
            val engine =
                MockEngine { request ->
                    when (request.url.encodedPath) {
                        "/rest/getScanStatus" -> jsonOk(scanStatusJson(scanning = false, count = 2, lastScan = "s2"))
                        "/rest/getArtists" -> jsonOk(artistsJson(listOf("ar-1" to "Artist 1")))
                        "/rest/getAlbumList2" ->
                            jsonOk(
                                albumListJson(
                                    listOf(
                                        sampleAlbumJson("al-1", 1, "2025-10-01T00:00:00Z"),
                                        sampleAlbumJson("al-2", 1, "2025-10-02T00:00:00Z"),
                                    ),
                                ),
                            )
                        "/rest/getAlbum" ->
                            when (request.url.parameters["id"]) {
                                "al-1" -> jsonOk(albumDetailJson("al-1", "ar-1", listOf("tr-1")))
                                "al-2" ->
                                    if (failSecondAlbum) {
                                        throw IOException("Connection reset mid-sync")
                                    } else {
                                        jsonOk(albumDetailJson("al-2", "ar-1", listOf("tr-2")))
                                    }
                                else -> error("Unexpected ${request.url.encodedPath}")
                            }
                        "/rest/getGenres" -> jsonOk(genresJson("Electronic", 2, 2))
                        "/rest/getPlaylists" -> jsonOk("""{"subsonic-response":{"status":"ok","playlists":{"playlist":[]}}}""")
                        "/rest/getStarred2" -> jsonOk(starredJson(emptyList(), emptyList(), emptyList()))
                        else -> error("Unexpected ${request.url.encodedPath}")
                    }
                }
            val repo = createRepo(engine, localStore)

            val firstResult = repo.syncCatalog(forceFull = false)
            assertIs<AppResult.Failure>(firstResult)
            assertTrue(localStore.tracks.containsKey("tr-1"))
            assertFalse(localStore.tracks.containsKey("tr-2"))

            failSecondAlbum = false
            val secondResult = repo.syncCatalog(forceFull = false)
            assertIs<AppResult.Success<*>>(secondResult)
            assertTrue(localStore.albums.containsKey("al-2"))
            assertTrue(localStore.tracks.containsKey("tr-2"))
        }

    @Test
    fun cancellingInFlightSyncResetsStatusToIdleAndClearLocalDataCancelsActiveSync() =
        runTest {
            val localStore = InMemoryCatalogLocalStore()
            val albumFetchEntered = CompletableDeferred<Unit>()
            val releaseAlbumFetch = CompletableDeferred<Unit>()
            val engine =
                MockEngine { request ->
                    when (request.url.encodedPath) {
                        "/rest/getScanStatus" -> jsonOk(scanStatusJson(scanning = false, count = 1, lastScan = "s1"))
                        "/rest/getArtists" -> jsonOk(artistsJson(listOf("ar-1" to "Artist 1")))
                        "/rest/getAlbumList2" -> jsonOk(albumListJson(listOf(sampleAlbumJson("al-1", 1, "2025-10-01T00:00:00Z"))))
                        "/rest/getAlbum" -> {
                            albumFetchEntered.complete(Unit)
                            releaseAlbumFetch.await()
                            jsonOk(albumDetailJson("al-1", "ar-1", listOf("tr-1")))
                        }
                        else -> error("Unexpected ${request.url.encodedPath}")
                    }
                }
            val repo = createRepo(engine, localStore)

            val syncJob = launch { repo.syncCatalog(forceFull = false) }
            albumFetchEntered.await()
            assertIs<SyncStatus.Syncing>(repo.observeSyncStatus().first())

            syncJob.cancelAndJoin()
            assertEquals(SyncStatus.Idle, repo.observeSyncStatus().first())

            // Second sync blocked mid-flight, cancelled cleanly by clearLocalData() without resurrecting rows
            val secondEntered = CompletableDeferred<Unit>()
            val secondRelease = CompletableDeferred<Unit>()
            val engine2 =
                MockEngine { request ->
                    when (request.url.encodedPath) {
                        "/rest/getScanStatus" -> jsonOk(scanStatusJson(scanning = false, count = 1, lastScan = "s2"))
                        "/rest/getArtists" -> jsonOk(artistsJson(listOf("ar-1" to "Artist 1")))
                        "/rest/getAlbumList2" -> jsonOk(albumListJson(listOf(sampleAlbumJson("al-1", 1, "2025-10-01T00:00:00Z"))))
                        "/rest/getAlbum" -> {
                            secondEntered.complete(Unit)
                            secondRelease.await()
                            jsonOk(albumDetailJson("al-1", "ar-1", listOf("tr-1")))
                        }
                        else -> error("Unexpected ${request.url.encodedPath}")
                    }
                }
            val repo2 = createRepo(engine2, localStore)
            val syncJob2 = launch { repo2.syncCatalog(forceFull = false) }
            secondEntered.await()

            repo2.clearLocalData()
            syncJob2.join()
            assertTrue(syncJob2.isCancelled)
            assertEquals(SyncStatus.Idle, repo2.observeSyncStatus().first())
        }

    @Test
    fun offlineSyncStatusClearsAutomaticallyWhenConnectivityReturns() =
        runTest {
            val localStore = InMemoryCatalogLocalStore()
            val connectivity = FakeConnectivityObserver(online = false)
            val engine = MockEngine { error("Should not call network") }
            val repo =
                DefaultCatalogSyncRepository(
                    catalogApi = NavidromeCatalogApi(HttpClientFactory.create(engine), fixedSigner),
                    localStore = localStore,
                    preferencesRepository = FakePrefsRepository(serverConfig),
                    secretStore = FakeSecretStore("pw"),
                    connectivityObserver = connectivity,
                    nowProvider = { fixedNow },
                    albumPageSize = 500,
                )

            assertIs<AppResult.Failure>(repo.syncCatalog())
            assertEquals(SyncStatus.Offline, repo.observeSyncStatus().first())

            connectivity.onlineFlow.value = true
            assertEquals(SyncStatus.Idle, repo.observeSyncStatus().first())

            // Going offline again without attempting another sync MUST stay Idle (not resurrect stale Offline)
            connectivity.onlineFlow.value = false
            assertEquals(SyncStatus.Idle, repo.observeSyncStatus().first())
        }

    @Test
    fun albumShrinkingToZeroTracksIsRefetchedAndDataStoreIoErrorMapsToServerError() =
        runTest {
            val localStore = InMemoryCatalogLocalStore()
            // Pre-seed album that shrunk to 0 tracks on server while still having an orphaned local track
            localStore.upsertAlbumWithTracks(
                Album("al-empty", "ar-1", "Artist 1", "Emptied", 2025, null, 1, 100, null, Instant.parse("2025-10-01T00:00:00Z"), false),
                listOf(Track("tr-orphan", "al-empty", "ar-1", "Orphan", "Artist 1", "Emptied", 100, 1, 1, null, null, null, null, 10L, null, null, false)),
            )

            val engine =
                MockEngine { request ->
                    when (request.url.encodedPath) {
                        "/rest/getScanStatus" -> jsonOk(scanStatusJson(scanning = false, count = 0, lastScan = "s2"))
                        "/rest/getArtists" -> jsonOk(artistsJson(listOf("ar-1" to "Artist 1")))
                        "/rest/getAlbumList2" -> jsonOk(albumListJson(listOf(sampleAlbumJson("al-empty", 0, "2025-10-01T00:00:00Z"))))
                        "/rest/getAlbum" -> jsonOk(albumDetailJson("al-empty", "ar-1", emptyList()))
                        "/rest/getGenres" -> jsonOk(genresJson("Ambient", 0, 1))
                        "/rest/getPlaylists" -> jsonOk("""{"subsonic-response":{"status":"ok","playlists":{"playlist":[]}}}""")
                        "/rest/getStarred2" -> jsonOk(starredJson(emptyList(), emptyList(), emptyList()))
                        else -> error("Unexpected ${request.url.encodedPath}")
                    }
                }
            val repo = createRepo(engine, localStore)
            assertIs<AppResult.Success<*>>(repo.syncCatalog())
            assertFalse("tr-orphan" in localStore.tracks)

            // DataStore/SecretStore IOException during syncCatalog() must map to ServerError rather than throwing uncaught
            val ioFailingSecretStore =
                object : SecretStore {
                    override suspend fun getNavidromePassword(): String? = throw IOException("DataStore read failed")
                    override suspend fun saveNavidromePassword(password: String) = Unit
                    override suspend fun clearNavidromePassword() = Unit
                    override suspend fun getGeminiApiKey(): String? = null
                    override suspend fun saveGeminiApiKey(apiKey: String) = Unit
                    override suspend fun clearGeminiApiKey() = Unit
                    override suspend fun clearAll() = Unit
                }
            val failingRepo =
                DefaultCatalogSyncRepository(
                    catalogApi = NavidromeCatalogApi(HttpClientFactory.create(engine), fixedSigner),
                    localStore = localStore,
                    preferencesRepository = FakePrefsRepository(serverConfig),
                    secretStore = ioFailingSecretStore,
                    connectivityObserver = FakeConnectivityObserver(true),
                    nowProvider = { fixedNow },
                    albumPageSize = 500,
                )
            val ioFailure = assertIs<AppResult.Failure>(failingRepo.syncCatalog())
            assertIs<DomainError.ServerError>(ioFailure.error)
        }

    @Test
    fun clearLocalDataCancelsSyncSuspendedInSecretReadAndSupersedesQueuedSync() =
        runTest {
            val enteredSecretRead = CompletableDeferred<Unit>()
            val releaseSecretRead = CompletableDeferred<Unit>()
            var networkCalls = 0
            val engine =
                MockEngine {
                    networkCalls++
                    jsonOk(scanStatusJson(scanning = false, count = 0, lastScan = "s1"))
                }
            val blockingSecretStore =
                object : SecretStore {
                    override suspend fun getNavidromePassword(): String? {
                        enteredSecretRead.complete(Unit)
                        releaseSecretRead.await()
                        return "pw"
                    }
                    override suspend fun saveNavidromePassword(password: String) = Unit
                    override suspend fun clearNavidromePassword() = Unit
                    override suspend fun getGeminiApiKey(): String? = null
                    override suspend fun saveGeminiApiKey(apiKey: String) = Unit
                    override suspend fun clearGeminiApiKey() = Unit
                    override suspend fun clearAll() = Unit
                }
            val repo =
                DefaultCatalogSyncRepository(
                    catalogApi = NavidromeCatalogApi(HttpClientFactory.create(engine), fixedSigner),
                    localStore = InMemoryCatalogLocalStore(),
                    preferencesRepository = FakePrefsRepository(serverConfig),
                    secretStore = blockingSecretStore,
                    connectivityObserver = FakeConnectivityObserver(true),
                    nowProvider = { fixedNow },
                    albumPageSize = 500,
                )

            val firstSync = launch { repo.syncCatalog() }
            enteredSecretRead.await()
            val queuedSync = launch { repo.syncCatalog() }
            testScheduler.runCurrent()

            repo.clearLocalData()
            firstSync.join()
            queuedSync.join()

            assertTrue(firstSync.isCancelled)
            assertEquals(0, networkCalls)
            assertEquals(SyncStatus.Idle, repo.observeSyncStatus().first())
        }

    @Test
    fun localStoreExceptionMapsToServerErrorInsteadOfNetworkUnavailable() =
        runTest {
            val failingStore =
                object : InMemoryCatalogLocalStore() {
                    override suspend fun upsertArtists(artists: List<Artist>) {
                        throw IllegalStateException("SQLite disk full")
                    }
                }
            val engine =
                MockEngine { request ->
                    when (request.url.encodedPath) {
                        "/rest/getScanStatus" -> jsonOk(scanStatusJson(scanning = false, count = 1, lastScan = "s1"))
                        "/rest/getArtists" -> jsonOk(artistsJson(listOf("ar-1" to "Artist 1")))
                        else -> error("Unexpected ${request.url.encodedPath}")
                    }
                }
            val repo =
                DefaultCatalogSyncRepository(
                    catalogApi = NavidromeCatalogApi(HttpClientFactory.create(engine), fixedSigner),
                    localStore = failingStore,
                    preferencesRepository = FakePrefsRepository(serverConfig),
                    secretStore = FakeSecretStore("pw"),
                    connectivityObserver = FakeConnectivityObserver(true),
                    nowProvider = { fixedNow },
                    albumPageSize = 500,
                )

            val result = repo.syncCatalog()
            val failure = assertIs<AppResult.Failure>(result)
            assertIs<DomainError.ServerError>(failure.error)
        }

    @Test
    fun pendingFavoriteOverridesSurviveFullAndLightweightSync() =
        runTest {
            val localStore = InMemoryCatalogLocalStore()
            var flushCalls = 0
            var overrideCalls = 0
            val hook =
                object : PreSyncFavoritesHook {
                    override suspend fun flushBeforeSync() {
                        flushCalls++
                    }

                    override suspend fun applyPendingOverrides(
                        serverStarred: com.navifield.data.network.mapper.StarredIds,
                    ): com.navifield.data.network.mapper.StarredIds {
                        overrideCalls++
                        return serverStarred.copy(
                            albumIds = (serverStarred.albumIds - "al-2") + "al-1",
                            trackIds = (serverStarred.trackIds - "tr-2") + "tr-1",
                        )
                    }
                }
            val engine =
                MockEngine { request ->
                    when (request.url.encodedPath) {
                        "/rest/getScanStatus" -> jsonOk(scanStatusJson(scanning = false, count = 2, lastScan = "2026-02-01T00:00:00Z"))
                        "/rest/getArtists" -> jsonOk(artistsJson(listOf("ar-1" to "Artist 1")))
                        "/rest/getAlbumList2" ->
                            jsonOk(
                                albumListJson(
                                    listOf(
                                        sampleAlbumJson("al-1", 1, "2025-10-01T00:00:00Z"),
                                        sampleAlbumJson("al-2", 1, "2025-10-02T00:00:00Z"),
                                    ),
                                ),
                            )
                        "/rest/getAlbum" ->
                            when (request.url.parameters["id"]) {
                                "al-1" -> jsonOk(albumDetailJson("al-1", "ar-1", listOf("tr-1")))
                                "al-2" -> jsonOk(albumDetailJson("al-2", "ar-1", listOf("tr-2")))
                                else -> error("Unexpected album")
                            }
                        "/rest/getGenres" -> jsonOk(genresJson("Ambient", 2, 2))
                        "/rest/getPlaylists" -> jsonOk("""{"subsonic-response":{"status":"ok","playlists":{"playlist":[]}}}""")
                        // Server says al-2 & tr-2 are starred (not al-1 / tr-1); override flips them locally
                        "/rest/getStarred2" -> jsonOk(starredJson(emptyList(), listOf("al-2"), listOf("tr-2")))
                        else -> error("Unexpected ${request.url.encodedPath}")
                    }
                }
            val repo =
                DefaultCatalogSyncRepository(
                    catalogApi = NavidromeCatalogApi(HttpClientFactory.create(engine), fixedSigner),
                    localStore = localStore,
                    preferencesRepository = FakePrefsRepository(serverConfig),
                    secretStore = FakeSecretStore("pw"),
                    connectivityObserver = FakeConnectivityObserver(true),
                    preSyncFavoritesHook = hook,
                    nowProvider = { fixedNow },
                    albumPageSize = 500,
                )

            // 1. Full sync preserves local override over getStarred2
            val fullSummary = assertIs<AppResult.Success<*>>(repo.syncCatalog()).value as com.navifield.domain.model.SyncSummary
            assertFalse(fullSummary.wasIncremental)
            assertEquals(true, localStore.albums["al-1"]?.isStarred)
            assertEquals(false, localStore.albums["al-2"]?.isStarred)
            assertEquals(true, localStore.tracks["tr-1"]?.isStarred)
            assertEquals(false, localStore.tracks["tr-2"]?.isStarred)

            // 2. Subsequent lightweight incremental sync also preserves override
            val lightSummary = assertIs<AppResult.Success<*>>(repo.syncCatalog()).value as com.navifield.domain.model.SyncSummary
            assertTrue(lightSummary.wasIncremental)
            assertEquals(2, flushCalls)
            assertEquals(2, overrideCalls)
            assertEquals(true, localStore.albums["al-1"]?.isStarred)
            assertEquals(false, localStore.albums["al-2"]?.isStarred)
            assertEquals(true, localStore.tracks["tr-1"]?.isStarred)
            assertEquals(false, localStore.tracks["tr-2"]?.isStarred)
        }

    @Test
    fun midSyncFavoriteMutationDuringGetStarred2TriggersFlushAndRefetchWithoutRevertingLocalStar() =
        runTest {
            val localStore = InMemoryCatalogLocalStore()
            var epoch = 0L
            var flushCalls = 0
            var starredFetchCalls = 0
            var flushedMidSyncMutation = false
            val hook =
                object : PreSyncFavoritesHook {
                    override suspend fun flushBeforeSync() {
                        flushCalls++
                        if (epoch > 0L) {
                            flushedMidSyncMutation = true
                        }
                    }

                    override suspend fun currentMutationEpoch(): Long = epoch

                    override suspend fun applyPendingOverrides(
                        serverStarred: com.navifield.data.network.mapper.StarredIds,
                    ): com.navifield.data.network.mapper.StarredIds = serverStarred
                }
            val engine =
                MockEngine { request ->
                    when (request.url.encodedPath) {
                        "/rest/getScanStatus" -> jsonOk(scanStatusJson(scanning = false, count = 1, lastScan = "2026-02-01T00:00:00Z"))
                        "/rest/getArtists" -> jsonOk(artistsJson(listOf("ar-1" to "Artist 1")))
                        "/rest/getAlbumList2" -> jsonOk(albumListJson(listOf(sampleAlbumJson("al-1", 1, "2025-10-01T00:00:00Z"))))
                        "/rest/getAlbum" -> jsonOk(albumDetailJson("al-1", "ar-1", listOf("tr-1")))
                        "/rest/getGenres" -> jsonOk(genresJson("Ambient", 1, 1))
                        "/rest/getPlaylists" -> jsonOk("""{"subsonic-response":{"status":"ok","playlists":{"playlist":[]}}}""")
                        "/rest/getStarred2" -> {
                            starredFetchCalls++
                            if (starredFetchCalls == 1) {
                                // Simulate concurrent online Heart tap completing after fetch #1 began:
                                // local store is starred, epoch advances, and pending queue was already flushed.
                                epoch = 1L
                                localStore.tracks["tr-1"] = localStore.tracks["tr-1"]!!.copy(isStarred = true)
                                jsonOk(starredJson(emptyList(), emptyList(), emptyList()))
                            } else {
                                assertTrue(flushedMidSyncMutation)
                                jsonOk(starredJson(emptyList(), emptyList(), listOf("tr-1")))
                            }
                        }
                        else -> error("Unexpected ${request.url.encodedPath}")
                    }
                }
            val repo =
                DefaultCatalogSyncRepository(
                    catalogApi = NavidromeCatalogApi(HttpClientFactory.create(engine), fixedSigner),
                    localStore = localStore,
                    preferencesRepository = FakePrefsRepository(serverConfig),
                    secretStore = FakeSecretStore("pw"),
                    connectivityObserver = FakeConnectivityObserver(true),
                    preSyncFavoritesHook = hook,
                    nowProvider = { fixedNow },
                    albumPageSize = 500,
                )

            assertIs<AppResult.Success<*>>(repo.syncCatalog())
            assertEquals(2, starredFetchCalls)
            assertEquals(2, flushCalls)
            assertEquals(true, localStore.tracks["tr-1"]?.isStarred)
        }

    @Test
    fun continuousMidSyncFavoriteMutationsAcrossRetryBudgetSkipStaleApplyStarredInsteadOfReverting() =
        runTest {
            val localStore = InMemoryCatalogLocalStore()
            var epoch = 0L
            var applyStarredCalls = 0
            val trackedStore =
                object : InMemoryCatalogLocalStore() {
                    override suspend fun applyStarred(starred: com.navifield.data.network.mapper.StarredIds) {
                        applyStarredCalls++
                        super.applyStarred(starred)
                    }
                }
            val hook =
                object : PreSyncFavoritesHook {
                    override suspend fun flushBeforeSync() = Unit
                    override suspend fun currentMutationEpoch(): Long = epoch
                }
            val engine =
                MockEngine { request ->
                    when (request.url.encodedPath) {
                        "/rest/getScanStatus" -> jsonOk(scanStatusJson(scanning = false, count = 1, lastScan = "2026-02-01T00:00:00Z"))
                        "/rest/getArtists" -> jsonOk(artistsJson(listOf("ar-1" to "Artist 1")))
                        "/rest/getAlbumList2" -> jsonOk(albumListJson(listOf(sampleAlbumJson("al-1", 1, "2025-10-01T00:00:00Z"))))
                        "/rest/getAlbum" -> jsonOk(albumDetailJson("al-1", "ar-1", listOf("tr-1")))
                        "/rest/getGenres" -> jsonOk(genresJson("Ambient", 1, 1))
                        "/rest/getPlaylists" -> jsonOk("""{"subsonic-response":{"status":"ok","playlists":{"playlist":[]}}}""")
                        "/rest/getStarred2" -> {
                            epoch += 1L
                            trackedStore.tracks["tr-1"] = trackedStore.tracks["tr-1"]!!.copy(isStarred = true)
                            jsonOk(starredJson(emptyList(), emptyList(), emptyList()))
                        }
                        else -> error("Unexpected ${request.url.encodedPath}")
                    }
                }
            val repo =
                DefaultCatalogSyncRepository(
                    catalogApi = NavidromeCatalogApi(HttpClientFactory.create(engine), fixedSigner),
                    localStore = trackedStore,
                    preferencesRepository = FakePrefsRepository(serverConfig),
                    secretStore = FakeSecretStore("pw"),
                    connectivityObserver = FakeConnectivityObserver(true),
                    preSyncFavoritesHook = hook,
                    nowProvider = { fixedNow },
                    albumPageSize = 500,
                )

            assertIs<AppResult.Success<*>>(repo.syncCatalog())
            assertEquals(0, applyStarredCalls)
            assertEquals(true, trackedStore.tracks["tr-1"]?.isStarred)
        }

    private fun createRepo(
        engine: MockEngine,
        localStore: InMemoryCatalogLocalStore,
        online: Boolean = true,
    ): DefaultCatalogSyncRepository =
        DefaultCatalogSyncRepository(
            catalogApi = NavidromeCatalogApi(HttpClientFactory.create(engine), fixedSigner),
            localStore = localStore,
            preferencesRepository = FakePrefsRepository(serverConfig),
            secretStore = FakeSecretStore("pw"),
            connectivityObserver = FakeConnectivityObserver(online),
            nowProvider = { fixedNow },
            albumPageSize = 500,
        )

    private fun io.ktor.client.engine.mock.MockRequestHandleScope.jsonOk(body: String) =
        respond(body, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))

    private fun scanStatusJson(scanning: Boolean, count: Int, lastScan: String?) =
        """{"subsonic-response":{"status":"ok","scanStatus":{"scanning":$scanning,"count":$count${if (lastScan != null) ""","lastScan":"$lastScan"""" else ""}}}}"""

    private fun artistsJson(items: List<Pair<String, String>>): String {
        val list = items.joinToString(",") { (id, name) -> """{"id":"$id","name":"$name","albumCount":1}""" }
        return """{"subsonic-response":{"status":"ok","artists":{"index":[{"name":"A","artist":[$list]}]}}}"""
    }

    private fun sampleAlbumJson(id: String, songCount: Int, created: String): String =
        """{"id":"$id","artistId":"ar-1","artist":"Artist 1","name":"Album $id","songCount":$songCount,"duration":100,"created":"$created"}"""

    private fun albumListJson(albums: List<String>): String =
        """{"subsonic-response":{"status":"ok","albumList2":{"album":[${albums.joinToString(",")}]}}}"""

    private fun albumDetailJson(albumId: String, artistId: String, trackIds: List<String>): String {
        val songs =
            trackIds.mapIndexed { idx, tid ->
                """{"id":"$tid","albumId":"$albumId","artistId":"$artistId","title":"Track $tid","artist":"Artist 1","album":"Album $albumId","duration":100,"track":${idx + 1}}"""
            }.joinToString(",")
        return """{"subsonic-response":{"status":"ok","album":{"id":"$albumId","artistId":"$artistId","artist":"Artist 1","name":"Album $albumId","songCount":${trackIds.size},"duration":100,"created":"2025-10-01T00:00:00Z","song":[$songs]}}}"""
    }

    private fun genresJson(name: String, songs: Int, albums: Int): String =
        """{"subsonic-response":{"status":"ok","genres":{"genre":[{"value":"$name","songCount":$songs,"albumCount":$albums}]}}}"""

    private fun playlistsJson(id: String, name: String): String =
        """{"subsonic-response":{"status":"ok","playlists":{"playlist":[{"id":"$id","name":"$name","songCount":1,"duration":100}]}}}"""

    private fun playlistDetailJson(id: String, trackIds: List<String>): String {
        val entries = trackIds.joinToString(",") { tid -> """{"id":"$tid","title":"Track $tid"}""" }
        return """{"subsonic-response":{"status":"ok","playlist":{"id":"$id","name":"Mix","songCount":${trackIds.size},"duration":200,"entry":[$entries]}}}"""
    }

    private fun starredJson(artistIds: List<String>, albumIds: List<String>, trackIds: List<String>): String {
        val a = artistIds.joinToString(",") { """{"id":"$it"}""" }
        val al = albumIds.joinToString(",") { """{"id":"$it"}""" }
        val s = trackIds.joinToString(",") { """{"id":"$it"}""" }
        return """{"subsonic-response":{"status":"ok","starred2":{"artist":[$a],"album":[$al],"song":[$s]}}}"""
    }

    private open class InMemoryCatalogLocalStore : CatalogLocalStore {
        val artists = linkedMapOf<String, Artist>()
        val albums = linkedMapOf<String, Album>()
        val tracks = linkedMapOf<String, Track>()
        val genres = linkedMapOf<String, Genre>()
        val playlists = linkedMapOf<String, ServerPlaylist>()
        val playlistTracks = linkedMapOf<String, List<ServerPlaylistTrack>>()
        var syncState: SyncState? = null

        override suspend fun getSyncState(): SyncState? = syncState

        override suspend fun saveSyncState(state: SyncState) {
            syncState = state
        }

        override suspend fun getAlbumSnapshots(): Map<String, AlbumSyncSnapshot> =
            albums.values.associate { album ->
                album.id to
                    AlbumSyncSnapshot(
                        id = album.id,
                        songCount = album.songCount,
                        createdAt = album.createdAt,
                        actualTrackCount = tracks.values.count { it.albumId == album.id },
                    )
            }

        override suspend fun getTrackIdsForAlbumIds(albumIds: Set<String>): Set<String> =
            tracks.values.filter { it.albumId in albumIds }.mapTo(linkedSetOf()) { it.id }

        override suspend fun upsertArtists(artists: List<Artist>) {
            artists.forEach { this.artists[it.id] = it }
        }

        override suspend fun upsertAlbumsPage(albums: List<Album>) {
            albums.forEach { this.albums[it.id] = it }
        }

        override suspend fun upsertAlbumWithTracks(album: Album, tracks: List<Track>) {
            this.albums[album.id] = album
            tracks.forEach { this.tracks[it.id] = it }
        }

        override suspend fun upsertGenres(genres: List<Genre>) {
            genres.forEach { this.genres[it.name] = it }
        }

        override suspend fun replacePlaylists(
            playlistsWithTracks: List<Pair<ServerPlaylist, List<ServerPlaylistTrack>>>,
        ) {
            playlistsWithTracks.forEach { (playlist, entries) ->
                playlists[playlist.id] = playlist
                playlistTracks[playlist.id] = entries
            }
        }

        override suspend fun applyStarred(starred: StarredIds) {
            artists.keys.toList().forEach { id ->
                artists[id] = artists[id]!!.copy(isStarred = id in starred.artistIds)
            }
            albums.keys.toList().forEach { id ->
                albums[id] = albums[id]!!.copy(isStarred = id in starred.albumIds)
            }
            tracks.keys.toList().forEach { id ->
                tracks[id] = tracks[id]!!.copy(isStarred = id in starred.trackIds)
            }
        }

        override suspend fun pruneMissing(
            activeArtistIds: Set<String>,
            activeAlbumIds: Set<String>,
            activeTrackIds: Set<String>,
            activeGenreNames: Set<String>,
            activePlaylistIds: Set<String>,
        ) {
            artists.keys.retainAll(activeArtistIds)
            albums.keys.retainAll(activeAlbumIds)
            tracks.keys.retainAll(activeTrackIds)
            genres.keys.retainAll(activeGenreNames)
            playlists.keys.retainAll(activePlaylistIds)
            playlistTracks.keys.retainAll(activePlaylistIds)
        }

        override suspend fun pruneGenresAndPlaylists(
            activeGenreNames: Set<String>,
            activePlaylistIds: Set<String>,
        ) {
            genres.keys.retainAll(activeGenreNames)
            playlists.keys.retainAll(activePlaylistIds)
            playlistTracks.keys.retainAll(activePlaylistIds)
        }

        override suspend fun readCounts(): CatalogCounts =
            CatalogCounts(
                artistCount = artists.size,
                albumCount = albums.size,
                trackCount = tracks.size,
                playlistCount = playlists.size,
                genreCount = genres.size,
            )
    }

    private class FakeConnectivityObserver(
        online: Boolean,
    ) : ConnectivityObserver {
        val onlineFlow = MutableStateFlow(online)

        override fun observeIsOnline(): Flow<Boolean> = onlineFlow

        override suspend fun isCurrentlyOnline(): Boolean = onlineFlow.value

        override fun observeTransport(): Flow<NetworkTransport> =
            MutableStateFlow(if (onlineFlow.value) NetworkTransport.WIFI else NetworkTransport.NONE)

        override suspend fun currentTransport(): NetworkTransport =
            if (onlineFlow.value) NetworkTransport.WIFI else NetworkTransport.NONE
    }

    private class FakePrefsRepository(config: ServerConfig?) : AppPreferencesRepository {
        private val configFlow = MutableStateFlow(config)
        private val themeFlow = MutableStateFlow(ThemeMode.DARK)

        override fun observeServerConfig(): Flow<ServerConfig?> = configFlow

        override suspend fun saveServerConfig(config: ServerConfig) {
            configFlow.value = config
        }

        override suspend fun clearServerConfig() {
            configFlow.value = null
        }

        override fun observeThemeMode(): Flow<ThemeMode> = themeFlow

        override suspend fun setThemeMode(mode: ThemeMode) {
            themeFlow.value = mode
        }
    }

    private class FakeSecretStore(private val pw: String?) : SecretStore {
        override suspend fun getNavidromePassword(): String? = pw

        override suspend fun saveNavidromePassword(password: String) = Unit

        override suspend fun clearNavidromePassword() = Unit

        override suspend fun getGeminiApiKey(): String? = null

        override suspend fun saveGeminiApiKey(apiKey: String) = Unit

        override suspend fun clearGeminiApiKey() = Unit

        override suspend fun clearAll() = Unit
    }
}
