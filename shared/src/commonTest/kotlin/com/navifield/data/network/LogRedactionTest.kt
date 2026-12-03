package com.navifield.data.network

import com.navifield.data.auth.DefaultSubsonicAuthSigner
import com.navifield.domain.auth.SaltGenerator
import com.navifield.domain.model.AppResult
import com.navifield.domain.model.ConnectionTestResult
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LogRedactionTest {
    @Test
    fun subsonicTokensSaltsPasswordsAndGeminiKeysAreRedactedFromHttpLogs() =
        runTest {
            val loggedLines = mutableListOf<String>()
            val engine =
                MockEngine {
                    respond(
                        content = """{"subsonic-response":{"status":"ok","version":"1.16.1"}}""",
                        status = HttpStatusCode.OK,
                        headers = headersOf(HttpHeaders.ContentType, "application/json"),
                    )
                }
            val client =
                HttpClientFactory.create(
                    engine = engine,
                    logSink = { message -> loggedLines += message },
                )
            val signer = DefaultSubsonicAuthSigner(SaltGenerator { "SuperSecretSalt99" })
            val api = NavidromeAuthApi(client, signer)

            val result = api.ping("https://music.example.com", "alex", "MySecretPass!")
            assertTrue(result is AppResult.Success<ConnectionTestResult>)

            client.get("https://generativelanguage.googleapis.com/v1beta/models/gemini-flash-latest:generateContent") {
                header("x-goog-api-key", "AIzaSecretGeminiKey123")
                url.parameters.append("p", "PlaintextPasswordLeak")
            }

            val combinedLogs = loggedLines.joinToString("\n")
            assertTrue(combinedLogs.isNotBlank(), "Expected HTTP client logs to be emitted")
            assertTrue(combinedLogs.contains("***REDACTED***"), "Expected redacted placeholder in logs:\n$combinedLogs")

            val expectedToken = signer.signParams("alex", "MySecretPass!")["t"]!!
            assertFalse(combinedLogs.contains(expectedToken), "Auth token 't' leaked in logs")
            assertFalse(combinedLogs.contains("SuperSecretSalt99"), "Auth salt 's' leaked in logs")
            assertFalse(combinedLogs.contains("MySecretPass!"), "Password leaked in logs")
            assertFalse(combinedLogs.contains("PlaintextPasswordLeak"), "Query 'p' param leaked in logs")
            assertFalse(combinedLogs.contains("AIzaSecretGeminiKey123"), "Gemini API key header leaked in logs")
        }

    @Test
    fun sanitizeLogMessageMasksSensitiveQueryParamsAndHeadersDirectly() {
        val raw = "GET https://music.lan/rest/ping?u=alex&t=deadbeef1234&s=mySalt88&p=secret&f=json\nx-goog-api-key: secret-key-999"
        val sanitized = HttpClientFactory.sanitizeLogMessage(raw)

        assertFalse(sanitized.contains("deadbeef1234"))
        assertFalse(sanitized.contains("mySalt88"))
        assertFalse(sanitized.contains("secret"))
        assertFalse(sanitized.contains("secret-key-999"))
        assertTrue(sanitized.contains("u=alex"))
        assertTrue(sanitized.contains("f=json"))
        assertTrue(sanitized.contains("***REDACTED***"))
    }
}
