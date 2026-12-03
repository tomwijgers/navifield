package com.navifield.domain.model

/**
 * Result of a successful `/rest/ping` server connection and credential test.
 */
data class ConnectionTestResult(
    val config: ServerConfig,
    val latencyMs: Long,
)
