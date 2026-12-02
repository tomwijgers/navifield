package com.navifield.ui.components

import com.navifield.domain.model.DomainError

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
        is DomainError.InsufficientStorage ->
            "Not enough free device storage (${availableBytes / (1024 * 1024)} MB free, ${requiredBytes / (1024 * 1024)} MB needed)."
        is DomainError.VerificationFailed ->
            "Downloaded audio failed verification ($reason) and was discarded."
        is DomainError.ServerError ->
            "Server error ($code): ${message.ifBlank { "unexpected server response" }}"
        is DomainError.AiUnavailable ->
            "AI mix unavailable (${reason.ifBlank { "using local catalog recommendations" }})."
    }
