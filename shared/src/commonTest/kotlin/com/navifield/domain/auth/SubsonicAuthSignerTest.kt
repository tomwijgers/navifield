package com.navifield.domain.auth

import com.navifield.data.auth.DefaultSubsonicAuthSigner
import com.navifield.data.auth.SecureSaltGenerator
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SubsonicAuthSignerTest {
    @Test
    fun md5DigestMatchesRfc1321TestVectors() {
        assertEquals("d41d8cd98f00b204e9800998ecf8427e", Md5Digest.md5Hex(""))
        assertEquals("900150983cd24fb0d6963f7d28e17f72", Md5Digest.md5Hex("abc"))
        assertEquals(
            "c3fcd3d76192e4007dfb496cca67e13b",
            Md5Digest.md5Hex("abcdefghijklmnopqrstuvwxyz"),
        )
        // Subsonic specification example: password "sesame", salt "c19b2d"
        assertEquals("26719a1196d2a940705a59634eb18eab", Md5Digest.md5Hex("sesamec19b2d"))
    }

    @Test
    fun signerProducesRequiredSubsonicTokenParametersWithDeterministicSalt() {
        val signer = DefaultSubsonicAuthSigner(saltGenerator = SaltGenerator { "c19b2d" })

        val params = signer.signParams(username = "jeremy", password = "sesame")

        assertEquals("jeremy", params["u"])
        assertEquals("26719a1196d2a940705a59634eb18eab", params["t"])
        assertEquals("c19b2d", params["s"])
        assertEquals("1.16.1", params["v"])
        assertEquals("Navifield", params["c"])
        assertEquals("json", params["f"])
    }

    @Test
    fun secureSaltGeneratorProducesAtLeastEightAlphanumericCharacters() {
        val generator = SecureSaltGenerator()
        val generated = List(20) { generator.nextSalt() }

        generated.forEach { salt ->
            assertTrue(salt.length >= 8, "Expected salt >= 8 chars, got '$salt'")
            assertTrue(salt.all { it in 'A'..'Z' || it in 'a'..'z' || it in '0'..'9' }, "Non-alphanumeric salt '$salt'")
        }
        assertTrue(generated.distinct().size > 1, "Expected random distinct salts")
    }
}
