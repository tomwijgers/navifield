package com.navifield.domain.repository

import com.navifield.domain.model.ServerConfig
import com.navifield.domain.model.ThemeMode
import kotlinx.coroutines.flow.Flow

/**
 * Persistence boundary for non-secret user preferences and server configuration.
 */
interface AppPreferencesRepository {
    fun observeServerConfig(): Flow<ServerConfig?>

    suspend fun saveServerConfig(config: ServerConfig)

    suspend fun clearServerConfig()

    fun observeThemeMode(): Flow<ThemeMode>

    suspend fun setThemeMode(mode: ThemeMode)
}
