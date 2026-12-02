package com.navifield.data.repository

import com.navifield.data.network.NavidromeAuthApi
import com.navifield.domain.model.AppResult
import com.navifield.domain.model.ConnectionTestResult
import com.navifield.domain.model.ServerConfig
import com.navifield.domain.repository.AppPreferencesRepository
import com.navifield.domain.repository.AuthRepository
import com.navifield.domain.repository.DisconnectCleaner
import com.navifield.domain.repository.SecretStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.withContext

/**
 * Default [AuthRepository] coordinating `/rest/ping`, encrypted password persistence, and disconnect cleanup.
 */
class DefaultAuthRepository(
    private val authApi: NavidromeAuthApi,
    private val secretStore: SecretStore,
    private val preferencesRepository: AppPreferencesRepository,
    private val disconnectCleaners: List<DisconnectCleaner>,
) : AuthRepository {
    override suspend fun testConnection(
        baseUrl: String,
        username: String,
        password: String,
    ): AppResult<ConnectionTestResult> = authApi.ping(baseUrl = baseUrl, username = username, password = password)

    override suspend fun saveConnection(
        config: ServerConfig,
        password: String,
    ) {
        withContext(NonCancellable) {
            val previous = preferencesRepository.observeServerConfig().firstOrNull()
            if (previous != null && (previous.baseUrl != config.baseUrl || previous.username != config.username)) {
                runDisconnectCleanersSafely()
            }
            secretStore.saveNavidromePassword(password)
            preferencesRepository.saveServerConfig(config)
        }
    }

    override suspend fun disconnect(clearAllSecrets: Boolean) {
        withContext(NonCancellable) {
            runDisconnectCleanersSafely()
            if (clearAllSecrets) {
                secretStore.clearAll()
            } else {
                secretStore.clearNavidromePassword()
            }
            preferencesRepository.clearServerConfig()
        }
    }

    private suspend fun runDisconnectCleanersSafely() {
        for (cleaner in disconnectCleaners) {
            try {
                cleaner.clearLocalData()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // Continue executing remaining cleaners so local data/secrets are never left behind.
            }
        }
    }

    override fun observeServerConfig(): Flow<ServerConfig?> = preferencesRepository.observeServerConfig()
}
