package com.navifield.data.network

import com.navifield.domain.model.DomainError
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.SocketTimeoutException
import javax.net.ssl.SSLHandshakeException
import javax.net.ssl.SSLPeerUnverifiedException

class SubsonicTlsErrorMappingTest {
    @Test
    fun sslHandshakeAndPeerUnverifiedExceptionsMapToSanitizedTlsError() {
        val handshake = SubsonicErrorMapper.mapThrowable(SSLHandshakeException("PKIX path building failed"))
        assertTrue(handshake is DomainError.TlsError)

        val peerUnverified = SubsonicErrorMapper.mapThrowable(SSLPeerUnverifiedException("Hostname not verified"))
        assertTrue(peerUnverified is DomainError.TlsError)
    }

    @Test
    fun socketTimeoutMapsToNetworkUnavailable() {
        val timeout = SubsonicErrorMapper.mapThrowable(SocketTimeoutException("connect timed out"))
        assertTrue(timeout is DomainError.NetworkUnavailable)
    }
}
