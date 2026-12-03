package com.navifield.data.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.core.IOException
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import com.navifield.domain.model.ServerConfig
import com.navifield.domain.model.ThemeMode
import com.navifield.domain.repository.AppPreferencesRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

/**
 * Jetpack DataStore implementation of [AppPreferencesRepository] for non-secret settings.
 */
class DataStoreAppPreferencesRepository(
    private val dataStore: DataStore<Preferences>,
) : AppPreferencesRepository {
    override fun observeServerConfig(): Flow<ServerConfig?> =
        dataStore.data
            .catch { exception ->
                if (exception is IOException) {
                    emit(emptyPreferences())
                } else {
                    throw exception
                }
            }
            .map { prefs ->
            val baseUrl = prefs[KEY_SERVER_BASE_URL]
            val username = prefs[KEY_SERVER_USERNAME]
            if (baseUrl.isNullOrBlank() || username.isNullOrBlank()) {
                null
            } else {
                ServerConfig(
                    baseUrl = baseUrl,
                    username = username,
                    serverVersion = prefs[KEY_SERVER_VERSION],
                    serverType = prefs[KEY_SERVER_TYPE],
                    openSubsonic = prefs[KEY_OPEN_SUBSONIC] ?: false,
                )
            }
        }

    override suspend fun saveServerConfig(config: ServerConfig) {
        dataStore.edit { prefs ->
            prefs[KEY_SERVER_BASE_URL] = config.baseUrl
            prefs[KEY_SERVER_USERNAME] = config.username
            if (config.serverVersion != null) {
                prefs[KEY_SERVER_VERSION] = config.serverVersion
            } else {
                prefs.remove(KEY_SERVER_VERSION)
            }
            if (config.serverType != null) {
                prefs[KEY_SERVER_TYPE] = config.serverType
            } else {
                prefs.remove(KEY_SERVER_TYPE)
            }
            prefs[KEY_OPEN_SUBSONIC] = config.openSubsonic
        }
    }

    override suspend fun clearServerConfig() {
        dataStore.edit { prefs ->
            prefs.remove(KEY_SERVER_BASE_URL)
            prefs.remove(KEY_SERVER_USERNAME)
            prefs.remove(KEY_SERVER_VERSION)
            prefs.remove(KEY_SERVER_TYPE)
            prefs.remove(KEY_OPEN_SUBSONIC)
        }
    }

    override fun observeThemeMode(): Flow<ThemeMode> =
        dataStore.data
            .catch { exception ->
                if (exception is IOException) {
                    emit(emptyPreferences())
                } else {
                    throw exception
                }
            }
            .map { prefs ->
            val raw = prefs[KEY_THEME_MODE]
            ThemeMode.entries.firstOrNull { it.name == raw } ?: ThemeMode.DARK
        }

    override suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { prefs ->
            prefs[KEY_THEME_MODE] = mode.name
        }
    }

    companion object {
        private val KEY_SERVER_BASE_URL = stringPreferencesKey("server_base_url")
        private val KEY_SERVER_USERNAME = stringPreferencesKey("server_username")
        private val KEY_SERVER_VERSION = stringPreferencesKey("server_version")
        private val KEY_SERVER_TYPE = stringPreferencesKey("server_type")
        private val KEY_OPEN_SUBSONIC = booleanPreferencesKey("server_open_subsonic")
        private val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
    }
}
