package com.navifield.ui.components

import com.navifield.domain.model.DomainError

private const val BYTES_PER_MB = 1024L * 1024L

/**
 * Maps typed [DomainError] values to user-facing copy without exposing raw exceptions.
 */
fun DomainError.toUserMessage(): String =
    when (this) {
        DomainError.NetworkUnavailable ->
            "Unable to reach your server. Check your connection and try again."
        is DomainError.TlsError ->
            "Secure TLS connection failed (${message.ifBlank { "certificate check error" }}). Verify your server certificate or URL."
        DomainError.Unauthorized ->
            "Invalid username or password. Please check your Navidrome credentials."
        is DomainError.InvalidUrl ->
            "Invalid server URL. Include http:// or https:// and a valid host."
        is DomainError.InsufficientStorage -> {
            val availableMb = availableBytes.coerceAtLeast(0L) / BYTES_PER_MB
            val requiredMb =
                if (requiredBytes <= 0L) {
                    0L
                } else {
                    ((requiredBytes - 1L) / BYTES_PER_MB) + 1L
                }
            "Not enough free device storage ($availableMb MB free, $requiredMb MB needed)."
        }
        is DomainError.VerificationFailed ->
            "Downloaded audio failed verification (${reason.ifBlank { "integrity check failed" }}) and was discarded."
        is DomainError.ServerError ->
            if (code <= 0) {
                message.ifBlank { "An unexpected local error occurred." }
            } else {
                "Server error ($code): ${message.ifBlank { "unexpected server response" }}"
            }
        is DomainError.AiUnavailable ->
            "AI mix unavailable (${reason.ifBlank { "using local catalog recommendations" }})."
    }
