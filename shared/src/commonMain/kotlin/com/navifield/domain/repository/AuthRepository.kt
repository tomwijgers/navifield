package com.navifield.domain.repository

import com.navifield.domain.model.AppResult
import com.navifield.domain.model.ConnectionTestResult
import com.navifield.domain.model.ServerConfig
import kotlinx.coroutines.flow.Flow

/**
 * Coordinates Navidrome authentication tests, credential persistence, and disconnect cleanup.
 */
interface AuthRepository {
    suspend fun testConnection(
        baseUrl: String,
        username: String,
        password: String,
    ): AppResult<ConnectionTestResult>

    suspend fun saveConnection(
        config: ServerConfig,
        password: String,
    )

    suspend fun disconnect(clearAllSecrets: Boolean = false)

    fun observeServerConfig(): Flow<ServerConfig?>
}
