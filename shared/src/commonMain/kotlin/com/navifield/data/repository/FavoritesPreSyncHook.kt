package com.navifield.data.repository

import com.navifield.data.local.dao.OfflineSyncQueueDao
import com.navifield.data.network.mapper.StarredIds
import com.navifield.data.sync.FavoritesMutationEpochProvider
import com.navifield.data.sync.PreSyncFavoritesHook
import com.navifield.domain.model.StarItemType
import com.navifield.domain.repository.FavoritesRepository

/**
 * [PreSyncFavoritesHook] flushing pending star/unstar mutations before `getStarred2` and
 * overlaying any remaining offline mutations onto server-reported favorites (`BR-2.8-02`).
 */
class FavoritesPreSyncHook(
    private val favoritesRepository: FavoritesRepository,
    private val offlineSyncQueueDao: OfflineSyncQueueDao,
    private val mutationEpochProvider: FavoritesMutationEpochProvider? = favoritesRepository as? FavoritesMutationEpochProvider,
) : PreSyncFavoritesHook {
    override suspend fun currentMutationEpoch(): Long = mutationEpochProvider?.currentMutationEpoch() ?: 0L

    override suspend fun flushBeforeSync() {
        favoritesRepository.flushPendingFavorites()
    }

    override suspend fun applyPendingOverrides(serverStarred: StarredIds): StarredIds {
        val pending = offlineSyncQueueDao.getPendingStarMutationsChronological()
        if (pending.isEmpty()) return serverStarred

        val mergedTracks = serverStarred.trackIds.toMutableSet()
        val mergedAlbums = serverStarred.albumIds.toMutableSet()
        pending.forEach { mutation ->
            when (runCatching { StarItemType.valueOf(mutation.itemType) }.getOrNull()) {
                StarItemType.TRACK ->
                    if (mutation.desiredStarred) {
                        mergedTracks += mutation.itemId
                    } else {
                        mergedTracks -= mutation.itemId
                    }

                StarItemType.ALBUM ->
                    if (mutation.desiredStarred) {
                        mergedAlbums += mutation.itemId
                    } else {
                        mergedAlbums -= mutation.itemId
                    }

                null -> Unit
            }
        }
        return serverStarred.copy(
            albumIds = mergedAlbums,
            trackIds = mergedTracks,
        )
    }
}
