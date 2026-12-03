package com.navifield.domain.auth

/**
 * Generates alphanumeric salts (`>= 8` chars) for Subsonic salted token authentication.
 */
fun interface SaltGenerator {
    fun nextSalt(): String
}
