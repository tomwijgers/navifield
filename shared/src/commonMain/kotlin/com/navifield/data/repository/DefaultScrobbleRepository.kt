package com.navifield.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.core.IOException
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import com.navifield.data.local.dao.OfflineSyncQueueDao
import com.navifield.data.local.entity.PendingScrobbleEntity
import com.navifield.data.network.NavidromeFeedbackApi
import com.navifield.domain.model.AppResult
import com.navifield.domain.model.DomainError
import com.navifield.domain.model.ServerConfig
import com.navifield.domain.repository.AppPreferencesRepository
import com.navifield.domain.repository.ConnectivityObserver
import com.navifield.domain.repository.DisconnectCleaner
import com.navifield.domain.repository.ScrobbleRepository
import com.navifield.domain.repository.SecretStore
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.Instant
import kotlin.concurrent.Volatile

/**
 * Persists scrobbling settings in DataStore (enabled by default), submits best-effort Now Playing
 * and completed scrobbles to Navidrome, and queues failed/offline completed scrobbles in Room.
 */
class DefaultScrobbleRepository(
    private val feedbackApi: NavidromeFeedbackApi,
    private val offlineSyncQueueDao: OfflineSyncQueueDao,
    private val preferencesDataStore: DataStore<Preferences>,
    private val preferencesRepository: AppPreferencesRepository,
    private val secretStore: SecretStore,
    private val connectivityObserver: ConnectivityObserver,
) : ScrobbleRepository, OfflineQueueFlusher, DisconnectCleaner {
    /**
     * Runs after playback controllers (`0`) and telemetry observer channel drain (`10`) and well
     * before table/file storage deletion (`100`) so post-disconnect HTTP calls cannot write ghost rows.
     */
    override val priority: Int
        get() = DisconnectCleaner.PRIORITY_CANCEL_WORK + 15

    private val flushMutex = Mutex()
    private val activeJobsMutex = Mutex()
    private val activeJobs = linkedSetOf<Job>()

    @Volatile
    private var clearGeneration: Long = 0L

    override fun observePendingScrobbleCount(): Flow<Int> =
        offlineSyncQueueDao.observePendingScrobbleCount()

    override fun observeScrobblingEnabled(): Flow<Boolean> =
        preferencesDataStore.data
            .catch { exception ->
                if (exception is IOException) {
                    emit(emptyPreferences())
                } else {
                    throw exception
                }
            }
            .map { prefs -> prefs[KEY_SCROBBLING_ENABLED] ?: true }

    override suspend fun setScrobblingEnabled(enabled: Boolean) {
        preferencesDataStore.edit { prefs ->
            prefs[KEY_SCROBBLING_ENABLED] = enabled
        }
    }

    override suspend fun clearLocalData() {
        clearGeneration += 1L
        val currentJob = currentCoroutineContext()[Job]
        while (true) {
            val pendingJobs =
                activeJobsMutex.withLock {
                    activeJobs.filter { it != currentJob && it.isActive }
                }
            if (pendingJobs.isEmpty()) break
            pendingJobs.forEach { it.cancelAndJoin() }
        }
        flushMutex.withLock {
            clearGeneration += 1L
            offlineSyncQueueDao.clearAll()
        }
    }

    override suspend fun submitNowPlaying(trackId: String) {
        if (!observeScrobblingEnabled().first()) return
        val startGeneration = clearGeneration
        if (!connectivityObserver.isCurrentlyOnline()) return
        val (config, password) = resolveCredentials() ?: return
        if (clearGeneration != startGeneration) return
        trackActiveJob {
            feedbackApi.scrobble(
                config = config,
                password = password,
                trackId = trackId,
                submission = false,
                timeEpochMs = null,
            )
        }
    }

    override suspend fun submitCompletedScrobble(
        trackId: String,
        timestamp: Instant,
    ) {
        if (!observeScrobblingEnabled().first()) return
        val startGeneration = clearGeneration
        val epochMs = timestamp.toEpochMilliseconds()
        flushMutex.withLock {
            if (clearGeneration != startGeneration) return
            if (!connectivityObserver.isCurrentlyOnline()) {
                offlineSyncQueueDao.insertScrobble(PendingScrobbleEntity(trackId = trackId, playedAtMs = epochMs))
                return
            }

            if (offlineSyncQueueDao.getPendingScrobblesChronological().isNotEmpty()) {
                val drained = flushPendingLocked(startGeneration)
                if (clearGeneration != startGeneration) return
                if (drained is AppResult.Failure) {
                    offlineSyncQueueDao.insertScrobble(PendingScrobbleEntity(trackId = trackId, playedAtMs = epochMs))
                    return
                }
            }

            val config = preferencesRepository.observeServerConfig().first() ?: return
            val password = secretStore.getNavidromePassword()?.takeIf { it.isNotEmpty() }
            if (password == null) {
                offlineSyncQueueDao.insertScrobble(PendingScrobbleEntity(trackId = trackId, playedAtMs = epochMs))
                return
            }
            if (clearGeneration != startGeneration) return
            val result =
                trackActiveJob {
                    feedbackApi.scrobble(
                        config = config,
                        password = password,
                        trackId = trackId,
                        submission = true,
                        timeEpochMs = epochMs,
                    )
                }
            if (clearGeneration != startGeneration) return
            if (result is AppResult.Failure) {
                val serverCode = (result.error as? DomainError.ServerError)?.code
                if (serverCode != SUBSONIC_DATA_NOT_FOUND_CODE) {
                    offlineSyncQueueDao.insertScrobble(PendingScrobbleEntity(trackId = trackId, playedAtMs = epochMs))
                }
            }
        }
    }

    override suspend fun flushPendingScrobbles(): AppResult<Int> {
        val startGeneration = clearGeneration
        return flushMutex.withLock {
            flushPendingLocked(startGeneration)
        }
    }

    override suspend fun flushPending(): AppResult<Int> = flushPendingScrobbles()

    private suspend fun flushPendingLocked(startGeneration: Long): AppResult<Int> {
        if (clearGeneration != startGeneration) {
            return AppResult.Failure(DomainError.Unauthorized)
        }
        if (!observeScrobblingEnabled().first()) return AppResult.Success(0)
        if (!connectivityObserver.isCurrentlyOnline()) {
            return AppResult.Failure(DomainError.NetworkUnavailable)
        }
        val (config, password) =
            resolveCredentials()
                ?: return AppResult.Failure(DomainError.Unauthorized)

        val pending = offlineSyncQueueDao.getPendingScrobblesChronological()
        var flushed = 0
        for (row in pending) {
            if (clearGeneration != startGeneration) {
                return AppResult.Failure(DomainError.Unauthorized)
            }
            val result =
                trackActiveJob {
                    feedbackApi.scrobble(
                        config = config,
                        password = password,
                        trackId = row.trackId,
                        submission = true,
                        timeEpochMs = row.playedAtMs,
                    )
                }
            if (clearGeneration != startGeneration) {
                return AppResult.Failure(DomainError.Unauthorized)
            }
            when (result) {
                is AppResult.Success -> {
                    offlineSyncQueueDao.deleteScrobbleById(row.id)
                    flushed++
                }

                is AppResult.Failure -> {
                    val error = result.error
                    val serverCode = (error as? DomainError.ServerError)?.code
                    if (serverCode == SUBSONIC_DATA_NOT_FOUND_CODE) {
                        // Unrecoverable server deletion (`BR-2.7-04`): drop poison row and continue.
                        offlineSyncQueueDao.deleteScrobbleById(row.id)
                    } else if (isRetryLimitedFailure(error)) {
                        if (row.retryCount + 1 >= MAX_SCROBBLE_RETRIES) {
                            offlineSyncQueueDao.deleteScrobbleById(row.id)
                        } else {
                            offlineSyncQueueDao.incrementScrobbleRetryCount(row.id)
                            return result
                        }
                    } else {
                        return result
                    }
                }
            }
        }
        return AppResult.Success(flushed)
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
                activeJobsMutex.withLock {
                    activeJobs.remove(job)
                }
            }
        }
    }

    private suspend fun resolveCredentials(): Pair<ServerConfig, String>? {
        val config = preferencesRepository.observeServerConfig().first() ?: return null
        val password = secretStore.getNavidromePassword()?.takeIf { it.isNotEmpty() } ?: return null
        return config to password
    }

    private fun isRetryLimitedFailure(error: DomainError): Boolean =
        error !is DomainError.NetworkUnavailable &&
            error !is DomainError.Unauthorized &&
            error !is DomainError.TlsError

    private companion object {
        val KEY_SCROBBLING_ENABLED = booleanPreferencesKey("scrobbling_enabled")
        const val SUBSONIC_DATA_NOT_FOUND_CODE = 70
        const val MAX_SCROBBLE_RETRIES = 5
    }
}
