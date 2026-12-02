package com.navifield.domain.model

import kotlinx.serialization.Serializable

/**
 * Non-secret Navidrome server connection metadata persisted in preferences.
 */
@Serializable
data class ServerConfig(
    val baseUrl: String,
    val username: String,
    val serverVersion: String? = null,
    val serverType: String? = null,
    val openSubsonic: Boolean = false,
)
