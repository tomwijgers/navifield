package com.navifield.data.auth

import com.navifield.domain.auth.SaltGenerator
import java.security.SecureRandom

private const val SALT_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789"
private const val DEFAULT_SALT_LENGTH = 12

/**
 * Android CSPRNG [SaltGenerator] backed by [SecureRandom].
 */
actual class SecureSaltGenerator actual constructor() : SaltGenerator {
    private val random = SecureRandom()

    actual override fun nextSalt(): String =
        buildString(DEFAULT_SALT_LENGTH) {
            repeat(DEFAULT_SALT_LENGTH) {
                append(SALT_ALPHABET[random.nextInt(SALT_ALPHABET.length)])
            }
        }
}
