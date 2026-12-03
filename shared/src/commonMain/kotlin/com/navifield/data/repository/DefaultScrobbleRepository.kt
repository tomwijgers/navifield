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
import com.navifield.domain.repository.ScrobbleRepository
import com.navifield.domain.repository.SecretStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.Instant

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
) : ScrobbleRepository, OfflineQueueFlusher {
    private val flushMutex = Mutex()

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

    override suspend fun submitNowPlaying(trackId: String) {
        if (!observeScrobblingEnabled().first()) return
        if (!connectivityObserver.isCurrentlyOnline()) return
        val (config, password) = resolveCredentials() ?: return
        feedbackApi.scrobble(
            config = config,
            password = password,
            trackId = trackId,
            submission = false,
            timeEpochMs = null,
        )
    }

    override suspend fun submitCompletedScrobble(
        trackId: String,
        timestamp: Instant,
    ) {
        if (!observeScrobblingEnabled().first()) return
        val epochMs = timestamp.toEpochMilliseconds()
        if (!connectivityObserver.isCurrentlyOnline()) {
            offlineSyncQueueDao.insertScrobble(PendingScrobbleEntity(trackId = trackId, playedAtMs = epochMs))
            return
        }
        val (config, password) = resolveCredentials() ?: return
        val result =
            feedbackApi.scrobble(
                config = config,
                password = password,
                trackId = trackId,
                submission = true,
                timeEpochMs = epochMs,
            )
        if (result is AppResult.Failure) {
            val serverCode = (result.error as? DomainError.ServerError)?.code
            if (serverCode != SUBSONIC_DATA_NOT_FOUND_CODE) {
                offlineSyncQueueDao.insertScrobble(PendingScrobbleEntity(trackId = trackId, playedAtMs = epochMs))
            }
        }
    }

    override suspend fun flushPendingScrobbles(): AppResult<Int> =
        flushMutex.withLock {
            if (!observeScrobblingEnabled().first()) return@withLock AppResult.Success(0)
            if (!connectivityObserver.isCurrentlyOnline()) {
                return@withLock AppResult.Failure(DomainError.NetworkUnavailable)
            }
            val (config, password) =
                resolveCredentials()
                    ?: return@withLock AppResult.Failure(DomainError.Unauthorized)

            val pending = offlineSyncQueueDao.getPendingScrobblesChronological()
            var flushed = 0
            for (row in pending) {
                when (
                    val result =
                        feedbackApi.scrobble(
                            config = config,
                            password = password,
                            trackId = row.trackId,
                            submission = true,
                            timeEpochMs = row.playedAtMs,
                        )
                ) {
                    is AppResult.Success -> {
                        offlineSyncQueueDao.deleteScrobbleById(row.id)
                        flushed++
                    }

                    is AppResult.Failure -> {
                        val serverCode = (result.error as? DomainError.ServerError)?.code
                        if (serverCode == SUBSONIC_DATA_NOT_FOUND_CODE) {
                            // Unrecoverable server deletion (`BR-2.7-04`): drop poison row and continue.
                            offlineSyncQueueDao.deleteScrobbleById(row.id)
                        } else {
                            return@withLock result
                        }
                    }
                }
            }
            AppResult.Success(flushed)
        }

    override suspend fun flushPending(): AppResult<Int> = flushPendingScrobbles()

    private suspend fun resolveCredentials(): Pair<ServerConfig, String>? {
        val config = preferencesRepository.observeServerConfig().first() ?: return null
        val password = secretStore.getNavidromePassword()?.takeIf { it.isNotEmpty() } ?: return null
        return config to password
    }

    private companion object {
        val KEY_SCROBBLING_ENABLED = booleanPreferencesKey("scrobbling_enabled")
        const val SUBSONIC_DATA_NOT_FOUND_CODE = 70
    }
}
