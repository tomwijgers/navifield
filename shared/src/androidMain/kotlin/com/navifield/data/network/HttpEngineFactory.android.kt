package com.navifield.data.network

import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.okhttp.OkHttp
import java.security.cert.CertificateException
import javax.net.ssl.SSLException

actual fun createPlatformHttpEngine(): HttpClientEngine = OkHttp.create()

actual fun isTlsException(throwable: Throwable): Boolean {
    var current: Throwable? = throwable
    while (current != null) {
        if (current is SSLException || current is CertificateException) {
            return true
        }
        current = current.cause
    }
    return false
}
