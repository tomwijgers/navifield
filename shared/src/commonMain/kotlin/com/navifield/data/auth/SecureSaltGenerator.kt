package com.navifield.data.auth

import com.navifield.domain.auth.SaltGenerator

/**
 * Platform CSPRNG-backed [SaltGenerator] producing `>= 8` character alphanumeric salts.
 */
expect class SecureSaltGenerator() : SaltGenerator {
    override fun nextSalt(): String
}
