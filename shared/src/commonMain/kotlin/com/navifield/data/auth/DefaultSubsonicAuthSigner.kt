package com.navifield.data.auth

import com.navifield.domain.auth.Md5Digest
import com.navifield.domain.auth.SaltGenerator
import com.navifield.domain.auth.SubsonicAuthSigner

/**
 * Default [SubsonicAuthSigner] computing `t = md5(password + salt)` per Subsonic API v1.16.1.
 */
class DefaultSubsonicAuthSigner(
    private val saltGenerator: SaltGenerator,
) : SubsonicAuthSigner {
    override fun signParams(
        username: String,
        password: String,
    ): Map<String, String> {
        val salt = saltGenerator.nextSalt()
        val token = Md5Digest.md5Hex(password + salt)
        return mapOf(
            "u" to username,
            "t" to token,
            "s" to salt,
            "v" to SUBSONIC_API_VERSION,
            "c" to CLIENT_NAME,
            "f" to RESPONSE_FORMAT,
        )
    }

    companion object {
        const val SUBSONIC_API_VERSION = "1.16.1"
        const val CLIENT_NAME = "Navifield"
        const val RESPONSE_FORMAT = "json"
    }
}
