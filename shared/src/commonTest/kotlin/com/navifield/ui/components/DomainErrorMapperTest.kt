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

        val blankVerification = DomainError.VerificationFailed(trackId = "trk-1", reason = "   ").toUserMessage()
        assertFalse(blankVerification.contains("()"))
        assertTrue(blankVerification.contains("integrity check failed"))

        val tightStorage =
            DomainError.InsufficientStorage(
                requiredBytes = 105_500_000L,
                availableBytes = 104_857_600L,
            ).toUserMessage()
        assertTrue(tightStorage.contains("100 MB free"))
        assertTrue(tightStorage.contains("101 MB needed"))

        val subMbStorage =
            DomainError.InsufficientStorage(
                requiredBytes = 512_000L,
                availableBytes = 0L,
            ).toUserMessage()
        assertTrue(subMbStorage.contains("1 MB needed"))

        val localZeroError =
            DomainError.ServerError(code = 0, message = "Could not save server credentials securely.").toUserMessage()
        assertFalse(localZeroError.contains("Server error (0)"))
        assertTrue(localZeroError.contains("Could not save server credentials securely."))

        val localNegError =
            DomainError.ServerError(code = -1, message = "Failed to save synced catalog locally").toUserMessage()
        assertFalse(localNegError.contains("Server error (-1)"))
        assertTrue(localNegError.contains("Failed to save synced catalog locally"))

        val maxStorage =
            DomainError.InsufficientStorage(
                availableBytes = 100L * 1024L * 1024L,
                requiredBytes = Long.MAX_VALUE,
            ).toUserMessage()
        assertFalse(maxStorage.contains("-"))
    }
}
