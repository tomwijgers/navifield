package com.navifield.data.repository

import com.navifield.data.network.NavidromeAuthApi
import com.navifield.domain.model.AppResult
import com.navifield.domain.model.ConnectionTestResult
import com.navifield.domain.model.ServerConfig
import com.navifield.domain.repository.AppPreferencesRepository
import com.navifield.domain.repository.AuthRepository
import com.navifield.domain.repository.DisconnectCleaner
import com.navifield.domain.repository.SecretStore
import kotlinx.coroutines.flow.Flow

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
        secretStore.saveNavidromePassword(password)
        preferencesRepository.saveServerConfig(config)
    }

    override suspend fun disconnect(clearAllSecrets: Boolean) {
        if (clearAllSecrets) {
            secretStore.clearAll()
        } else {
            secretStore.clearNavidromePassword()
        }
        preferencesRepository.clearServerConfig()
        disconnectCleaners.forEach { cleaner -> cleaner.clearLocalData() }
    }

    override fun observeServerConfig(): Flow<ServerConfig?> = preferencesRepository.observeServerConfig()
}
