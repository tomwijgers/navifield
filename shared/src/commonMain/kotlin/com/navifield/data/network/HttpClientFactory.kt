package com.navifield.data.network

import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.logging.LogLevel
import io.ktor.client.plugins.logging.Logger
import io.ktor.client.plugins.logging.Logging
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json

private const val REDACTED = "***REDACTED***"

/**
 * Provides the platform-specific Ktor [HttpClientEngine].
 */
expect fun createPlatformHttpEngine(): HttpClientEngine

/**
 * Creates a configured Ktor [HttpClient] that enforces JSON resilience and redacts secrets from logs.
 */
object HttpClientFactory {
    private val queryParamSecretRegex = Regex("([?&](?:t|s|p)=)[^&\\s]+", RegexOption.IGNORE_CASE)
    private val headerSecretRegex = Regex("(x-goog-api-key\\s*:\\s*)\\S+", RegexOption.IGNORE_CASE)

    val defaultJson: Json =
        Json {
            ignoreUnknownKeys = true
            isLenient = true
            coerceInputValues = true
        }

    fun create(
        engine: HttpClientEngine = createPlatformHttpEngine(),
        logSink: (String) -> Unit = {},
    ): HttpClient =
        HttpClient(engine) {
            install(ContentNegotiation) {
                json(defaultJson)
            }
            install(HttpTimeout) {
                connectTimeoutMillis = 15_000L
                requestTimeoutMillis = 30_000L
                socketTimeoutMillis = 30_000L
            }
            install(Logging) {
                level = LogLevel.HEADERS
                sanitizeHeader { header -> header.equals("x-goog-api-key", ignoreCase = true) }
                logger =
                    object : Logger {
                        override fun log(message: String) {
                            logSink(sanitizeLogMessage(message))
                        }
                    }
            }
        }

    fun sanitizeLogMessage(message: String): String =
        message
            .replace(queryParamSecretRegex, "$1$REDACTED")
            .replace(headerSecretRegex, "$1$REDACTED")
}
