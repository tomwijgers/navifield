package com.navifield.domain.auth

/**
 * Signs Subsonic/OpenSubsonic query parameters using salted MD5 tokens.
 */
interface SubsonicAuthSigner {
    fun signParams(
        username: String,
        password: String,
    ): Map<String, String>
}
