package com.navifield.domain.auth

import com.navifield.domain.model.AppResult
import com.navifield.domain.model.DomainError

/**
 * Pure-Kotlin validator and normalizer for self-hosted Navidrome server URLs.
 */
object ServerUrlValidator {
    fun validateAndNormalize(rawUrl: String): AppResult<String> {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty() || trimmed.any { it.isWhitespace() }) {
            return AppResult.Failure(DomainError.InvalidUrl(trimmed))
        }

        val schemeEnd = trimmed.indexOf("://")
        if (schemeEnd <= 0) {
            return AppResult.Failure(DomainError.InvalidUrl(trimmed))
        }

        val scheme = trimmed.substring(0, schemeEnd).lowercase()
        if (scheme != "http" && scheme != "https") {
            return AppResult.Failure(DomainError.InvalidUrl(trimmed))
        }

        val remainder = trimmed.substring(schemeEnd + 3)
        if (remainder.isEmpty()) {
            return AppResult.Failure(DomainError.InvalidUrl(trimmed))
        }

        val pathStart = remainder.indexOf('/')
        val authority = if (pathStart >= 0) remainder.substring(0, pathStart) else remainder
        val rawPath = if (pathStart >= 0) remainder.substring(pathStart) else ""

        if (authority.isEmpty() || authority.contains('@') || authority.contains('?') || authority.contains('#')) {
            return AppResult.Failure(DomainError.InvalidUrl(trimmed))
        }
        if (!isValidAuthority(authority)) {
            return AppResult.Failure(DomainError.InvalidUrl(trimmed))
        }
        if (rawPath.contains('?') || rawPath.contains('#') || rawPath.contains('\\')) {
            return AppResult.Failure(DomainError.InvalidUrl(trimmed))
        }

        val normalizedPath = rawPath.trimEnd('/')
        if (normalizedPath.contains("//")) {
            return AppResult.Failure(DomainError.InvalidUrl(trimmed))
        }
        return AppResult.Success("$scheme://$authority$normalizedPath")
    }

    private fun isValidAuthority(authority: String): Boolean {
        val (host, portStr) =
            if (authority.startsWith("[")) {
                val closeBracket = authority.indexOf(']')
                if (closeBracket <= 1) return false
                val ipv6Host = authority.substring(0, closeBracket + 1)
                val inner = ipv6Host.substring(1, ipv6Host.length - 1)
                if (!inner.contains(':') || inner.any { ch -> !ch.isDigit() && ch !in 'a'..'f' && ch !in 'A'..'F' && ch != ':' && ch != '.' }) {
                    return false
                }
                val afterBracket = authority.substring(closeBracket + 1)
                val port =
                    when {
                        afterBracket.isEmpty() -> null
                        afterBracket.startsWith(":") -> afterBracket.substring(1)
                        else -> return false
                    }
                ipv6Host to port
            } else {
                val colonIndex = authority.indexOf(':')
                if (colonIndex < 0) {
                    authority to null
                } else {
                    if (authority.indexOf(':', colonIndex + 1) >= 0) return false
                    authority.substring(0, colonIndex) to authority.substring(colonIndex + 1)
                }
            }

        if (!host.startsWith("[")) {
            if (host.isEmpty() || host.startsWith('.') || host.endsWith('.') || host.contains("..")) {
                return false
            }
            val labels = host.split('.')
            if (labels.any { label -> !isValidHostLabel(label) }) {
                return false
            }
        }
        if (portStr != null) {
            if (portStr.isEmpty() || !portStr.all { it.isDigit() }) return false
            val port = portStr.toIntOrNull() ?: return false
            if (port !in 1..65535) return false
        }
        return true
    }

    private fun isValidHostLabel(label: String): Boolean {
        if (label.isEmpty() || label.length > 63) return false
        if (label.startsWith('-') || label.endsWith('-')) return false
        return label.all { ch -> ch in 'a'..'z' || ch in 'A'..'Z' || ch in '0'..'9' || ch == '-' }
    }
}
