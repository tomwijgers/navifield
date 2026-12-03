package com.navifield.domain.auth

import com.navifield.domain.model.AppResult
import com.navifield.domain.model.DomainError
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class ServerUrlValidatorTest {
    @Test
    fun acceptsHttpsAndLanTailscaleHttpUrlsAndTrimsWhitespaceAndTrailingSlashes() {
        assertEquals(
            AppResult.Success("https://music.example.com"),
            ServerUrlValidator.validateAndNormalize("  https://music.example.com///  "),
        )
        assertEquals(
            AppResult.Success("http://192.168.1.10:4533"),
            ServerUrlValidator.validateAndNormalize("http://192.168.1.10:4533/"),
        )
        assertEquals(
            AppResult.Success("http://navidrome.tailnet.ts.net:4533/music"),
            ServerUrlValidator.validateAndNormalize("http://navidrome.tailnet.ts.net:4533/music/"),
        )
        assertEquals(
            AppResult.Success("https://music.example.com:4533/MyMusic"),
            ServerUrlValidator.validateAndNormalize("HTTPS://Music.Example.com:4533/MyMusic/"),
        )
        assertEquals(
            AppResult.Success("http://[::1]:4533"),
            ServerUrlValidator.validateAndNormalize("http://[::1]:4533/"),
        )
        assertEquals(
            AppResult.Success("https://[2001:db8::1]"),
            ServerUrlValidator.validateAndNormalize("https://[2001:DB8::1]/"),
        )
    }

    @Test
    fun rejectsMissingSchemeBlankOrMalformedUrlsWithInvalidUrlError() {
        val invalidInputs =
            listOf(
                "",
                "   ",
                "192.168.1.10:4533",
                "music.lan:4533/",
                "ftp://music.lan:4533",
                "https://",
                "http://user:pass@music.lan:4533",
                "https://music .lan",
                "http://music.lan:abc",
                "http://music.lan:+4533",
                "http://music.lan:-1",
                "http://music.lan:70000",
                "https://foo..bar",
                "https://foo!bar",
                "https://[xyz]",
                "https://[:]",
                "https://[:::]",
                "https://[:::1]",
                "https://[1:2:3:4:5:6:7:8:9]",
                "https://host\\evil",
                "https://host///music/",
            )

        for (raw in invalidInputs) {
            val result = ServerUrlValidator.validateAndNormalize(raw)
            val failure = assertIs<AppResult.Failure>(result, "Expected InvalidUrl failure for '$raw'")
            assertEquals(DomainError.InvalidUrl(raw.trim()), failure.error)
        }
    }
}
