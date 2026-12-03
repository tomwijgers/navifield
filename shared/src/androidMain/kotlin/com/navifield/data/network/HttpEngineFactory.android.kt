package com.navifield.data.network

import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.okhttp.OkHttp
import java.security.cert.CertPathBuilderException
import java.security.cert.CertPathValidatorException
import java.security.cert.CertificateException
import javax.net.ssl.SSLException

actual fun createPlatformHttpEngine(): HttpClientEngine = OkHttp.create()

actual fun isTlsException(throwable: Throwable): Boolean {
    var current: Throwable? = throwable
    var depth = 0
    while (current != null && depth < 20) {
        if (current is SSLException ||
            current is CertificateException ||
            current is CertPathValidatorException ||
            current is CertPathBuilderException
        ) {
            return true
        }
        current = current.cause
        depth++
    }
    return false
}
