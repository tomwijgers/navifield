package com.navifield.data.network

import com.navifield.data.auth.DefaultSubsonicAuthSigner
import com.navifield.domain.auth.SaltGenerator
import com.navifield.domain.model.AppResult
import com.navifield.domain.model.DomainError
import com.navifield.testing.loadFixture
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class NavidromeAuthApiTest {
    private val fixedSigner = DefaultSubsonicAuthSigner(SaltGenerator { "salt1234" })

    @Test
    fun pingSuccessParsesServerIdentityAndLatencyFromFixture() =
        runTest {
            var capturedUrl = ""
            val engine =
                MockEngine { request ->
                    capturedUrl = request.url.toString()
                    respond(
                        content = loadFixture("ping_success.json"),
                        status = HttpStatusCode.OK,
                        headers = headersOf(HttpHeaders.ContentType, "application/json"),
                    )
                }
            val api =
                NavidromeAuthApi(
                    httpClient = HttpClientFactory.create(engine = engine),
                    authSigner = fixedSigner,
                )

            val result =
                api.ping(
                    baseUrl = "https://music.example.com/",
                    username = "alex",
                    password = "secret-password",
                )

            val success = assertIs<AppResult.Success<*>>(result).value as com.navifield.domain.model.ConnectionTestResult
            assertEquals("https://music.example.com", success.config.baseUrl)
            assertEquals("alex", success.config.username)
            assertEquals("0.54.3 (demo)", success.config.serverVersion)
            assertEquals("navidrome", success.config.serverType)
            assertTrue(success.config.openSubsonic)
            assertTrue(success.latencyMs >= 0L)
            assertTrue(capturedUrl.startsWith("https://music.example.com/rest/ping?"))
            assertTrue(capturedUrl.contains("u=alex"))
            assertTrue(capturedUrl.contains("s=salt1234"))
            assertTrue(capturedUrl.contains("v=1.16.1"))
            assertTrue(capturedUrl.contains("c=Navifield"))
            assertTrue(capturedUrl.contains("f=json"))
        }

    @Test
    fun subsonicErrorCodes40And50MapToUnauthorized() =
        runTest {
            for (fixture in listOf("ping_error_40.json", "ping_error_50.json")) {
                val engine =
                    MockEngine {
                        respond(
                            content = loadFixture(fixture),
                            status = HttpStatusCode.OK,
                            headers = headersOf(HttpHeaders.ContentType, "application/json"),
                        )
                    }
                val api = NavidromeAuthApi(HttpClientFactory.create(engine = engine), fixedSigner)

                val result = api.ping("http://192.168.1.50:4533", "alex", "bad-pass")
                assertEquals(AppResult.Failure(DomainError.Unauthorized), result)
            }
        }

    @Test
    fun genericSubsonicAndHttpErrorsMapToServerError() =
        runTest {
            val subsonic70Json =
                """{"subsonic-response":{"status":"failed","version":"1.16.1","error":{"code":70,"message":"The requested data was not found."}}}"""
            val engine70 =
                MockEngine {
                    respond(
                        content = subsonic70Json,
                        status = HttpStatusCode.OK,
                        headers = headersOf(HttpHeaders.ContentType, "application/json"),
                    )
                }
            val api70 = NavidromeAuthApi(HttpClientFactory.create(engine = engine70), fixedSigner)
            assertEquals(
                AppResult.Failure(DomainError.ServerError(70, "The requested data was not found.")),
                api70.ping("http://192.168.1.50:4533", "alex", "pass"),
            )

            val engine502 =
                MockEngine {
                    respond(
                        content = "Bad Gateway",
                        status = HttpStatusCode.BadGateway,
                    )
                }
            val api502 = NavidromeAuthApi(HttpClientFactory.create(engine = engine502), fixedSigner)
            val failure502 = assertIs<AppResult.Failure>(api502.ping("http://192.168.1.50:4533", "alex", "pass"))
            val serverErr = assertIs<DomainError.ServerError>(failure502.error)
            assertEquals(502, serverErr.code)
        }

    @Test
    fun ioExceptionsMapToNetworkUnavailable() =
        runTest {
            val engine =
                MockEngine {
                    throw IOException("Connection refused")
                }
            val api = NavidromeAuthApi(HttpClientFactory.create(engine = engine), fixedSigner)

            val result = api.ping("http://192.168.1.50:4533", "alex", "pass")
            assertEquals(AppResult.Failure(DomainError.NetworkUnavailable), result)
        }

    @Test
    fun http401And403MapToUnauthorizedAndHtml200MapsToServerError() =
        runTest {
            for (status in listOf(HttpStatusCode.Unauthorized, HttpStatusCode.Forbidden)) {
                val engine =
                    MockEngine {
                        respond(content = "Unauthorized", status = status)
                    }
                val api = NavidromeAuthApi(HttpClientFactory.create(engine = engine), fixedSigner)
                assertEquals(
                    AppResult.Failure(DomainError.Unauthorized),
                    api.ping("https://music.example.com", "alex", "pass"),
                )
            }

            val htmlEngine =
                MockEngine {
                    respond(
                        content = "<html><body>Sign in</body></html>",
                        status = HttpStatusCode.OK,
                        headers = headersOf(HttpHeaders.ContentType, "text/html"),
                    )
                }
            val htmlApi = NavidromeAuthApi(HttpClientFactory.create(engine = htmlEngine), fixedSigner)
            val htmlResult = htmlApi.ping("https://music.example.com", "alex", "pass")
            val failure = assertIs<AppResult.Failure>(htmlResult)
            assertIs<DomainError.ServerError>(failure.error)
        }
}
