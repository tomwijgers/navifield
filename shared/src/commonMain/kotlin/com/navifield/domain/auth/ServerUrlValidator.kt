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
        val normalizedAuthority = normalizeAuthority(authority) ?: return AppResult.Failure(DomainError.InvalidUrl(trimmed))
        if (rawPath.contains('?') || rawPath.contains('#') || rawPath.contains('\\')) {
            return AppResult.Failure(DomainError.InvalidUrl(trimmed))
        }

        val normalizedPath = rawPath.trimEnd('/')
        if (normalizedPath.contains("//")) {
            return AppResult.Failure(DomainError.InvalidUrl(trimmed))
        }
        return AppResult.Success("$scheme://$normalizedAuthority$normalizedPath")
    }

    private fun normalizeAuthority(authority: String): String? {
        val (host, portStr) =
            if (authority.startsWith("[")) {
                val closeBracket = authority.indexOf(']')
                if (closeBracket <= 1) return null
                val ipv6Host = authority.substring(0, closeBracket + 1)
                val inner = ipv6Host.substring(1, ipv6Host.length - 1)
                if (!isValidIpv6(inner)) {
                    return null
                }
                val afterBracket = authority.substring(closeBracket + 1)
                val port =
                    when {
                        afterBracket.isEmpty() -> null
                        afterBracket.startsWith(":") -> afterBracket.substring(1)
                        else -> return null
                    }
                ipv6Host.lowercase() to port
            } else {
                val colonIndex = authority.indexOf(':')
                if (colonIndex < 0) {
                    authority to null
                } else {
                    if (authority.indexOf(':', colonIndex + 1) >= 0) return null
                    authority.substring(0, colonIndex) to authority.substring(colonIndex + 1)
                }
            }

        val normalizedHost =
            if (!host.startsWith("[")) {
                if (host.isEmpty() || host.startsWith('.') || host.endsWith('.') || host.contains("..")) {
                    return null
                }
                val labels = host.split('.')
                if (labels.any { label -> !isValidHostLabel(label) }) {
                    return null
                }
                host.lowercase()
            } else {
                host
            }
        if (portStr != null) {
            if (portStr.isEmpty() || !portStr.all { it.isDigit() }) return null
            val port = portStr.toIntOrNull() ?: return null
            if (port !in 1..65535) return null
        }
        return if (portStr != null) "$normalizedHost:$portStr" else normalizedHost
    }

    private fun isValidIpv6(inner: String): Boolean {
        if (inner.isEmpty() || inner.contains(":::")) return false
        val doubleColonIndex = inner.indexOf("::")
        return if (doubleColonIndex >= 0) {
            if (inner.indexOf("::", doubleColonIndex + 2) >= 0) return false
            val left = inner.substring(0, doubleColonIndex)
            val right = inner.substring(doubleColonIndex + 2)
            val leftCount = countIpv6Groups(left, allowIpv4Tail = false) ?: return false
            val rightCount = countIpv6Groups(right, allowIpv4Tail = true) ?: return false
            leftCount + rightCount <= 7
        } else {
            countIpv6Groups(inner, allowIpv4Tail = true) == 8
        }
    }

    private fun countIpv6Groups(
        part: String,
        allowIpv4Tail: Boolean,
    ): Int? {
        if (part.isEmpty()) return 0
        val segments = part.split(':')
        if (segments.any { it.isEmpty() }) return null
        var groups = 0
        for (index in segments.indices) {
            val segment = segments[index]
            if (segment.contains('.')) {
                if (!allowIpv4Tail || index != segments.lastIndex || !isValidIpv4(segment)) return null
                groups += 2
            } else {
                if (segment.length !in 1..4 || !segment.all(::isHexChar)) return null
                groups += 1
            }
        }
        return groups
    }

    private fun isValidIpv4(host: String): Boolean {
        val octets = host.split('.')
        if (octets.size != 4) return false
        return octets.all { octet ->
            if (octet.isEmpty() || octet.length > 3 || !octet.all { it.isDigit() }) return false
            if (octet.length > 1 && octet.startsWith('0')) return false
            val value = octet.toIntOrNull() ?: return false
            value in 0..255
        }
    }

    private fun isHexChar(ch: Char): Boolean = ch in '0'..'9' || ch in 'a'..'f' || ch in 'A'..'F'

    private fun isValidHostLabel(label: String): Boolean {
        if (label.isEmpty() || label.length > 63) return false
        if (label.startsWith('-') || label.endsWith('-')) return false
        return label.all { ch -> ch in 'a'..'z' || ch in 'A'..'Z' || ch in '0'..'9' || ch == '-' }
    }
}
