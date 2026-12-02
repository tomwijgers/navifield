package com.navifield.domain.repository

/**
 * Encrypted credential storage for Navidrome passwords and optional Gemini BYOK keys.
 */
interface SecretStore {
    suspend fun getNavidromePassword(): String?

    suspend fun saveNavidromePassword(password: String)

    suspend fun clearNavidromePassword()

    suspend fun getGeminiApiKey(): String?

    suspend fun saveGeminiApiKey(apiKey: String)

    suspend fun clearGeminiApiKey()

    suspend fun clearAll()
}
