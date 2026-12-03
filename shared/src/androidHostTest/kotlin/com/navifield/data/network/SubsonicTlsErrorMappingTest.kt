package com.navifield.data.network

import com.navifield.domain.model.DomainError
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.SocketTimeoutException
import java.security.cert.CertPathBuilderException
import java.security.cert.CertPathValidatorException
import javax.net.ssl.SSLHandshakeException
import javax.net.ssl.SSLPeerUnverifiedException

class SubsonicTlsErrorMappingTest {
    @Test
    fun sslHandshakePeerUnverifiedAndCertPathExceptionsMapToSanitizedTlsError() {
        val handshake = SubsonicErrorMapper.mapThrowable(SSLHandshakeException("PKIX path building failed"))
        assertTrue(handshake is DomainError.TlsError)

        val peerUnverified = SubsonicErrorMapper.mapThrowable(SSLPeerUnverifiedException("Hostname not verified"))
        assertTrue(peerUnverified is DomainError.TlsError)

        val certValidator =
            SubsonicErrorMapper.mapThrowable(
                CertPathValidatorException("javax.net.ssl.SSLHandshakeException: java.security.cert.CertPathValidatorException: Trust anchor for https://x/rest/ping?t=secret&s=salt not found"),
            )
        assertTrue(certValidator is DomainError.TlsError)
        val msg = (certValidator as DomainError.TlsError).message
        assertFalse(msg.contains("secret"))
        assertFalse(msg.contains("SSLHandshakeException:"))
        assertFalse(msg.contains("CertPathValidatorException:"))

        val certBuilder = SubsonicErrorMapper.mapThrowable(CertPathBuilderException("Unable to find valid certification path"))
        assertTrue(certBuilder is DomainError.TlsError)
    }

    @Test
    fun socketTimeoutMapsToNetworkUnavailable() {
        val timeout = SubsonicErrorMapper.mapThrowable(SocketTimeoutException("connect timed out"))
        assertTrue(timeout is DomainError.NetworkUnavailable)
    }
}
