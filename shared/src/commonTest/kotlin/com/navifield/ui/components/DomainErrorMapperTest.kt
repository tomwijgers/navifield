package com.navifield.ui.components

import com.navifield.domain.model.DomainError
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DomainErrorMapperTest {
    @Test
    fun everyDomainErrorMapsToClearFriendlyMessageWithoutStackTraces() {
        val errors =
            listOf(
                DomainError.NetworkUnavailable,
                DomainError.TlsError("PKIX path building failed"),
                DomainError.Unauthorized,
                DomainError.InvalidUrl("192.168.1.10:4533"),
                DomainError.InsufficientStorage(requiredBytes = 150_000_000L, availableBytes = 40_000_000L),
                DomainError.VerificationFailed(trackId = "trk-42", reason = "truncated stream"),
                DomainError.ServerError(code = 70, message = "Song not found"),
                DomainError.AiUnavailable("API key not configured"),
            )

        val forbiddenTokens = listOf("Exception", "StackTrace", "Throwable", "at com.", "java.lang.")

        for (error in errors) {
            val message = error.toUserMessage()
            assertTrue(message.isNotBlank(), "Expected non-blank message for $error")
            forbiddenTokens.forEach { token ->
                assertFalse(message.contains(token), "Message '$message' leaked raw token '$token'")
            }
        }
    }

    @Test
    fun errorMessagesIncludeRelevantContextWhereHelpful() {
        val tls = DomainError.TlsError("Self-signed cert").toUserMessage()
        assertTrue(tls.contains("TLS", ignoreCase = true) || tls.contains("certificate", ignoreCase = true))

        val invalidUrl = DomainError.InvalidUrl("music.lan:4533").toUserMessage()
        assertTrue(invalidUrl.contains("http://") || invalidUrl.contains("https://"))

        val server = DomainError.ServerError(code = 70, message = "Data not found").toUserMessage()
        assertTrue(server.contains("Data not found"))
    }
}
