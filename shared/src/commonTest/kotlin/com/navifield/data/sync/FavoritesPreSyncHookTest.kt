package com.navifield.data.sync

import com.navifield.data.local.dao.OfflineSyncQueueDao
import com.navifield.data.local.entity.PendingScrobbleEntity
import com.navifield.data.local.entity.PendingStarMutationEntity
import com.navifield.data.network.mapper.StarredIds
import com.navifield.data.repository.FavoritesPreSyncHook
import com.navifield.domain.model.Album
import com.navifield.domain.model.AppResult
import com.navifield.domain.model.StarItemType
import com.navifield.domain.model.Track
import com.navifield.domain.repository.FavoritesRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class FavoritesPreSyncHookTest {
    @Test
    fun flushBeforeSyncDelegatesToFavoritesRepositoryAndOverridesMergeCleanly() =
        runTest {
            val favoritesRepo = FakeFavoritesRepository()
            val queueDao = FakeOfflineSyncQueueDao()
            queueDao.upsertStarMutation(PendingStarMutationEntity(StarItemType.TRACK.name, "tr-local-star", true, 100L))
            queueDao.upsertStarMutation(PendingStarMutationEntity(StarItemType.TRACK.name, "tr-local-unstar", false, 200L))
            queueDao.upsertStarMutation(PendingStarMutationEntity(StarItemType.ALBUM.name, "al-local-star", true, 300L))
            queueDao.upsertStarMutation(PendingStarMutationEntity(StarItemType.ALBUM.name, "al-local-unstar", false, 400L))

            var epoch = 7L
            val hook =
                FavoritesPreSyncHook(
                    favoritesRepository = favoritesRepo,
                    offlineSyncQueueDao = queueDao,
                    mutationEpochProvider = FavoritesMutationEpochProvider { epoch },
                )

            assertEquals(7L, hook.currentMutationEpoch())
            epoch = 9L
            assertEquals(9L, hook.currentMutationEpoch())

            hook.flushBeforeSync()
            assertEquals(1, favoritesRepo.flushCalls)

            val merged =
                hook.applyPendingOverrides(
                    StarredIds(
                        artistIds = setOf("ar-1"),
                        albumIds = setOf("al-keep", "al-local-unstar"),
                        trackIds = setOf("tr-keep", "tr-local-unstar"),
                    ),
                )

            assertEquals(setOf("ar-1"), merged.artistIds)
            assertEquals(setOf("al-keep", "al-local-star"), merged.albumIds)
            assertEquals(setOf("tr-keep", "tr-local-star"), merged.trackIds)
        }

    private class FakeFavoritesRepository : FavoritesRepository {
        var flushCalls = 0

        override fun observeFavoriteTracks(limit: Int): Flow<List<Track>> = flowOf(emptyList())
        override fun observeFavoriteAlbums(limit: Int): Flow<List<Album>> = flowOf(emptyList())
        override fun observeFavoriteTrackIds(): Flow<Set<String>> = flowOf(emptySet())
        override suspend fun toggleTrackFavorite(trackId: String): AppResult<Boolean> = AppResult.Success(true)
        override suspend fun toggleAlbumFavorite(albumId: String): AppResult<Boolean> = AppResult.Success(true)

        override suspend fun flushPendingFavorites(): AppResult<Int> {
            flushCalls++
            return AppResult.Success(0)
        }
    }

    private class FakeOfflineSyncQueueDao : OfflineSyncQueueDao {
        private val mutations = mutableListOf<PendingStarMutationEntity>()
        override suspend fun insertScrobble(entity: PendingScrobbleEntity): Long = 1L
        override fun observePendingScrobbleCount(): Flow<Int> = flowOf(0)
        override suspend fun getPendingScrobblesChronological(): List<PendingScrobbleEntity> = emptyList()
        override suspend fun incrementScrobbleRetryCount(id: Long) = Unit
        override suspend fun deleteScrobbleById(id: Long) = Unit

        override suspend fun upsertStarMutation(entity: PendingStarMutationEntity) {
            mutations.removeAll { it.itemType == entity.itemType && it.itemId == entity.itemId }
            mutations += entity
        }

        override suspend fun getPendingStarMutationsChronological(): List<PendingStarMutationEntity> =
            mutations.sortedBy { it.updatedAtMs }

        override suspend fun deleteMutationIfTimestampMatches(itemType: String, itemId: String, expectedUpdatedAtMs: Long): Int = 0
        override suspend fun clearScrobbles() = Unit
        override suspend fun clearStarMutations() = mutations.clear()
    }
}
