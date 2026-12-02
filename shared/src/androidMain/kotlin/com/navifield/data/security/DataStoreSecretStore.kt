package com.navifield.data.security

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.navifield.domain.dispatchers.AppDispatchers
import com.navifield.domain.repository.SecretStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.security.GeneralSecurityException
import java.security.ProviderException
import java.util.Base64

/**
 * [SecretStore] backed by Jetpack DataStore with AES-256-GCM encryption via [AeadCipher].
 */
class DataStoreSecretStore(
    private val dataStore: DataStore<Preferences>,
    private val aeadCipher: AeadCipher,
    private val dispatchers: AppDispatchers? = null,
) : SecretStore {
    override suspend fun getNavidromePassword(): String? = readSecret(KEY_NAVIDROME_PASSWORD)

    override suspend fun saveNavidromePassword(password: String) {
        saveSecret(KEY_NAVIDROME_PASSWORD, password)
    }

    override suspend fun clearNavidromePassword() {
        dataStore.edit { it.remove(KEY_NAVIDROME_PASSWORD) }
    }

    override suspend fun getGeminiApiKey(): String? = readSecret(KEY_GEMINI_API_KEY)

    override suspend fun saveGeminiApiKey(apiKey: String) {
        saveSecret(KEY_GEMINI_API_KEY, apiKey)
    }

    override suspend fun clearGeminiApiKey() {
        dataStore.edit { it.remove(KEY_GEMINI_API_KEY) }
    }

    override suspend fun clearAll() {
        dataStore.edit { prefs ->
            prefs.remove(KEY_NAVIDROME_PASSWORD)
            prefs.remove(KEY_GEMINI_API_KEY)
        }
    }

    private suspend fun saveSecret(
        key: Preferences.Key<String>,
        plaintext: String,
    ) {
        val encoded =
            runInCryptoContext {
                val encrypted = aeadCipher.encrypt(plaintext.encodeToByteArray())
                Base64.getEncoder().encodeToString(encrypted)
            }
        dataStore.edit { prefs ->
            prefs[key] = encoded
        }
    }

    private suspend fun readSecret(key: Preferences.Key<String>): String? {
        val encoded = dataStore.data.first()[key] ?: return null
        return try {
            runInCryptoContext {
                val payload = Base64.getDecoder().decode(encoded)
                aeadCipher.decrypt(payload).decodeToString()
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: GeneralSecurityException) {
            clearIfUnchanged(key, encoded)
            null
        } catch (_: ProviderException) {
            clearIfUnchanged(key, encoded)
            null
        } catch (_: IllegalArgumentException) {
            clearIfUnchanged(key, encoded)
            null
        }
    }

    private suspend fun clearIfUnchanged(
        key: Preferences.Key<String>,
        expectedEncoded: String,
    ) {
        dataStore.edit { prefs ->
            if (prefs[key] == expectedEncoded) {
                prefs.remove(key)
            }
        }
    }

    private suspend inline fun <T> runInCryptoContext(crossinline block: () -> T): T =
        if (dispatchers != null) {
            withContext(dispatchers.io) { block() }
        } else {
            block()
        }

    companion object {
        private val KEY_NAVIDROME_PASSWORD = stringPreferencesKey("encrypted_navidrome_password")
        private val KEY_GEMINI_API_KEY = stringPreferencesKey("encrypted_gemini_api_key")
    }
}
