package com.navifield.data.repository

import com.navifield.data.local.TransactionRunner
import com.navifield.data.local.dao.CatalogDao
import com.navifield.data.local.dao.CatalogQueryDao
import com.navifield.data.local.dao.OfflineSyncQueueDao
import com.navifield.data.local.entity.PendingStarMutationEntity
import com.navifield.data.local.mapper.toDomain
import com.navifield.data.network.NavidromeFeedbackApi
import com.navifield.domain.model.Album
import com.navifield.domain.model.AppResult
import com.navifield.domain.model.DomainError
import com.navifield.domain.model.ServerConfig
import com.navifield.domain.model.StarItemType
import com.navifield.domain.model.Track
import com.navifield.domain.repository.AppPreferencesRepository
import com.navifield.domain.repository.ConnectivityObserver
import com.navifield.domain.repository.DisconnectCleaner
import com.navifield.domain.repository.FavoritesRepository
import com.navifield.domain.repository.SecretStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import kotlin.concurrent.Volatile

/**
 * Optimistic [FavoritesRepository] persisting local star changes transactionally, coalescing offline
 * mutations in `pending_star_mutations`, and using compare-and-delete to prevent concurrent tap races.
 */
class DefaultFavoritesRepository(
    private val feedbackApi: NavidromeFeedbackApi,
    private val catalogDao: CatalogDao,
    private val catalogQueryDao: CatalogQueryDao,
    private val offlineSyncQueueDao: OfflineSyncQueueDao,
    private val transactionRunner: TransactionRunner,
    private val preferencesRepository: AppPreferencesRepository,
    private val secretStore: SecretStore,
    private val connectivityObserver: ConnectivityObserver,
    private val clock: () -> Instant = { Clock.System.now() },
) : FavoritesRepository, OfflineQueueFlusher, DisconnectCleaner {
    /**
     * Cancels in-flight star/unstar calls cleanly after controllers/telemetry drain (`10`) and
     * before Room tables/secrets wipe (`100`).
     */
    override val priority: Int
        get() = DisconnectCleaner.PRIORITY_CANCEL_WORK + 15

    private val toggleMutex = Mutex()
    private val flushMutex = Mutex()
    private val activeJobsMutex = Mutex()
    private val activeJobs = linkedSetOf<Job>()
    private var lastTimestampMs: Long = 0L

    @Volatile
    private var clearGeneration: Long = 0L

    override fun observeFavoriteTracks(limit: Int): Flow<List<Track>> =
        catalogQueryDao.observeFavoriteTracks(limit).map { items -> items.map { it.toDomain() } }

    override fun observeFavoriteAlbums(limit: Int): Flow<List<Album>> =
        catalogQueryDao.observeFavoriteAlbums(limit).map { items -> items.map { it.toDomain() } }

    override fun observeFavoriteTrackIds(): Flow<Set<String>> =
        catalogDao.observeStarredTrackIds().map { it.toHashSet() }

    override suspend fun toggleTrackFavorite(trackId: String): AppResult<Boolean> =
        toggleFavorite(itemType = StarItemType.TRACK, itemId = trackId)

    override suspend fun toggleAlbumFavorite(albumId: String): AppResult<Boolean> =
        toggleFavorite(itemType = StarItemType.ALBUM, itemId = albumId)

    override suspend fun flushPendingFavorites(): AppResult<Int> {
        val startGeneration = clearGeneration
        return flushMutex.withLock {
            try {
                if (clearGeneration != startGeneration) {
                    return@withLock AppResult.Failure(DomainError.Unauthorized)
                }
                val pending = offlineSyncQueueDao.getPendingStarMutationsChronological()
                if (pending.isEmpty()) {
                    return@withLock AppResult.Success(0)
                }
                if (!connectivityObserver.isCurrentlyOnline()) {
                    return@withLock AppResult.Failure(DomainError.NetworkUnavailable)
                }
                val (config, password) =
                    resolveCredentials()
                        ?: return@withLock AppResult.Failure(DomainError.Unauthorized)

                var flushed = 0
                for (row in pending) {
                    if (clearGeneration != startGeneration) {
                        return@withLock AppResult.Failure(DomainError.Unauthorized)
                    }
                    val itemType = runCatching { StarItemType.valueOf(row.itemType) }.getOrNull()
                    if (itemType == null) {
                        offlineSyncQueueDao.deleteMutationIfTimestampMatches(row.itemType, row.itemId, row.updatedAtMs)
                        continue
                    }
                    val result =
                        trackActiveJob {
                            sendMutation(
                                config = config,
                                password = password,
                                itemType = itemType,
                                itemId = row.itemId,
                                desiredStarred = row.desiredStarred,
                            )
                        }
                    if (clearGeneration != startGeneration) {
                        return@withLock AppResult.Failure(DomainError.Unauthorized)
                    }
                    when (result) {
                        is AppResult.Success -> {
                            offlineSyncQueueDao.deleteMutationIfTimestampMatches(row.itemType, row.itemId, row.updatedAtMs)
                            flushed++
                        }

                        is AppResult.Failure -> {
                            val serverCode = (result.error as? DomainError.ServerError)?.code
                            if (serverCode == SUBSONIC_DATA_NOT_FOUND_CODE) {
                                offlineSyncQueueDao.deleteMutationIfTimestampMatches(row.itemType, row.itemId, row.updatedAtMs)
                            } else {
                                return@withLock result
                            }
                        }
                    }
                }
                AppResult.Success(flushed)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                AppResult.Failure(DomainError.ServerError(code = -1, message = "Failed to flush pending favorites"))
            }
        }
    }

    override suspend fun flushPending(): AppResult<Int> = flushPendingFavorites()

    override suspend fun clearLocalData() {
        clearGeneration += 1L
        val currentJob = currentCoroutineContext()[Job]
        while (true) {
            val jobs =
                activeJobsMutex.withLock {
                    activeJobs.filter { it != currentJob && it.isActive }
                }
            if (jobs.isEmpty()) break
            jobs.forEach { it.cancelAndJoin() }
        }
        flushMutex.withLock {
            toggleMutex.withLock {
                clearGeneration += 1L
                offlineSyncQueueDao.clearStarMutations()
            }
        }
    }

    private suspend fun toggleFavorite(
        itemType: StarItemType,
        itemId: String,
    ): AppResult<Boolean> {
        val startGeneration = clearGeneration
        var desiredStarred = false
        var updatedAtMs = 0L

        val found =
            try {
                toggleMutex.withLock {
                    if (clearGeneration != startGeneration) {
                        return AppResult.Failure(DomainError.Unauthorized)
                    }
                    transactionRunner.runImmediate {
                        val current =
                            when (itemType) {
                                StarItemType.TRACK -> catalogDao.isTrackStarred(itemId)
                                StarItemType.ALBUM -> catalogDao.isAlbumStarred(itemId)
                            }
                        if (current == null) {
                            return@runImmediate false
                        }
                        desiredStarred = !current
                        updatedAtMs = nextMonotonicTimestampMs()
                        when (itemType) {
                            StarItemType.TRACK -> catalogDao.setTrackStarred(itemId, desiredStarred)
                            StarItemType.ALBUM -> catalogDao.setAlbumStarred(itemId, desiredStarred)
                        }
                        offlineSyncQueueDao.upsertStarMutation(
                            PendingStarMutationEntity(
                                itemType = itemType.name,
                                itemId = itemId,
                                desiredStarred = desiredStarred,
                                updatedAtMs = updatedAtMs,
                            ),
                        )
                        true
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                return AppResult.Failure(DomainError.ServerError(code = -1, message = "Failed to update favorite locally"))
            }

        if (!found) {
            return AppResult.Failure(DomainError.ServerError(code = 0, message = "Item not found locally"))
        }

        if (clearGeneration != startGeneration) {
            return AppResult.Failure(DomainError.Unauthorized)
        }

        try {
            if (connectivityObserver.isCurrentlyOnline()) {
                val (config, password) = resolveCredentials() ?: return AppResult.Success(desiredStarred)
                if (clearGeneration != startGeneration) {
                    return AppResult.Failure(DomainError.Unauthorized)
                }
                val result =
                    trackActiveJob {
                        sendMutation(
                            config = config,
                            password = password,
                            itemType = itemType,
                            itemId = itemId,
                            desiredStarred = desiredStarred,
                        )
                    }
                if (clearGeneration != startGeneration) {
                    return AppResult.Failure(DomainError.Unauthorized)
                }
                val serverCode = (result as? AppResult.Failure)?.let { (it.error as? DomainError.ServerError)?.code }
                if (result is AppResult.Success || serverCode == SUBSONIC_DATA_NOT_FOUND_CODE) {
                    offlineSyncQueueDao.deleteMutationIfTimestampMatches(
                        itemType = itemType.name,
                        itemId = itemId,
                        expectedUpdatedAtMs = updatedAtMs,
                    )
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // Local optimistic mutation already persisted safely; leave queued for reconnect/sync flush.
        }

        return AppResult.Success(desiredStarred)
    }

    private fun nextMonotonicTimestampMs(): Long {
        val nowMs = clock().toEpochMilliseconds()
        val next = if (nowMs <= lastTimestampMs) lastTimestampMs + 1L else nowMs
        lastTimestampMs = next
        return next
    }

    private suspend fun sendMutation(
        config: ServerConfig,
        password: String,
        itemType: StarItemType,
        itemId: String,
        desiredStarred: Boolean,
    ): AppResult<Unit> =
        if (desiredStarred) {
            feedbackApi.star(config = config, password = password, itemType = itemType, itemId = itemId)
        } else {
            feedbackApi.unstar(config = config, password = password, itemType = itemType, itemId = itemId)
        }

    private suspend inline fun <T> trackActiveJob(crossinline block: suspend () -> T): T {
        val job = currentCoroutineContext()[Job]
        if (job != null) {
            activeJobsMutex.withLock {
                activeJobs += job
            }
        }
        return try {
            block()
        } finally {
            if (job != null) {
                withContext(NonCancellable) {
                    activeJobsMutex.withLock {
                        activeJobs.remove(job)
                    }
                }
            }
        }
    }

    private suspend fun resolveCredentials(): Pair<ServerConfig, String>? {
        val config = preferencesRepository.observeServerConfig().first() ?: return null
        val password = secretStore.getNavidromePassword()?.takeIf { it.isNotEmpty() } ?: return null
        return config to password
    }

    private companion object {
        const val SUBSONIC_DATA_NOT_FOUND_CODE = 70
    }
}
